package com.example.telegram

import android.util.Log
import com.example.ai.AiEngineService
import com.example.bulk.BulkGenerationManager
import com.example.core.DefaultEgyptianSeed
import com.example.data.local.AbDoDatabase
import com.example.data.local.GenerationLogEntity
import com.example.data.prefs.EngineSettings
import com.example.data.prefs.SettingsDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "TelegramBotService"

class TelegramBotService(
    private val client: TelegramBotClient,
    private val database: AbDoDatabase,
    private val aiEngine: AiEngineService,
    private val bulkManager: BulkGenerationManager,
    private val settingsStore: SettingsDataStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null
    private var lastUpdateOffset: Long = 0L

    private val _isPolling = MutableStateFlow(false)
    val isPolling: StateFlow<Boolean> = _isPolling.asStateFlow()

    fun startPollingIfEnabled() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            _isPolling.value = true
            logInfo("تم تشغيل خدمة استقبال أوامر بوت تيليجرام.")
            try {
                while (true) {
                    val settings = settingsStore.settingsFlow.first()
                    if (!settings.telegramBotEnabled || settings.telegramBotToken.isBlank()) {
                        break
                    }
                    try {
                        val updates = client.getUpdates(settings.telegramBotToken, lastUpdateOffset)
                        for (msg in updates) {
                            lastUpdateOffset = msg.updateId + 1
                            if (settings.telegramAllowedChatId.isNotBlank() &&
                                msg.chatId.toString() != settings.telegramAllowedChatId
                            ) {
                                continue
                            }
                            handleCommand(msg, settings)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Polling error: ${e.message}")
                        delay(3000L)
                    }
                    delay(800L)
                }
            } finally {
                _isPolling.value = false
            }
        }
    }

    fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
        _isPolling.value = false
    }

    private suspend fun handleCommand(msg: TelegramIncomingMessage, settings: EngineSettings) {
        val parts = msg.text.trim().split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase().substringBefore("@")
        val arg = parts.getOrNull(1)?.trim().orEmpty()
        val token = settings.telegramBotToken

        logInfo("أمر من ${msg.senderName} (${msg.chatId}): $cmd")

        when (cmd) {
            "/start" -> {
                client.sendMessage(
                    token,
                    msg.chatId,
                    "أهلاً بك في AbDo AI Engine!\nمحرك الكتابة الإبداعية بالعامية المصرية وتوليد الملفات الضخمة.\nاستخدم /help لعرض كل الأوامر."
                )
            }
            "/help" -> {
                client.sendMessage(
                    token,
                    msg.chatId,
                    """
                    أوامر AbDo AI Engine:
                    /generate <الموضوع> - توليد نص مصري إبداعي
                    /story <الفكرة> - قصة مصرية خيالية
                    /short <الموضوع> - نص قصير سريع
                    /long <الموضوع> - نص طويل مفصل
                    /bulk <العدد> <التنسيق TXT|JSON|CSV> <الموضوع> - مهمة توليد ضخمة
                    /jobs - عرض المهام الحالية والسابقة
                    /pause <job_id> - إيقاف مؤقت لمهمة
                    /resume <job_id> - استكمال مهمة
                    /cancel <job_id> - إلغاء مهمة
                    /export <job_id> - إرسال ملفات المهمة
                    /settings - عرض إعدادات النموذج الحالية
                    /stats - إحصائيات التوليد والقاعدة
                    """.trimIndent()
                )
            }
            "/generate", "/story", "/short", "/long" -> {
                val prompt = arg.ifBlank { "موقف كوميدي مصري في المواصلات الصبح" }
                val modeId = when (cmd) {
                    "/story" -> "story"
                    "/long" -> "long_form"
                    else -> "casual"
                }
                val lengthHint = when (cmd) {
                    "/short" -> "اكتب فقرة قصيرة خاطفة من 3 إلى 5 سطور فقط."
                    "/long" -> "اكتب نصاً طويلاً مفصلاً من عدة فقرات مترابطة."
                    else -> "اكتب نصاً متوسط الطول متقناً."
                }
                val style = database.writingStyleDao().getById(modeId)
                    ?: DefaultEgyptianSeed.defaultStyles().first()
                client.sendMessage(token, msg.chatId, "جاري التوليد بالعامية المصرية...")
                try {
                    val result = aiEngine.generateSingleTextWithRetry(
                        prompt = prompt,
                        style = style,
                        settings = settings,
                        lengthGuidance = lengthHint,
                        sourceTag = "TELEGRAM"
                    )
                    client.sendMessage(token, msg.chatId, result)
                } catch (e: Exception) {
                    client.sendMessage(token, msg.chatId, "تعذر التوليد: ${e.localizedMessage}")
                }
            }
            "/bulk" -> {
                val tokens = arg.split(Regex("\\s+"), limit = 3)
                val lineCount = tokens.getOrNull(0)?.toIntOrNull()?.coerceIn(10, 100_000) ?: 1000
                val format = tokens.getOrNull(1)?.uppercase()?.takeIf { it in listOf("TXT", "JSON", "CSV") } ?: "TXT"
                val topic = tokens.getOrNull(2)?.ifBlank { null }
                    ?: "جمل وحوارات مصرية متنوعة من الحياة اليومية"
                val style = database.writingStyleDao().getById("casual")
                    ?: DefaultEgyptianSeed.defaultStyles().first()
                val jobId = bulkManager.startNewJob(
                    title = "Telegram: ${topic.take(30)}",
                    prompt = topic,
                    style = style,
                    targetLines = lineCount,
                    fileCount = if (lineCount >= 10_000) 2 else 1,
                    outputFormat = format,
                    settings = settings
                )
                client.sendMessage(
                    token,
                    msg.chatId,
                    "تم بدء مهمة التوليد الضخم!\nالمعرف: $jobId\nالسطور المطلوبة: $lineCount\nالتنسيق: $format\nتابع التقدم بالأمر /jobs"
                )
            }
            "/jobs" -> {
                val jobs = database.bulkJobDao().observeAllJobs().first().take(8)
                if (jobs.isEmpty()) {
                    client.sendMessage(token, msg.chatId, "لا توجد مهام توليد ضخمة حالياً.")
                } else {
                    val summary = jobs.joinToString("\n\n") { j ->
                        "ID: ${j.id}\nالعنوان: ${j.title}\nالحالة: ${j.status} (${j.generatedLines}/${j.targetLines}) | مكرر متجاهل: ${j.duplicateSkipped}"
                    }
                    client.sendMessage(token, msg.chatId, summary)
                }
            }
            "/pause" -> {
                if (arg.isBlank()) {
                    client.sendMessage(token, msg.chatId, "استخدم: /pause <job_id>")
                } else {
                    bulkManager.pauseJob(arg)
                    client.sendMessage(token, msg.chatId, "تم طلب إيقاف المهمة $arg مؤقتاً.")
                }
            }
            "/resume" -> {
                if (arg.isBlank()) {
                    client.sendMessage(token, msg.chatId, "استخدم: /resume <job_id>")
                } else {
                    bulkManager.resumeJob(arg, settings)
                    client.sendMessage(token, msg.chatId, "تم استئناف المهمة $arg.")
                }
            }
            "/cancel" -> {
                if (arg.isBlank()) {
                    client.sendMessage(token, msg.chatId, "استخدم: /cancel <job_id>")
                } else {
                    bulkManager.cancelJob(arg)
                    client.sendMessage(token, msg.chatId, "تم إلغاء المهمة $arg.")
                }
            }
            "/export" -> {
                val targetId = arg.ifBlank {
                    database.bulkJobDao().observeAllJobs().first().firstOrNull()?.id.orEmpty()
                }
                val files = bulkManager.getJobOutputFiles(targetId)
                if (files.isEmpty()) {
                    client.sendMessage(token, msg.chatId, "لم يتم العثور على ملفات جاهزة للمهمة $targetId.")
                } else {
                    client.sendMessage(token, msg.chatId, "جاري إرسال ${files.size} ملف للمهمة $targetId...")
                    files.forEach { f ->
                        client.sendDocument(token, msg.chatId, f, "ملف AbDo AI Engine: ${f.name}")
                    }
                }
            }
            "/settings" -> {
                client.sendMessage(
                    token,
                    msg.chatId,
                    "المزود: ${settings.providerType.displayName}\nالنموذج: ${settings.modelName}\nالحرارة: ${settings.temperature}\nأقصى طول: ${settings.maxOutputTokens}"
                )
            }
            "/stats" -> {
                val totalLines = database.bulkJobDao().observeTotalGeneratedLines().first()
                val dictCount = database.dictionaryDao().countOnce()
                val apiCalls = database.generationLogDao().observeApiCallCount().first()
                client.sendMessage(
                    token,
                    msg.chatId,
                    "إحصائيات AbDo AI Engine:\n- إجمالي السطور المولدة: $totalLines\n- مدخلات قاعدة اللغة المصرية: $dictCount\n- طلبات الذكاء الاصطناعي الناجحة: $apiCalls"
                )
            }
            else -> {
                client.sendMessage(token, msg.chatId, "أمر غير معروف. أرسل /help لعرض الأوامر المتاحة.")
            }
        }
    }

    private suspend fun logInfo(message: String) {
        database.generationLogDao().insert(
            GenerationLogEntity(
                jobId = null,
                source = "TELEGRAM",
                level = "INFO",
                message = message
            )
        )
    }
}
