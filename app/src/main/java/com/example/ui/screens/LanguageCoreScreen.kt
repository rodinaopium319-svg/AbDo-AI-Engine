package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DefaultEgyptianSeed
import com.example.data.local.DictionaryEntity

@Composable
fun LanguageCoreScreen(
    entries: List<DictionaryEntity>,
    totalCount: Int,
    searchQuery: String,
    selectedCategory: String,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onUpsertEntry: (
        existingId: String?,
        term: String,
        category: String,
        meaning: String,
        example: String,
        region: String
    ) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onImportUri: (Uri, String) -> Unit,
    onExportUri: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    var editingEntry by remember { mutableStateOf<DictionaryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var exportFormatPending by remember { mutableStateOf("JSON") }
    var showExportMenu by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var fileName = "dataset.txt"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIdx) ?: fileName
                }
            }
            onImportUri(uri, fileName)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onExportUri(uri, exportFormatPending)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    text = "Egyptian Language Core ($totalCount)",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "قاعدة بيانات العامية المصرية مع تطبيع الهمزات والياء والتاء المربوطة ودعم استيراد قواميس Gboard الشخصية (TSV/CSV/JSON/TXT)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dict_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "إضافة", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("إضافة مصطلح")
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("text/*", "application/json", "text/csv", "*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dict_import_button")
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = "استيراد", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("استيراد ملف")
                    }
                    OutlinedButton(
                        onClick = { showExportMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("dict_export_button")
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "تصدير", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("تصدير")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    label = { Text("ابحث في القاعدة (بحث مطبّع للألف والياء والتاء)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dict_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == "ALL",
                            onClick = { onCategoryChange("ALL") },
                            label = { Text("الكل") }
                        )
                    }
                    items(DefaultEgyptianSeed.categories) { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = { onCategoryChange(key) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد نتائج مطابقة للبحث الحالي.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                DictionaryEntryCard(
                    entry = entry,
                    onEdit = { editingEntry = entry },
                    onDelete = { onDeleteEntry(entry.id) }
                )
            }
        }
    }

    if (showAddDialog || editingEntry != null) {
        DictionaryEditDialog(
            existing = editingEntry,
            onDismiss = {
                showAddDialog = false
                editingEntry = null
            },
            onSave = { term, category, meaning, example, region ->
                onUpsertEntry(editingEntry?.id, term, category, meaning, example, region)
                showAddDialog = false
                editingEntry = null
            }
        )
    }

    if (showExportMenu) {
        AlertDialog(
            onDismissRequest = { showExportMenu = false },
            title = { Text("تصدير قاعدة Egyptian Language Core") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختر تنسيق التصدير:")
                    listOf("JSON", "CSV", "TXT").forEach { fmt ->
                        OutlinedButton(
                            onClick = {
                                exportFormatPending = fmt
                                showExportMenu = false
                                exportLauncher.launch("egyptian_language_core.${fmt.lowercase()}")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تصدير بصيغة $fmt")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExportMenu = false }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun DictionaryEntryCard(
    entry: DictionaryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryLabel = DefaultEgyptianSeed.categories.firstOrNull { it.first == entry.category }?.second
        ?: entry.category
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.term,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل ${entry.term}")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف ${entry.term}")
                    }
                }
            }
            if (entry.meaning.isNotBlank()) {
                Text(entry.meaning, style = MaterialTheme.typography.bodyMedium)
            }
            if (entry.example.isNotBlank()) {
                Text(
                    text = "مثال: ${entry.example}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$categoryLabel • ${entry.region} • المصدر: ${entry.source}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DictionaryEditDialog(
    existing: DictionaryEntity?,
    onDismiss: () -> Unit,
    onSave: (term: String, category: String, meaning: String, example: String, region: String) -> Unit
) {
    var term by remember { mutableStateOf(existing?.term ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "vocabulary") }
    var meaning by remember { mutableStateOf(existing?.meaning ?: "") }
    var example by remember { mutableStateOf(existing?.example ?: "") }
    var region by remember { mutableStateOf(existing?.region ?: "عام") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "إضافة مصطلح مصري" else "تعديل مصطلح") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = term,
                    onValueChange = { term = it },
                    label = { Text("الكلمة أو التعبير") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DefaultEgyptianSeed.categories) { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = meaning,
                    onValueChange = { meaning = it },
                    label = { Text("المعنى / الاستخدام") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = example,
                    onValueChange = { example = it },
                    label = { Text("جملة مثال بالعامية") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DefaultEgyptianSeed.regions) { reg ->
                        FilterChip(
                            selected = region == reg,
                            onClick = { region = reg },
                            label = { Text(reg) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(term, category, meaning, example, region) },
                enabled = term.isNotBlank()
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
