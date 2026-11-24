package com.example.ai

import com.example.data.prefs.AiProviderType
import com.example.data.prefs.EngineSettings
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ConversationTurn(
    val role: String, // "user" or "model"
    val text: String
)

data class AiGenerationRequest(
    val prompt: String,
    val systemInstruction: String,
    val modelName: String,
    val temperature: Double,
    val topP: Double = 0.95,
    val maxOutputTokens: Int,
    val history: List<ConversationTurn> = emptyList()
)

interface AiProvider {
    val providerName: String
    val providerLimitationNote: String
    suspend fun generateText(request: AiGenerationRequest): String
    fun generateTextStream(request: AiGenerationRequest): Flow<String>
    suspend fun generateBatchLinesJson(
        prompt: String,
        systemInstruction: String,
        modelName: String,
        temperature: Double,
        topP: Double,
        batchSize: Int
    ): List<String>
}

class FirebaseAiLogicProvider : AiProvider {
    override val providerName: String = "Firebase AI Logic"
    override val providerLimitationNote: String =
        "يعتمد على سياسات مزود Gemini السحابية؛ التطبيق لا يضيف فلاتر إضافية من جانبه، لكن المزود قد يرفض بعض الطلبات وفق قيوده الأساسية."

    private val permissiveSafetySettings = listOf(
        SafetySetting(HarmCategory.HARASSMENT, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.HATE_SPEECH, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.DANGEROUS_CONTENT, HarmBlockThreshold.ONLY_HIGH)
    )

    private val linesSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "lines" to Schema.array(
                    items = Schema.string(description = "Original Egyptian Arabic sentence or dialogue line"),
                    description = "Array of distinct original Egyptian Arabic lines"
                )
            )
        )
    }

    private fun requireFirebaseInitialized() {
        val initialized = try {
            FirebaseApp.getInstance()
            true
        } catch (_: Exception) {
            false
        }
        if (!initialized) {
            throw IllegalStateException(
                "خدمة Firebase AI Logic غير مهيأة في هذه النسخة (غياب google-services.json). اختر مزود OpenAI-Compatible أو Ollama من الإعدادات."
            )
        }
    }

    override suspend fun generateText(request: AiGenerationRequest): String {
        requireFirebaseInitialized()
        val model = Firebase.ai.generativeModel(
            modelName = request.modelName,
            generationConfig = generationConfig {
                temperature = request.temperature.toFloat().coerceIn(0f, 2f)
                topP = request.topP.toFloat().coerceIn(0.1f, 1f)
                maxOutputTokens = request.maxOutputTokens.coerceIn(128, 8192)
            },
            safetySettings = permissiveSafetySettings,
            systemInstruction = content { text(request.systemInstruction) }
        )

        val response = withTimeout(60_000L) {
            if (request.history.isEmpty()) {
                model.generateContent(request.prompt)
            } else {
                val chatHistory: List<Content> = request.history.map { turn ->
                    content(turn.role) { text(turn.text) }
                }
                val chat = model.startChat(history = chatHistory)
                chat.sendMessage(request.prompt)
            }
        }
        return response.text?.trim()
            ?: throw IllegalStateException("لم يُرجع المزود نصاً (قد يكون المحتوى مقيداً من جانب مزود النموذج الأساسي).")
    }

    override fun generateTextStream(request: AiGenerationRequest): Flow<String> = flow {
        requireFirebaseInitialized()
        val model = Firebase.ai.generativeModel(
            modelName = request.modelName,
            generationConfig = generationConfig {
                temperature = request.temperature.toFloat().coerceIn(0f, 2f)
                topP = request.topP.toFloat().coerceIn(0.1f, 1f)
                maxOutputTokens = request.maxOutputTokens.coerceIn(128, 8192)
            },
            safetySettings = permissiveSafetySettings,
            systemInstruction = content { text(request.systemInstruction) }
        )

        withTimeout(60_000L) {
            val stream = if (request.history.isEmpty()) {
                model.generateContentStream(request.prompt)
            } else {
                val contents = request.history.map { turn ->
                    content(turn.role) { text(turn.text) }
                } + content("user") { text(request.prompt) }
                model.generateContentStream(contents)
            }
            stream.collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    emit(text)
                }
            }
        }
    }

    override suspend fun generateBatchLinesJson(
        prompt: String,
        systemInstruction: String,
        modelName: String,
        temperature: Double,
        topP: Double,
        batchSize: Int
    ): List<String> {
        requireFirebaseInitialized()
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature.toFloat().coerceIn(0f, 2f)
                this.topP = topP.toFloat().coerceIn(0.1f, 1f)
                this.maxOutputTokens = 4096
                this.responseMimeType = "application/json"
                this.responseSchema = linesSchema
            },
            safetySettings = permissiveSafetySettings,
            systemInstruction = content { text(systemInstruction) }
        )

        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val rawJson = response.text?.trim()
            ?: throw IllegalStateException("لم يُرجع المزود دفعة صالحة (قد يكون الطلب مقيداً من جانب المزود).")
        val jsonObj = JSONObject(rawJson)
        val arr = jsonObj.optJSONArray("lines") ?: JSONArray()
        val result = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val line = arr.optString(i).trim()
            if (line.isNotBlank()) result.add(line)
        }
        return result
    }
}

