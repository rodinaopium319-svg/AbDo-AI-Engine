package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.local.BulkJobEntity
import com.example.data.local.GeneratedLineEntity
import com.example.data.local.WritingStyleEntity
import java.io.File
import java.text.NumberFormat
import java.util.Locale

@Composable
fun BulkGeneratorScreen(
    styles: List<WritingStyleEntity>,
    jobs: List<BulkJobEntity>,
    previewJobId: String?,
    previewLines: List<GeneratedLineEntity>,
    getJobFiles: (String) -> List<File>,
    onStartBulkJob: (
        title: String,
        prompt: String,
        style: WritingStyleEntity,
        targetLines: Int,
        fileCount: Int,
        outputFormat: String
    ) -> Unit,
    onPauseJob: (String) -> Unit,
    onResumeJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
    onTogglePreview: (String) -> Unit,
    onSaveFileToUri: (jobId: String, file: File, targetUri: Uri) -> Unit
) {
    val context = LocalContext.current
    val numberFmt = remember { NumberFormat.getInstance(Locale("ar", "EG")) }

    var jobTitle by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var selectedStyleId by remember { mutableStateOf("casual") }
    var targetLinesText by remember { mutableStateOf("10000") }
    var fileCount by remember { mutableIntStateOf(2) }
    var outputFormat by remember { mutableStateOf("TXT") }

    var pendingSaveJobAndFile by remember { mutableStateOf<Pair<String, File>?>(null) }
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val pending = pendingSaveJobAndFile
        if (uri != null && pending != null) {
            onSaveFileToUri(pending.first, pending.second, uri)
        }
        pendingSaveJobAndFile = null
    }

    val selectedStyle = remember(styles, selectedStyleId) {
        styles.firstOrNull { it.id == selectedStyleId } ?: styles.firstOrNull()
    }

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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "محرك التوليد الضخم",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "إنتاج دفعات متدفقة (10,000 / 50,000 / 100,000+ سطر) مع فحص التكرار ببصمة SHA-256 وحفظ فوري",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = jobTitle,
                            onValueChange = { jobTitle = it },
                            label = { Text("اسم المهمة (اختياري)") },
                            placeholder = { Text("مثال: قاعدة حوارات ساخرة 10 آلاف سطر") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("موضوع أو مجال التوليد الضخم") },
                            placeholder = { Text("مثال: جمل وردود مصرية يومية في المواصلات والشغل والسوشيال ميديا") },
                            minLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bulk_prompt_input")
                        )

                        Text("نمط الكتابة", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(styles, key = { it.id }) { style ->
                                FilterChip(
                                    selected = style.id == selectedStyle?.id,
                                    onClick = { selectedStyleId = style.id },
                                    label = { Text(style.name) }
                                )
                            }
                        }

                        Text("عدد السطور المطلوب", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val presets = listOf(1000, 10_000, 50_000, 100_000)
                            items(presets) { preset ->
                                FilterChip(
                                    selected = targetLinesText == preset.toString(),
                                    onClick = { targetLinesText = preset.toString() },
                                    label = { Text(numberFmt.format(preset)) },
                                    modifier = Modifier.testTag("bulk_preset_$preset")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = targetLinesText,
                                onValueChange = { input ->
                                    targetLinesText = input.filter { it.isDigit() }
                                },
                                label = { Text("عدد السطور") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bulk_lines_input")
                            )
                            OutlinedTextField(
                                value = fileCount.toString(),
                                onValueChange = { input ->
                                    val num = input.filter { it.isDigit() }.toIntOrNull()
                                    if (num != null) fileCount = num.coerceIn(1, 50)
                                },
                                label = { Text("عدد الملفات") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.7f)
                            )
                        }

                        Text("تنسيق التصدير", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("TXT", "JSON", "CSV").forEach { fmt ->
                                FilterChip(
                                    selected = outputFormat == fmt,
                                    onClick = { outputFormat = fmt },
                                    label = { Text(fmt) },
                                    modifier = Modifier.testTag("bulk_format_$fmt")
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val style = selectedStyle ?: return@Button
                                val target = targetLinesText.toIntOrNull()?.coerceIn(10, 500_000) ?: 10_000
                                onStartBulkJob(
                                    jobTitle,
                                    prompt,
                                    style,
                                    target,
                                    fileCount,
                                    outputFormat
                                )
                            },
                            enabled = selectedStyle != null,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("bulk_start_button")
                        ) {
                            Icon(Icons.Filled.RocketLaunch, contentDescription = "بدء التوليد الضخم")
                            Spacer(Modifier.size(8.dp))
                            Text("بدء مهمة التوليد الضخم", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "المهام النشطة والسابقة (${jobs.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
            )
        }

        if (jobs.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = "لم يتم إنشاء أي مهمة توليد ضخمة بعد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(jobs, key = { it.id }) { job ->
                val files = remember(job.id, job.generatedLines, job.status) {
                    getJobFiles(job.id)
                }
                BulkJobCard(
                    job = job,
                    files = files,
                    isPreviewOpen = previewJobId == job.id,
                    previewLines = if (previewJobId == job.id) previewLines else emptyList(),
                    onPause = { onPauseJob(job.id) },
                    onResume = { onResumeJob(job.id) },
                    onCancel = { onCancelJob(job.id) },
                    onDelete = { onDeleteJob(job.id) },
                    onTogglePreview = { onTogglePreview(job.id) },
                    onSaveFile = { file ->
                        pendingSaveJobAndFile = job.id to file
                        createDocLauncher.launch(file.name)
                    },
                    onShareFile = { file ->
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/*"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "مشاركة ${file.name}"))
                    }
                )
            }
        }
    }
}

@Composable
private fun BulkJobCard(
    job: BulkJobEntity,
    files: List<File>,
    isPreviewOpen: Boolean,
    previewLines: List<GeneratedLineEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onTogglePreview: () -> Unit,
    onSaveFile: (File) -> Unit,
    onShareFile: (File) -> Unit
) {
    val progress = if (job.targetLines > 0) {
        (job.generatedLines.toFloat() / job.targetLines.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${job.id} • ${job.modeName} • ${job.outputFormat} (${job.fileCount} ملف)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = when (job.status) {
                        "COMPLETED" -> MaterialTheme.colorScheme.tertiaryContainer
                        "RUNNING" -> MaterialTheme.colorScheme.primaryContainer
                        "FAILED", "CANCELLED" -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = job.status,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "المؤكد: ${job.generatedLines} / ${job.targetLines} (${(progress * 100).toInt()}%)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "مكرر متجاهل: ${job.duplicateSkipped}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!job.errorMessage.isNullOrBlank()) {
                Text(
                    text = job.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (job.status == "RUNNING") {
                    OutlinedButton(onClick = onPause) {
                        Icon(Icons.Filled.Pause, contentDescription = "إيقاف مؤقت", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("إيقاف")
                    }
                    OutlinedButton(onClick = onCancel) {
                        Icon(Icons.Filled.Cancel, contentDescription = "إلغاء", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("إلغاء")
                    }
                } else if (job.status == "PAUSED" || job.status == "FAILED") {
                    Button(onClick = onResume) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "استئناف", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("استئناف")
                    }
                }
                TextButton(onClick = onTogglePreview) {
                    Icon(Icons.Filled.Visibility, contentDescription = "معاينة", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(if (isPreviewOpen) "إخفاء المعاينة" else "معاينة حية")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف المهمة")
                }
            }

            if (files.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الملفات الجاهزة (${files.size}):", style = MaterialTheme.typography.labelMedium)
                    files.forEach { file ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${file.name} (${(file.length() / 1024).coerceAtLeast(1)} KB)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onSaveFile(file) }) {
                                Icon(Icons.Filled.Download, contentDescription = "حفظ ${file.name}")
                            }
                            IconButton(onClick = { onShareFile(file) }) {
                                Icon(Icons.Filled.Share, contentDescription = "مشاركة ${file.name}")
                            }
                        }
                    }
                }
            }

            if (isPreviewOpen && previewLines.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "أحدث السطور المولدة:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        previewLines.take(12).forEach { line ->
                            Text(
                                text = "${line.lineIndex + 1}. ${line.text}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
