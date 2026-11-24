package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.abdoDataStore: DataStore<Preferences> by preferencesDataStore(name = "abdo_settings")

enum class AiProviderType(val displayName: String) {
    FIREBASE_GEMINI("Firebase AI Logic (Gemini)"),
    CUSTOM_OPENAI("مزود خارجي (OpenAI-Compatible)"),
    LOCAL_OLLAMA("خادم محلي / مفتوح (Ollama / vLLM)")
}

enum class WritingIntensity(val label: String, val instruction: String) {
    CALM("هادئ وودود", "اجعل النبرة هادئة، دافئة، ومتزنة بدون حدة."),
    REALISTIC("واقعي طبيعي", "اكتب بواقعية الشارع المصري بكل تلقائية وعفوية وبدون تجميل مصطنع."),
    BOLD("جرئ وحاد", "استخدم لغة حادة وجريئة وصادمة درامياً تعكس الصراع والانفعال الحقيقي بدون تخفيف."),
    DARK_SARCASTIC("ساخر ولاذع", "استخدم كوميديا سوداء وسخرية لاذعة وإفيهات جريئة حادة في المواقف المتوترة.")
}

data class EngineSettings(
    val providerType: AiProviderType = AiProviderType.FIREBASE_GEMINI,
    val modelName: String = "gemini-3.8-flash",
    val temperature: Double = 0.95,
    val topP: Double = 0.95,
    val maxOutputTokens: Int = 2048,
    val writingIntensity: WritingIntensity = WritingIntensity.REALISTIC,
    val dialectFocus: String = "عام",
    val customEndpointUrl: String = "",
    val customApiKey: String = "",
    val customModelName: String = "gpt-4o-mini",
    val telegramBotToken: String = "",
    val telegramBotEnabled: Boolean = false,
    val telegramBotUsername: String = "",
    val telegramAllowedChatId: String = ""
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val PROVIDER_TYPE = stringPreferencesKey("provider_type")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val TEMPERATURE = doublePreferencesKey("temperature")
        val TOP_P = doublePreferencesKey("top_p")
        val MAX_OUTPUT_TOKENS = intPreferencesKey("max_output_tokens")
        val WRITING_INTENSITY = stringPreferencesKey("writing_intensity")
        val DIALECT_FOCUS = stringPreferencesKey("dialect_focus")
        val CUSTOM_ENDPOINT_URL = stringPreferencesKey("custom_endpoint_url")
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CUSTOM_MODEL_NAME = stringPreferencesKey("custom_model_name")
        val TELEGRAM_BOT_TOKEN = stringPreferencesKey("telegram_bot_token")
        val TELEGRAM_BOT_ENABLED = booleanPreferencesKey("telegram_bot_enabled")
        val TELEGRAM_BOT_USERNAME = stringPreferencesKey("telegram_bot_username")
        val TELEGRAM_ALLOWED_CHAT_ID = stringPreferencesKey("telegram_allowed_chat_id")
    }

    val settingsFlow: Flow<EngineSettings> = context.abdoDataStore.data.map { prefs ->
        val providerRaw = prefs[Keys.PROVIDER_TYPE] ?: AiProviderType.FIREBASE_GEMINI.name
        val provider = enumValues<AiProviderType>().firstOrNull { it.name == providerRaw }
            ?: AiProviderType.FIREBASE_GEMINI
        val intensityRaw = prefs[Keys.WRITING_INTENSITY] ?: WritingIntensity.REALISTIC.name
        val intensity = enumValues<WritingIntensity>().firstOrNull { it.name == intensityRaw }
            ?: WritingIntensity.REALISTIC

        EngineSettings(
            providerType = provider,
            modelName = prefs[Keys.MODEL_NAME] ?: "gemini-3.8-flash",
            temperature = prefs[Keys.TEMPERATURE] ?: 0.95,
            topP = prefs[Keys.TOP_P] ?: 0.95,
            maxOutputTokens = prefs[Keys.MAX_OUTPUT_TOKENS] ?: 2048,
            writingIntensity = intensity,
            dialectFocus = prefs[Keys.DIALECT_FOCUS] ?: "عام",
            customEndpointUrl = prefs[Keys.CUSTOM_ENDPOINT_URL] ?: "",
            customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
            customModelName = prefs[Keys.CUSTOM_MODEL_NAME] ?: "gpt-4o-mini",
            telegramBotToken = prefs[Keys.TELEGRAM_BOT_TOKEN] ?: "",
            telegramBotEnabled = prefs[Keys.TELEGRAM_BOT_ENABLED] ?: false,
            telegramBotUsername = prefs[Keys.TELEGRAM_BOT_USERNAME] ?: "",
            telegramAllowedChatId = prefs[Keys.TELEGRAM_ALLOWED_CHAT_ID] ?: ""
        )
    }

    suspend fun updateAiSettings(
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
        context.abdoDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_TYPE] = providerType.name
            prefs[Keys.MODEL_NAME] = modelName
            prefs[Keys.TEMPERATURE] = temperature.coerceIn(0.0, 1.5)
            prefs[Keys.TOP_P] = topP.coerceIn(0.1, 1.0)
            prefs[Keys.MAX_OUTPUT_TOKENS] = maxOutputTokens.coerceIn(256, 8192)
            prefs[Keys.WRITING_INTENSITY] = writingIntensity.name
            prefs[Keys.DIALECT_FOCUS] = dialectFocus.ifBlank { "عام" }
            prefs[Keys.CUSTOM_ENDPOINT_URL] = customEndpointUrl.trim()
            prefs[Keys.CUSTOM_API_KEY] = customApiKey.trim()
            prefs[Keys.CUSTOM_MODEL_NAME] = customModelName.trim().ifBlank { "gpt-4o-mini" }
        }
    }

    suspend fun updateTelegramSettings(
        token: String,
        enabled: Boolean,
        botUsername: String,
        allowedChatId: String
    ) {
        context.abdoDataStore.edit { prefs ->
            prefs[Keys.TELEGRAM_BOT_TOKEN] = token.trim()
            prefs[Keys.TELEGRAM_BOT_ENABLED] = enabled
            prefs[Keys.TELEGRAM_BOT_USERNAME] = botUsername.trim()
            prefs[Keys.TELEGRAM_ALLOWED_CHAT_ID] = allowedChatId.trim()
        }
    }
}
