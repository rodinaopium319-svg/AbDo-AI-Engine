package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiProviderFactory
import com.example.ai.ConversationTurn
import com.example.core.DefaultEgyptianSeed
import com.example.data.local.WritingStyleEntity
import com.example.data.prefs.EngineSettings
import com.example.data.prefs.WritingIntensity
import com.example.ui.StudioState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneratorStudioScreen(
    styles: List<WritingStyleEntity>,
    settings: EngineSettings,
    studioState: StudioState,
    conversationMemory: List<ConversationTurn>,
    onGenerate: (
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
    ) -> Unit,
    onClearMemory: () -> Unit,
    onSaveCustomStyle: (name: String, description: String, instruction: String, temperature: Double) -> Unit
) {
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var selectedStyleId by remember { mutableStateOf("casual") }
    var temperature by remember { mutableDoubleStateOf(settings.temperature) }
    var topP by remember { mutableDoubleStateOf(settings.topP) }
    var maxTokens by remember { mutableIntStateOf(settings.maxOutputTokens) }
    var selectedIntensity by remember { mutableStateOf(settings.writingIntensity) }
    var selectedDialect by remember { mutableStateOf(settings.dialectFocus) }
    var customVocabularyHint by remember { mutableStateOf("") }
    var selectedLengthIndex by remember { mutableIntStateOf(1) } // 0=short, 1=medium, 2=long
    var keepMemory by remember { mutableStateOf(true) }
    var showCreateStyleDialog by remember { mutableStateOf(false) }

    val selectedStyle = remember(styles, selectedStyleId) {
        styles.firstOrNull { it.id == selectedStyleId } ?: styles.firstOrNull()
    }
    val activeProvider = remember(settings) { AiProviderFactory.resolve(settings) }

    LaunchedEffect(selectedStyle?.id) {
        selectedStyle?.let { temperature = it.temperature }
    }

    LaunchedEffect(settings.topP, settings.writingIntensity, settings.dialectFocus) {
        topP = settings.topP
        selectedIntensity = settings.writingIntensity
        selectedDialect = settings.dialectFocus
    }

    val lengthOptions = listOf(
        "قصير" to "اكتب نصاً قصيراً ومكثفاً من 3 إلى 6 أسطر فقط.",
        "متوسط" to "اكتب نصاً متوسط الطول ومتوازن التفاصيل.",
        "طويل" to "اكتب نصاً طويلاً غنياً بالتفاصيل والسياق المترابط."
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "استوديو الكتابة المصرية",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "توليد أصلي فوري باللهجة المصرية مدعوم بقاعدة اللغة",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreateStyleDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_custom_style_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "شخصية جديدة", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("شخصية مخصصة")
                    }
                }

                // Active provider transparency badge
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = "معلومات المزود",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "المزود النشط: ${activeProvider.providerName}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeProvider.providerLimitationNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Writing Modes Selector
                Text(
                    text = "نمط الكتابة (${styles.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(styles, key = { it.id }) { style ->
                        val isSelected = style.id == selectedStyle?.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedStyleId = style.id },
                            label = { Text(style.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("style_chip_${style.id}")
                        )
                    }
                }

                if (selectedStyle != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${selectedStyle.description}\nالتوجيه: ${selectedStyle.systemInstruction}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Prompt Input
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("اكتب فكرتك أو المشهد المطلوب بالعامية أو الفصحى") },
                    placeholder = { Text("مثال: اكتب خناقة كوميدية أو حوار ساخر بين راكب وسواق ميكروباص في زحمة كوبري أكتوبر...") },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_prompt_input")
                )

                // Custom Vocabulary & Character Persona Hint
                OutlinedTextField(
                    value = customVocabularyHint,
                    onValueChange = { customVocabularyHint = it },
                    label = { Text("مفردات أو سمات شخصية مخصصة (اختياري)") },
                    placeholder = { Text("مثال: شخصية عصبية، إفيهات قهوة بلدي، ألفاظ إسكندراني، أسلوب حواري سريع") },
                    minLines = 1,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_vocab_hint_input")
                )

                // Tone, Dialect, Length & Creativity Controls Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("مستوى الحدة والجرأة", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WritingIntensity.entries.forEach { intensity ->
                                FilterChip(
                                    selected = selectedIntensity == intensity,
                                    onClick = { selectedIntensity = intensity },
                                    label = { Text(intensity.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("intensity_chip_${intensity.name}")
                                )
                            }
                        }
                        Text(
                            text = selectedIntensity.instruction,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text("التركيز الإقليمي للهجة", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DefaultEgyptianSeed.regions.forEach { region ->
                                FilterChip(
                                    selected = selectedDialect == region,
                                    onClick = { selectedDialect = region },
                                    label = { Text(region) },
                                    modifier = Modifier.testTag("dialect_chip_$region")
                                )
                            }
                        }

                        Text("طول المخرجات", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            lengthOptions.forEachIndexed { idx, pair ->
                                FilterChip(
                                    selected = selectedLengthIndex == idx,
                                    onClick = {
                                        selectedLengthIndex = idx
                                        maxTokens = when (idx) {
                                            0 -> 512
                                            1 -> 1536
                                            else -> 4096
                                        }
                                    },
                                    label = { Text(pair.first) },
                                    modifier = Modifier.testTag("length_chip_$idx")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("درجة الحرارة (Temperature)", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = String.format("%.2f", temperature),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = temperature.toFloat(),
                            onValueChange = { temperature = ((it * 20).roundToInt() / 20.0) },
                            valueRange = 0.1f..1.5f,
                            modifier = Modifier.testTag("studio_temperature_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تنوع المفردات والإبداع (Top-P)", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = String.format("%.2f", topP),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = topP.toFloat(),
                            onValueChange = { topP = ((it * 20).roundToInt() / 20.0) },
                            valueRange = 0.5f..1.0f,
                            modifier = Modifier.testTag("studio_top_p_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ذاكرة السياق والحوار", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (conversationMemory.isEmpty()) "تحافظ على استمرارية الشخصيات والأحداث"
                                    else "${conversationMemory.size / 2} تبادلات محفوظة في السياق",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (conversationMemory.isNotEmpty()) {
                                IconButton(onClick = onClearMemory) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "مسح الذاكرة")
                                }
                            }
                            Switch(
                                checked = keepMemory,
                                onCheckedChange = { keepMemory = it },
                                modifier = Modifier.testTag("studio_memory_switch")
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val styleToUse = selectedStyle ?: return@Button
                        onGenerate(
                            prompt,
                            styleToUse,
                            temperature,
                            topP,
                            maxTokens,
                            selectedIntensity,
                            selectedDialect,
                            customVocabularyHint,
                            lengthOptions[selectedLengthIndex].second,
                            keepMemory
                        )
                    },
                    enabled = studioState !is StudioState.Loading && selectedStyle != null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("studio_generate_button")
                ) {
                    if (studioState is StudioState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = "توليد", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("توليد نص مصري أصلي", style = MaterialTheme.typography.titleMedium)
                    }
                }

                // Live Output Card
                StudioOutputCard(
                    studioState = studioState,
                    onCopy = { text ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("AbDo AI", text))
                    },
                    onShare = { text ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "مشاركة النص"))
                    }
                )
            }
        }
    }

    if (showCreateStyleDialog) {
        CreateCustomStyleDialog(
            onDismiss = { showCreateStyleDialog = false },
            onSave = { name, desc, instr, temp ->
                onSaveCustomStyle(name, desc, instr, temp)
                showCreateStyleDialog = false
            }
        )
    }
}

