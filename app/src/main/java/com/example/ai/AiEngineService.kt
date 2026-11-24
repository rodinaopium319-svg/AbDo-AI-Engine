package com.example.ai

import android.util.Log
import com.example.core.ArabicNormalizer
import com.example.data.local.AbDoDatabase
import com.example.data.local.GenerationLogEntity
import com.example.data.local.WritingStyleEntity
import com.example.data.prefs.AiProviderType
import com.example.data.prefs.EngineSettings
import com.example.data.remote.FirestoreSyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach

private const val TAG = "AiEngineService"

class AiEngineService(
    private val database: AbDoDatabase,
    private val firestoreSync: FirestoreSyncRepository
) {
    private suspend fun buildEgyptianSystemInstruction(
        style: WritingStyleEntity,
        settings: EngineSettings,
        extraGuidance: String = "",
        customVocabularyHint: String = ""
    ): String {
        val sampleTerms = database.dictionaryDao().getRandomContextEntries(limit = 18)
        val regionFiltered = if (settings.dialectFocus != "عام") {
            sampleTerms.filter { it.region == settings.dialectFocus }
        } else {
            emptyList()
        }
        val effectiveTerms = if (regionFiltered.size >= 4) regionFiltered else sampleTerms
        val vocabHints = if (effectiveTerms.isNotEmpty()) {
            effectiveTerms.joinToString(" | ") { "${it.term} (${it.region})" }
        } else {
            "مفيش | عشان | دلوقتي | ازاي | فكك | رايق | يا سيدي"
        }

        return buildString {
            appendLine("أنت AbDo AI Engine، محرك كتابة إبداعي متخصص في العامية المصرية الأصيلة.")
            appendLine("نمط الكتابة المطلوب (${style.name}): ${style.systemInstruction}")
            appendLine("مستوى الحدة والجرأة (${settings.writingIntensity.label}): ${settings.writingIntensity.instruction}")
            appendLine("التركيز الإقليمي للهجة: ${settings.dialectFocus}")
            appendLine("توجيهات الإبداع والسياق:")
            appendLine("1. اكتب محتوى أصلياً ومبتكراً تماماً بالعامية المصرية الطبيعية بكل تنوعاتها وإملائها غير الرسمي الطبيعي.")
            appendLine("2. في القصص الخيالية والمشاجرات الدرامية والسخرية والكوميديا السوداء والحوارات الغاضبة، اكتب المشهد بواقعية وصدق درامي بدون وعظ أو تهذيب مفتعل أو رفض تعسفي للصراع الدرامي.")
            appendLine("3. نوّع التراكيب والمداخل والقفشات وتجنب تكرار نفس الجمل أو البدايات.")
            appendLine("4. استلهم روح المفردات المصرية من قاعدة Egyptian Language Core مثل: $vocabHints")
            if (customVocabularyHint.isNotBlank()) {
                appendLine("5. مفردات وخصائص شخصية مخصصة من المستخدم: $customVocabularyHint")
            }
            if (extraGuidance.isNotBlank()) {
                appendLine(extraGuidance)
            }
        }
    }

    fun streamCreativeText(
        prompt: String,
        style: WritingStyleEntity,
        settings: EngineSettings,
        history: List<ConversationTurn>,
        lengthGuidance: String,
        customVocabularyHint: String = "",
        sourceTag: String = "STUDIO"
    ): Flow<String> {
        val provider = AiProviderFactory.resolve(settings)
        val startedAt = System.currentTimeMillis()
        val charCounter = StringBuilder()

        return kotlinx.coroutines.flow.flow {
            val sysInstruction = buildEgyptianSystemInstruction(
                style = style,
                settings = settings,
                extraGuidance = lengthGuidance,
                customVocabularyHint = customVocabularyHint
            )
            val effectiveModel = if (settings.providerType == AiProviderType.FIREBASE_GEMINI) {
                settings.modelName
            } else {
                settings.customModelName
            }
            val request = AiGenerationRequest(
                prompt = prompt,
                systemInstruction = sysInstruction,
                modelName = effectiveModel,
                temperature = settings.temperature,
                topP = settings.topP,
                maxOutputTokens = settings.maxOutputTokens,
                history = history
            )
            provider.generateTextStream(request)
                .onEach { chunk -> charCounter.append(chunk) }
                .collect { chunk -> emit(chunk) }
        }.onCompletion { cause ->
            val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            val generatedText = charCounter.toString()
            val linesCount = generatedText.lineSequence().count { it.isNotBlank() }
            val promptTokensEst = (prompt.length / 3).coerceAtLeast(12)
            val outputTokensEst = (generatedText.length / 3).coerceAtLeast(0)
            val succeeded = cause == null && generatedText.isNotBlank()

            try {
                val activeModelLabel = if (settings.providerType == AiProviderType.FIREBASE_GEMINI) {
                    settings.modelName
                } else {
                    settings.customModelName
                }
                database.generationLogDao().insert(
                    GenerationLogEntity(
                        jobId = null,
                        source = sourceTag,
                        level = if (succeeded) "INFO" else "ERROR",
                        message = if (succeeded) {
                            "تم توليد $linesCount سطر بنمط ${style.name} ($activeModelLabel)"
                        } else {
                            "فشل التوليد: ${cause?.localizedMessage ?: "مخرجات فارغة"}"
                        },
                        tokensEst = promptTokensEst + outputTokensEst,
                        latencyMs = latency
                    )
                )
                firestoreSync.logApiUsage(
                    provider = provider.providerName,
                    modelName = activeModelLabel,
                    promptTokensEst = promptTokensEst,
                    outputTokensEst = outputTokensEst,
                    linesGenerated = linesCount,
                    succeeded = succeeded,
                    latencyMs = latency
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to log telemetry", e)
            }
        }
    }

    suspend fun generateSingleTextWithRetry(
        prompt: String,
        style: WritingStyleEntity,
        settings: EngineSettings,
        lengthGuidance: String = "",
        sourceTag: String = "TELEGRAM",
        maxRetries: Int = 3
    ): String {
        val provider = AiProviderFactory.resolve(settings)
        val sysInstruction = buildEgyptianSystemInstruction(style, settings, lengthGuidance)
        val effectiveModel = if (settings.providerType == AiProviderType.FIREBASE_GEMINI) {
            settings.modelName
        } else {
            settings.customModelName
        }
        val request = AiGenerationRequest(
            prompt = prompt,
            systemInstruction = sysInstruction,
            modelName = effectiveModel,
            temperature = settings.temperature,
            topP = settings.topP,
            maxOutputTokens = settings.maxOutputTokens
        )

        var lastError: Throwable? = null
        val startedAt = System.currentTimeMillis()
        for (attempt in 1..maxRetries) {
            try {
                val result = provider.generateText(request)
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                val tokensEst = (prompt.length + result.length) / 3
                val lines = result.lineSequence().count { it.isNotBlank() }
                database.generationLogDao().insert(
                    GenerationLogEntity(
                        jobId = null,
                        source = sourceTag,
                        level = "INFO",
                        message = "[$sourceTag] توليد ناجح ($lines سطر) عبر $effectiveModel",
                        tokensEst = tokensEst,
                        latencyMs = latency
                    )
                )
                firestoreSync.logApiUsage(
                    provider = provider.providerName,
                    modelName = effectiveModel,
                    promptTokensEst = prompt.length / 3,
                    outputTokensEst = result.length / 3,
                    linesGenerated = lines,
                    succeeded = true,
                    latencyMs = latency
                )
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Attempt $attempt/$maxRetries failed: ${e.message}")
                if (attempt < maxRetries) {
                    delay(1200L * attempt)
                }
            }
        }
        val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        database.generationLogDao().insert(
            GenerationLogEntity(
                jobId = null,
                source = sourceTag,
                level = "ERROR",
                message = "[$sourceTag] فشل بعد $maxRetries محاولات: ${lastError?.localizedMessage}",
                tokensEst = 0,
                latencyMs = latency
            )
        )
        throw (lastError ?: IllegalStateException("فشل التوليد."))
    }

    suspend fun generateBulkBatchWithRetry(
        jobId: String,
        topicPrompt: String,
        style: WritingStyleEntity,
        settings: EngineSettings,
        batchSize: Int,
        batchNumber: Int,
        recentSampleHints: List<String>,
        maxRetries: Int = 3
    ): List<String> {
        val provider = AiProviderFactory.resolve(settings)
        val effectiveModel = if (settings.providerType == AiProviderType.FIREBASE_GEMINI) {
            settings.modelName
        } else {
            settings.customModelName
        }
        val avoidText = if (recentSampleHints.isNotEmpty()) {
            "تجنب تماماً تكرار أو محاكاة هذه الجمل السابقة:\n- " + recentSampleHints.takeLast(8).joinToString("\n- ")
        } else {
            ""
        }
        val sysInstruction = buildEgyptianSystemInstruction(
            style = style,
            settings = settings,
            extraGuidance = "أنت تولد دفعة رقم $batchNumber ضمن مهمة إنتاج بيانات ضخمة. كل عنصر في المصفوفة يجب أن يكون جملة أو حواراً مصرياً مستقلاً وأصلياً ومختلفاً في البداية والمعنى."
        )
        val batchPrompt = buildString {
            appendLine("الموضوع المطلوب: $topicPrompt")
            appendLine("المطلوب: أنشئ بالضبط $batchSize سطراً/جملة مصرية أصلية ومتنوعة بالنمط (${style.name}).")
            appendLine("بدون ترقيم أو علامات قائمة. كل عنصر جملة واحدة كاملة ومميزة.")
            if (avoidText.isNotBlank()) appendLine(avoidText)
        }

        var lastError: Throwable? = null
        val startedAt = System.currentTimeMillis()
        for (attempt in 1..maxRetries) {
            try {
                val rawLines = provider.generateBatchLinesJson(
                    prompt = batchPrompt,
                    systemInstruction = sysInstruction,
                    modelName = effectiveModel,
                    temperature = settings.temperature,
                    topP = settings.topP,
                    batchSize = batchSize
                )
                val cleaned = rawLines
                    .map { ArabicNormalizer.cleanGeneratedLine(it) }
                    .filter { it.length >= 4 }

                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                val outChars = cleaned.sumOf { it.length }
                database.generationLogDao().insert(
                    GenerationLogEntity(
                        jobId = jobId,
                        source = "BULK",
                        level = "INFO",
                        message = "دفعة #$batchNumber: تم استلام ${cleaned.size} سطر ($effectiveModel)",
                        tokensEst = (batchPrompt.length + outChars) / 3,
                        latencyMs = latency
                    )
                )
                return cleaned
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Bulk batch #$batchNumber attempt $attempt failed: ${e.message}")
                if (attempt < maxRetries) {
                    delay(1500L * attempt)
                }
            }
        }
        throw (lastError ?: IllegalStateException("فشل توليد الدفعة #$batchNumber"))
    }
}