class OpenAiCompatibleProvider(
    private val endpointUrl: String,
    private val apiKey: String,
    private val fallbackModel: String,
    private val requireApiKey: Boolean
) : AiProvider {
    override val providerName: String =
        if (requireApiKey) "مزود خارجي (OpenAI-Compatible)" else "خادم محلي / مفتوح (Ollama / vLLM)"
    override val providerLimitationNote: String =
        "تعتمد حدود المحتوى على النموذج والمزود الذي تربطه بنفسك (مثل OpenRouter أو Ollama أو vLLM)."

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun generateText(request: AiGenerationRequest): String = withContext(Dispatchers.IO) {
        require(endpointUrl.isNotBlank()) { "يرجى إدخال رابط الـ API الخاص بالمزود في الإعدادات." }
        if (requireApiKey) {
            require(apiKey.isNotBlank()) { "يرجى إدخال مفتاح الـ API الخاص بالمزود الخارجي في الإعدادات." }
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", request.systemInstruction))
            request.history.forEach { turn ->
                val role = if (turn.role == "model") "assistant" else "user"
                put(JSONObject().put("role", role).put("content", turn.text))
            }
            put(JSONObject().put("role", "user").put("content", request.prompt))
        }

        val bodyJson = JSONObject().apply {
            put("model", fallbackModel.ifBlank { request.modelName })
            put("messages", messages)
            put("temperature", request.temperature)
            put("top_p", request.topP)
            put("max_tokens", request.maxOutputTokens)
        }

        val normalizedUrl = endpointUrl.trimEnd('/')
        val fullUrl = when {
            normalizedUrl.endsWith("/chat/completions") -> normalizedUrl
            normalizedUrl.endsWith("/v1") -> "$normalizedUrl/chat/completions"
            else -> "$normalizedUrl/v1/chat/completions"
        }

        val builder = Request.Builder()
            .url(fullUrl)
            .addHeader("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            builder.addHeader("Authorization", "Bearer $apiKey")
        }

        val httpRequest = builder
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        withTimeout(60_000L) {
            client.newCall(httpRequest).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("خطأ من المزود (${resp.code}): ${raw.take(260)}")
                }
                val parsed = JSONObject(raw)
                val choices = parsed.getJSONArray("choices")
                val contentText = choices.getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                contentText.trim()
            }
        }
    }

    override fun generateTextStream(request: AiGenerationRequest): Flow<String> = flow {
        val text = generateText(request)
        emit(text)
    }

    override suspend fun generateBatchLinesJson(
        prompt: String,
        systemInstruction: String,
        modelName: String,
        temperature: Double,
        topP: Double,
        batchSize: Int
    ): List<String> {
        val text = generateText(
            AiGenerationRequest(
                prompt = "$prompt\nأرجع $batchSize سطراً مصرياً فقط، كل سطر في سطر منفصل بدون ترقيم.",
                systemInstruction = systemInstruction,
                modelName = modelName,
                temperature = temperature,
                topP = topP,
                maxOutputTokens = 3000
            )
        )
        return text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    }
}

object AiProviderFactory {
    private val firebaseProvider by lazy { FirebaseAiLogicProvider() }

    fun resolve(settings: EngineSettings): AiProvider {
        return when (settings.providerType) {
            AiProviderType.FIREBASE_GEMINI -> firebaseProvider
            AiProviderType.CUSTOM_OPENAI -> OpenAiCompatibleProvider(
                endpointUrl = settings.customEndpointUrl,
                apiKey = settings.customApiKey,
                fallbackModel = settings.customModelName,
                requireApiKey = true
            )
            AiProviderType.LOCAL_OLLAMA -> OpenAiCompatibleProvider(
                endpointUrl = settings.customEndpointUrl,
                apiKey = settings.customApiKey,
                fallbackModel = settings.customModelName,
                requireApiKey = false
            )
        }
    }
}
