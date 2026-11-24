package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiEngineService
import com.example.ai.ConversationTurn
import com.example.bulk.BulkGenerationManager
import com.example.core.ArabicNormalizer
import com.example.core.DatasetImporter
import com.example.data.local.AbDoDatabase
import com.example.data.local.BulkJobEntity
import com.example.data.local.DictionaryEntity
import com.example.data.local.GeneratedLineEntity
import com.example.data.local.GenerationLogEntity
import com.example.data.local.WritingStyleEntity
import com.example.data.prefs.AiProviderType
import com.example.data.prefs.EngineSettings
import com.example.data.prefs.SettingsDataStore
import com.example.data.prefs.WritingIntensity
import com.example.data.remote.DictionaryEntryDoc
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.WritingStyleDoc
import com.example.telegram.TelegramBotClient
import com.example.telegram.TelegramBotInfo
import com.example.telegram.TelegramBotService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface StudioState {
    data object Idle : StudioState
    data object Loading : StudioState
    data class Streaming(val text: String) : StudioState
    data class Success(val text: String) : StudioState
    data class Error(val message: String) : StudioState
}

data class OverviewStats(
    val totalGeneratedLines: Long = 0L,
    val completedFilesCount: Int = 0,
    val activeJobCount: Int = 0,
    val completedJobCount: Int = 0,
    val apiCallCount: Int = 0,
    val totalTokensEst: Long = 0L,
    val dictionaryCount: Int = 0
)

class MainViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val database: AbDoDatabase,
    private val settingsStore: SettingsDataStore,
    private val firestoreSync: FirestoreSyncRepository,
    private val aiEngine: AiEngineService,
    private val bulkManager: BulkGenerationManager,
    private val telegramClient: TelegramBotClient,
    private val telegramService: TelegramBotService
) : ViewModel() {

    val settings: StateFlow<EngineSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), EngineSettings())

    val writingStyles: StateFlow<List<WritingStyleEntity>> = database.writingStyleDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bulkJobs: StateFlow<List<BulkJobEntity>> = database.bulkJobDao().observeAllJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentLogs: StateFlow<List<GenerationLogEntity>> = database.generationLogDao().observeRecentLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val isTelegramPolling: StateFlow<Boolean> = telegramService.isPolling

    val overviewStats: StateFlow<OverviewStats> = combine(
        combine(
            database.bulkJobDao().observeTotalGeneratedLines(),
            database.bulkJobDao().observeCompletedFilesCount(),
            database.bulkJobDao().observeActiveJobCount(),
            database.bulkJobDao().observeCompletedJobCount()
        ) { totalLines, filesCount, activeJobs, completedJobs ->
            OverviewStats(
                totalGeneratedLines = totalLines,
                completedFilesCount = filesCount,
                activeJobCount = activeJobs,
                completedJobCount = completedJobs
            )
        },
        combine(
            database.generationLogDao().observeApiCallCount(),
            database.generationLogDao().observeTotalTokensEst(),
            database.dictionaryDao().observeCount()
        ) { apiCalls, tokensEst, dictCount ->
            Triple(apiCalls, tokensEst, dictCount)
        }
    ) { base, metrics ->
        base.copy(
            apiCallCount = metrics.first,
            totalTokensEst = metrics.second,
            dictionaryCount = metrics.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OverviewStats())

    // Studio state
    private val _studioState = MutableStateFlow<StudioState>(StudioState.Idle)
    val studioState: StateFlow<StudioState> = _studioState.asStateFlow()

    private val _conversationMemory = MutableStateFlow<List<ConversationTurn>>(emptyList())
    val conversationMemory: StateFlow<List<ConversationTurn>> = _conversationMemory.asStateFlow()

    private var studioStreamJob: Job? = null

    // Dictionary search filters
    private val _dictSearchQuery = MutableStateFlow("")
    val dictSearchQuery: StateFlow<String> = _dictSearchQuery.asStateFlow()

    private val _dictSelectedCategory = MutableStateFlow("ALL")
    val dictSelectedCategory: StateFlow<String> = _dictSelectedCategory.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val filteredDictionary: StateFlow<List<DictionaryEntity>> = combine(
        _dictSelectedCategory,
        _dictSearchQuery
    ) { cat, query ->
        cat to ArabicNormalizer.normalizeForSearch(query)
    }.flatMapLatest { (cat, normalizedQuery) ->
        database.dictionaryDao().searchEntries(cat, normalizedQuery)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Bulk job live preview selection
    private val _previewJobId = MutableStateFlow<String?>(null)
    val previewJobId: StateFlow<String?> = _previewJobId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val previewJobLines: StateFlow<List<GeneratedLineEntity>> = _previewJobId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else database.generatedContentDao().observeRecentLinesForJob(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _telegramTestResult = MutableStateFlow<Result<TelegramBotInfo>?>(null)
    val telegramTestResult: StateFlow<Result<TelegramBotInfo>?> = _telegramTestResult.asStateFlow()

    // Cloud synced custom styles observer (two-tier Flow unwrapping per guidelines)
    val cloudStylesState: StateFlow<List<WritingStyleEntity>> = firestoreSync.observeWritingStyles(currentUserId)
        .map { docs ->
            docs.map { doc ->
                WritingStyleEntity(
                    id = doc.id,
                    name = doc.name,
                    description = doc.description,
                    systemInstruction = doc.systemInstruction,
                    temperature = doc.temperature,
                    isCustom = doc.customStyle,
                    updatedAt = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Cloud styles sync warning", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            AbDoDatabase.seedDefaultsIfEmpty(database)
            firestoreSync.ensureUserProfile(userDisplayName)
            val currentSettings = settingsStore.settingsFlow.first()
            bulkManager.recoverInterruptedJobs(currentSettings)
            if (currentSettings.telegramBotEnabled && currentSettings.telegramBotToken.isNotBlank()) {
                telegramService.startPollingIfEnabled()
            }
        }
        viewModelScope.launch {
            cloudStylesState.collect { remoteStyles ->
                if (remoteStyles.isNotEmpty()) {
                    database.writingStyleDao().upsertAll(remoteStyles)
                }
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    // --- Studio Generation ---
    fun generateInStudio(
        prompt: String,
        style: WritingStyleEntity,
        temperature: Double,
        topP: Double,
        maxTokens: Int,
        writingIntensity: WritingIntensity,
        dialectFocus: String,
        customVocabularyHint: String,
        lengthGuidance: String,
        keepMemory: Boolean
    ) {
        if (prompt.isBlank()) {
            _studioState.value = StudioState.Error("اكتب الفكرة أو الموضوع المطلوب أولاً.")
            return
        }
        studioStreamJob?.cancel()
        studioStreamJob = viewModelScope.launch {
            _studioState.value = StudioState.Loading
            val activeSettings = settings.value.copy(
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxTokens,
                writingIntensity = writingIntensity,
                dialectFocus = dialectFocus.ifBlank { "عام" }
            )
            val historyToSend = if (keepMemory) _conversationMemory.value else emptyList()
            val accumulated = StringBuilder()

            try {
                aiEngine.streamCreativeText(
                    prompt = prompt.trim(),
                    style = style,
                    settings = activeSettings,
                    history = historyToSend,
                    lengthGuidance = lengthGuidance,
                    customVocabularyHint = customVocabularyHint.trim()
                ).collect { chunk ->
                    accumulated.append(chunk)
                    _studioState.value = StudioState.Streaming(accumulated.toString())
                }

                val finalOutput = accumulated.toString().trim()
                if (finalOutput.isNotEmpty()) {
                    _studioState.value = StudioState.Success(finalOutput)
                    if (keepMemory) {
                        val updated = (_conversationMemory.value +
                            ConversationTurn("user", prompt.trim()) +
                            ConversationTurn("model", finalOutput)).takeLast(12)
                        _conversationMemory.value = updated
                    }
                } else {
                    _studioState.value = StudioState.Error("لم يتم استلام نص من النموذج، حاول مجدداً.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio generation failed", e)
                _studioState.value = StudioState.Error(
                    e.localizedMessage ?: "حدث خطأ أثناء الاتصال بمحرك الذكاء الاصطناعي."
                )
            }
        }
    }

    fun clearStudioMemory() {
        _conversationMemory.value = emptyList()
        _statusBanner.value = "تم مسح ذاكرة المحادثة بنجاح."
    }

    fun saveCustomStyle(
        name: String,
        description: String,
        instruction: String,
        temperature: Double
    ) {
        if (name.isBlank() || instruction.isBlank()) {
            _statusBanner.value = "يرجى إدخال اسم الشخصية وتعليمات الكتابة."
            return
        }
        viewModelScope.launch {
            val id = "custom_${UUID.randomUUID().toString().take(8)}"
            val entity = WritingStyleEntity(
                id = id,
                name = name.trim().take(100),
                description = description.trim().ifBlank { "شخصية كتابة مخصصة" }.take(400),
                systemInstruction = instruction.trim().take(4000),
                temperature = temperature,
                isCustom = true
            )
            database.writingStyleDao().upsert(entity)
            firestoreSync.upsertWritingStyle(
                id,
                WritingStyleDoc(
                    userId = currentUserId,
                    name = entity.name,
                    description = entity.description,
                    systemInstruction = entity.systemInstruction,
                    temperature = entity.temperature,
                    customStyle = true
                )
            )
            _statusBanner.value = "تم حفظ الشخصية المخصصة: ${entity.name}"
        }
    }

    // --- Bulk Generation ---
    fun startBulkJob(
        title: String,
        prompt: String,
        style: WritingStyleEntity,
        targetLines: Int,
        fileCount: Int,
        outputFormat: String
    ) {
        if (prompt.isBlank()) {
            _statusBanner.value = "يرجى كتابة موضوع التوليد الضخم أولاً."
            return
        }
        viewModelScope.launch {
            val jobId = bulkManager.startNewJob(
                title = title,
                prompt = prompt,
                style = style,
                targetLines = targetLines,
                fileCount = fileCount,
                outputFormat = outputFormat,
                settings = settings.value
            )
            _previewJobId.value = jobId
            _statusBanner.value = "بدأت مهمة التوليد الضخم ($targetLines سطر) - $jobId"
        }
    }

    fun pauseBulkJob(jobId: String) = bulkManager.pauseJob(jobId)

    fun resumeBulkJob(jobId: String) = bulkManager.resumeJob(jobId, settings.value)

    fun cancelBulkJob(jobId: String) = bulkManager.cancelJob(jobId)

    fun deleteBulkJob(jobId: String) {
        viewModelScope.launch {
            if (_previewJobId.value == jobId) _previewJobId.value = null
            bulkManager.deleteJob(jobId)
            _statusBanner.value = "تم حذف المهمة وملفاتها."
        }
    }

    fun selectPreviewJob(jobId: String?) {
        _previewJobId.value = if (_previewJobId.value == jobId) null else jobId
    }

    fun getJobOutputFiles(jobId: String): List<File> = bulkManager.getJobOutputFiles(jobId)

    fun saveExportedFileToUri(jobId: String, file: File, targetUri: Uri) {
        viewModelScope.launch {
            val res = bulkManager.writeSingleMergedFileToUri(jobId, file, targetUri)
            _statusBanner.value = res.fold(
                onSuccess = { bytes -> "تم حفظ الملف (${file.name} - ${bytes / 1024} KB) بنجاح." },
                onFailure = { err -> "فشل حفظ الملف: ${err.localizedMessage}" }
            )
        }
    }

    // --- Egyptian Language Core ---
    fun updateDictSearch(query: String) {
        _dictSearchQuery.value = query
    }

    fun updateDictCategory(category: String) {
        _dictSelectedCategory.value = category
    }

    fun upsertDictionaryEntry(
        existingId: String?,
        term: String,
        category: String,
        meaning: String,
        example: String,
        region: String
    ) {
        if (term.isBlank()) {
            _statusBanner.value = "أدخل الكلمة أو التعبير المصري أولاً."
            return
        }
        viewModelScope.launch {
            val id = existingId ?: "entry_${UUID.randomUUID().toString().take(10)}"
            val cleanTerm = term.trim()
            val entity = DictionaryEntity(
                id = id,
                term = cleanTerm,
                normalizedTerm = ArabicNormalizer.normalizeForSearch(cleanTerm),
                category = category,
                meaning = meaning.trim(),
                example = example.trim(),
                region = region.trim().ifBlank { "عام" },
                source = "manual"
            )
            database.dictionaryDao().upsert(entity)
            firestoreSync.upsertDictionaryEntry(
                id,
                DictionaryEntryDoc(
                    userId = currentUserId,
                    term = entity.term,
                    normalizedTerm = entity.normalizedTerm,
                    category = entity.category,
                    meaning = entity.meaning,
                    example = entity.example,
                    region = entity.region,
                    source = entity.source
                )
            )
            _statusBanner.value = "تم حفظ المصطلح في Egyptian Language Core."
        }
    }

    fun deleteDictionaryEntry(id: String) {
        viewModelScope.launch {
            database.dictionaryDao().deleteById(id)
            _statusBanner.value = "تم حذف المدخل من القاعدة."
        }
    }

    fun importDictionaryFromUri(context: Context, uri: Uri, fileNameHint: String) {
        viewModelScope.launch {
            try {
                val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                    DatasetImporter.parseStream(stream, fileNameHint)
                }
                if (result == null || result.entries.isEmpty()) {
                    _statusBanner.value = "لم يتم العثور على مدخلات صالحة في الملف."
                    return@launch
                }
                result.entries.chunked(300).forEach { chunk ->
                    database.dictionaryDao().upsertAll(chunk)
                }
                database.generationLogDao().insert(
                    GenerationLogEntity(
                        jobId = null,
                        source = "SYSTEM",
                        level = "INFO",
                        message = "استيراد (${result.detectedFormat}): ${result.entries.size} مدخل في Egyptian Language Core"
                    )
                )
                _statusBanner.value = "تم استيراد ${result.entries.size} مدخل (${result.detectedFormat}) وتخطي ${result.skippedCount}."
            } catch (e: Exception) {
                Log.e(TAG, "Dataset import failed", e)
                _statusBanner.value = "خطأ أثناء الاستيراد: ${e.localizedMessage}"
            }
        }
    }

    fun exportDictionaryToUri(context: Context, uri: Uri, format: String) {
        viewModelScope.launch {
            try {
                val entries = database.dictionaryDao().getAllForExport()
                val content = when (format.uppercase()) {
                    "JSON" -> DatasetImporter.exportToJson(entries)
                    "CSV" -> DatasetImporter.exportToCsv(entries)
                    else -> DatasetImporter.exportToTxt(entries)
                }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                _statusBanner.value = "تم تصدير ${entries.size} مدخل بصيغة $format بنجاح."
            } catch (e: Exception) {
                _statusBanner.value = "فشل تصدير القاعدة: ${e.localizedMessage}"
            }
        }
    }

    // --- Settings & Telegram ---
    fun saveAiSettings(
        providerType: AiProviderType,
        modelName: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Int,
        writingIntensity: WritingIntensity,
        dialectFocus: String,
        customEndpointUrl: String,
        customApiKey: String,
        customModelName: String
    ) {
        viewModelScope.launch {
            settingsStore.updateAiSettings(
                providerType = providerType,
                modelName = modelName,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = maxOutputTokens,
                writingIntensity = writingIntensity,
                dialectFocus = dialectFocus,
                customEndpointUrl = customEndpointUrl,
                customApiKey = customApiKey,
                customModelName = customModelName
            )
            _statusBanner.value = "تم حفظ إعدادات محرك الذكاء الاصطناعي."
        }
    }

    fun testAndSaveTelegramSettings(
        token: String,
        enablePolling: Boolean,
        allowedChatId: String
    ) {
        viewModelScope.launch {
            if (token.isBlank()) {
                telegramService.stopPolling()
                settingsStore.updateTelegramSettings("", false, "", allowedChatId)
                _telegramTestResult.value = Result.failure(IllegalArgumentException("تم إيقاف البوت لعدم وجود Token."))
                return@launch
            }
            val result = telegramClient.getMe(token)
            _telegramTestResult.value = result
            result.onSuccess { info ->
                settingsStore.updateTelegramSettings(
                    token = token,
                    enabled = enablePolling,
                    botUsername = info.username,
                    allowedChatId = allowedChatId
                )
                if (enablePolling) {
                    telegramService.startPollingIfEnabled()
                    _statusBanner.value = "تم ربط @${info.username} وتشغيل استقبال الأوامر."
                } else {
                    telegramService.stopPolling()
                    _statusBanner.value = "تم التحقق من @${info.username} وحفظ الإعدادات."
                }
            }.onFailure { err ->
                telegramService.stopPolling()
                _statusBanner.value = "فشل اختبار بوت تيليجرام: ${err.localizedMessage}"
            }
        }
    }

    fun toggleTelegramPolling(enable: Boolean) {
        viewModelScope.launch {
            val current = settings.value
            settingsStore.updateTelegramSettings(
                token = current.telegramBotToken,
                enabled = enable,
                botUsername = current.telegramBotUsername,
                allowedChatId = current.telegramAllowedChatId
            )
            if (enable && current.telegramBotToken.isNotBlank()) {
                telegramService.startPollingIfEnabled()
                _statusBanner.value = "تم تشغيل استقبال أوامر بوت تيليجرام."
            } else {
                telegramService.stopPolling()
                _statusBanner.value = "تم إيقاف استقبال أوامر بوت تيليجرام."
            }
        }
    }

    companion object {
        private const val TAG = "MainViewModel"
    }
}