@Composable
private fun StudioOutputCard(
    studioState: StudioState,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit
) {
    when (studioState) {
        is StudioState.Idle -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.padding(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "المخرجات الحية ستظهر هنا فور بدء التوليد...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is StudioState.Loading -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("جاري استدعاء النموذج وتجهيز الصياغة المصرية...")
                }
            }
        }
        is StudioState.Error -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = studioState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        is StudioState.Streaming, is StudioState.Success -> {
            val outputText = if (studioState is StudioState.Streaming) studioState.text else (studioState as StudioState.Success).text
            val isStreaming = studioState is StudioState.Streaming
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_output_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isStreaming) "جاري البث المباشر..." else "النص المولد",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            IconButton(onClick = { onCopy(outputText) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ")
                            }
                            IconButton(onClick = { onShare(outputText) }) {
                                Icon(Icons.Filled.Share, contentDescription = "مشاركة")
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = outputText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateCustomStyleDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, instruction: String, temperature: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }
    var temp by remember { mutableDoubleStateOf(0.95) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء شخصية كتابة مخصصة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الشخصية") },
                    placeholder = { Text("مثال: قهوجي إسكندراني ساخر") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_style_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف مختصر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("تعليمات الأسلوب والنبرة والشخصية") },
                    placeholder = { Text("حدد المفردات، النبرة (ساخرة/حادة/كوميدية)، والبيئة...") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_style_instruction_input")
                )
                Text("الحرارة المقترحة: ${String.format("%.2f", temp)}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = temp.toFloat(),
                    onValueChange = { temp = (it * 20).roundToInt() / 20.0 },
                    valueRange = 0.1f..1.5f
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, instruction, temp) },
                enabled = name.isNotBlank() && instruction.isNotBlank(),
                modifier = Modifier.testTag("save_custom_style_confirm")
            ) {
                Text("حفظ الشخصية")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
