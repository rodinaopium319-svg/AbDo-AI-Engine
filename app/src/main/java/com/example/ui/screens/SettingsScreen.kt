package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderFactory
import com.example.core.DefaultEgyptianSeed
import com.example.data.prefs.AiProviderType
import com.example.data.prefs.EngineSettings
import com.example.data.prefs.WritingIntensity
import com.example.telegram.TelegramBotInfo
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    userEmail: String,
    userDisplayName: String,
    settings: EngineSettings,
    isTelegramPolling: Boolean,
    telegramTestResult: Result<TelegramBotInfo>?,
    onSaveAiSettings: (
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
    ) -> Unit,
    onTestAndSaveTelegram: (token: String, enablePolling: Boolean, allowedChatId: String) -> Unit,
    onToggleTelegramPolling: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var providerType by remember { mutableStateOf(settings.providerType) }
    var modelName by remember { mutableStateOf(settings.modelName) }
    var temperature by remember { mutableDoubleStateOf(settings.temperature) }
    var topP by remember { mutableDoubleStateOf(settings.topP) }
    var maxTokens by remember { mutableIntStateOf(settings.maxOutputTokens) }
    var writingIntensity by remember { mutableStateOf(settings.writingIntensity) }
    var dialectFocus by remember { mutableStateOf(settings.dialectFocus) }
    var customEndpoint by remember { mutableStateOf(settings.customEndpointUrl) }
    var customApiKey by remember { mutableStateOf(settings.customApiKey) }
    var customModelName by remember { mutableStateOf(settings.customModelName) }

    var botToken by remember { mutableStateOf(settings.telegramBotToken) }
    var botEnabled by remember { mutableStateOf(settings.telegramBotEnabled) }
    var allowedChatId by remember { mutableStateOf(settings.telegramAllowedChatId) }

    LaunchedEffect(settings) {
        providerType = settings.providerType
        modelName = settings.modelName
        temperature = settings.temperature
        topP = settings.topP
        maxTokens = settings.maxOutputTokens
        writingIntensity = settings.writingIntensity
        dialectFocus = settings.dialectFocus
        customEndpoint = settings.customEndpointUrl
        customApiKey = settings.customApiKey
        customModelName = settings.customModelName
        botToken = settings.telegramBotToken
        botEnabled = settings.telegramBotEnabled
        allowedChatId = settings.telegramAllowedChatId
    }

    val previewProvider = remember(providerType, customEndpoint, customApiKey, customModelName) {
        AiProviderFactory.resolve(
            settings.copy(
                providerType = providerType,
                customEndpointUrl = customEndpoint,
                customApiKey = customApiKey,
                customModelName = customModelName
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // AI Provider Settings
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.SmartToy, contentDescription = "إعدادات الذكاء الاصطناعي", tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "إعدادات محرك الذكاء الاصطناعي",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text("مزود النموذج (معمارية قابلة للتبديل)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiProviderType.entries.forEach { p ->
                            FilterChip(
                                selected = providerType == p,
                                onClick = { providerType = p },
                                label = { Text(p.displayName) },
                                modifier = Modifier.testTag("provider_chip_${p.name}")
                            )
                        }
                    }

                    if (providerType == AiProviderType.FIREBASE_GEMINI) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "يعمل عبر Firebase AI Logic و App Check بشكل مباشر بدون الحاجة لإدخال مفتاح API يدوياً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Text("نموذج Gemini", style = MaterialTheme.typography.labelLarge)
                        val geminiModels = listOf(
                            "gemini-3.8-flash" to "Gemini 3.8 Flash (افتراضي)",
                            "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite (أسرع)",
                            "gemini-4-argon" to "Gemini 4 Argon (الأقوى)"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            geminiModels.forEach { (id, title) ->
                                FilterChip(
                                    selected = modelName == id,
                                    onClick = { modelName = id },
                                    label = { Text(title) }
                                )
                            }
                        }
                    } else {
                        val isLocal = providerType == AiProviderType.LOCAL_OLLAMA
                        OutlinedTextField(
                            value = customEndpoint,
                            onValueChange = { customEndpoint = it },
                            label = { Text("رابط الـ API (Base URL)") },
                            placeholder = {
                                Text(if (isLocal) "http://10.0.2.2:11434" else "https://api.openai.com/v1")
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_endpoint_input")
                        )
                        OutlinedTextField(
                            value = customApiKey,
                            onValueChange = { customApiKey = it },
                            label = {
                                Text(if (isLocal) "مفتاح الـ API (اختياري للخادم المحلي)" else "مفتاح الـ API")
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_api_key_input")
                        )
                        OutlinedTextField(
                            value = customModelName,
                            onValueChange = { customModelName = it },
                            label = { Text("اسم النموذج") },
                            placeholder = {
                                Text(if (isLocal) "qwen2.5:14b أو llama3.1:8b" else "gpt-4o-mini")
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_model_input")
                        )
                    }

                    // Transparency Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("provider_transparency_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = "الشفافية وحدود المزود",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "ملاحظة الشفافية وحدود المزودين",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = previewProvider.providerLimitationNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "التطبيق لا يفرض أي فلاتر رقابية أو قوائم حظر كلمات من جانبه، ولا يدّعي أن أي مزود سحابي بلا قيود إذا كان المزود الأساسي يطبّق سياساته الخاصة.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("درجة الحرارة الافتراضية (Temperature)", style = MaterialTheme.typography.bodySmall)
                        Text(String.format("%.2f", temperature), color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = temperature.toFloat(),
                        onValueChange = { temperature = (it * 20).roundToInt() / 20.0 },
                        valueRange = 0.1f..1.5f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("تنوع الإبداع الافتراضي (Top-P)", style = MaterialTheme.typography.bodySmall)
                        Text(String.format("%.2f", topP), color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = topP.toFloat(),
                        onValueChange = { topP = (it * 20).roundToInt() / 20.0 },
                        valueRange = 0.5f..1.0f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("الحد الأقصى للرموز (Tokens)", style = MaterialTheme.typography.bodySmall)
                        Text("$maxTokens", color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = maxTokens.toFloat(),
                        onValueChange = { maxTokens = (it / 256f).roundToInt() * 256 },
                        valueRange = 512f..8192f
                    )

                    Text("مستوى الحدة والجرأة الافتراضي", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WritingIntensity.entries.forEach { intensity ->
                            FilterChip(
                                selected = writingIntensity == intensity,
                                onClick = { writingIntensity = intensity },
                                label = { Text(intensity.label) },
                                modifier = Modifier.testTag("settings_intensity_${intensity.name}")
                            )
                        }
                    }

                    Text("التركيز الإقليمي الافتراضي", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DefaultEgyptianSeed.regions.forEach { region ->
                            FilterChip(
                                selected = dialectFocus == region,
                                onClick = { dialectFocus = region },
                                label = { Text(region) },
                                modifier = Modifier.testTag("settings_dialect_$region")
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onSaveAiSettings(
                                providerType,
                                modelName,
                                temperature,
                                topP,
                                maxTokens,
                                writingIntensity,
                                dialectFocus,
                                customEndpoint,
                                customApiKey,
                                customModelName
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_ai_settings_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "حفظ", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("حفظ إعدادات الذكاء الاصطناعي")
                    }
                }
            }
        }

        // Telegram Bot Settings
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = "تيليجرام", tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = "ربط بوت تيليجرام",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isTelegramPolling) "متصل ويستقبل الأوامر (@${settings.telegramBotUsername})" else "غير متصل",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isTelegramPolling) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isTelegramPolling,
                            onCheckedChange = onToggleTelegramPolling,
                            enabled = settings.telegramBotToken.isNotBlank()
                        )
                    }

                    OutlinedTextField(
                        value = botToken,
                        onValueChange = { botToken = it },
                        label = { Text("Bot Token من @BotFather") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("telegram_token_input")
                    )

                    OutlinedTextField(
                        value = allowedChatId,
                        onValueChange = { allowedChatId = it },
                        label = { Text("معرّف المحادثة المسموح (Chat ID اختياري للحماية)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    telegramTestResult?.let { res ->
                        res.onSuccess { info ->
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = "نجاح")
                                    Text("تم الاتصال بالبوت: ${info.firstName} (@${info.username})")
                                }
                            }
                        }.onFailure { err ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err.localizedMessage ?: "فشل التحقق من البوت",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onTestAndSaveTelegram(botToken, true, allowedChatId)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_telegram_button")
                    ) {
                        Text("اختبار الاتصال وحفظ البوت")
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "الأوامر المدعومة: /start /help /generate /story /short /long /bulk /jobs /pause /resume /cancel /export /settings /stats",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // User Account Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "مستخدم AbDo AI Engine" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = userEmail.ifBlank { "متصل عبر Google" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("خروج")
                    }
                }
            }
        }
    }
}
