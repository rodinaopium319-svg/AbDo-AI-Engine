package com.example.core

import com.example.data.local.DictionaryEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID

/**
 * Parses authorized external Egyptian Arabic datasets & open-source personal dictionaries:
 * - Gboard Personal Dictionary TSV/TXT (# Gboard Dictionary version:1 -> shortcut\tword\tlocale)
 * - CSV (term,category,meaning,example,region)
 * - JSON (array of objects or {"entries": [...]})
 * - TXT (plain lines or pipe-delimited term|meaning|category|region)
 *
 * Also handles exporting the Egyptian Language Core database to CSV, JSON, or TXT.
 */
object DatasetImporter {

    data class ImportResult(
        val entries: List<DictionaryEntity>,
        val skippedCount: Int,
        val detectedFormat: String
    )

    fun parseStream(inputStream: InputStream, fileNameHint: String): ImportResult {
        val rawText = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { it.readText() }
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return ImportResult(emptyList(), 0, "EMPTY")
        }

        val lowerName = fileNameHint.lowercase()
        return when {
            lowerName.endsWith(".json") || trimmed.startsWith("[") || trimmed.startsWith("{") -> {
                parseJson(trimmed)
            }
            trimmed.startsWith("# Gboard Dictionary", ignoreCase = true) -> {
                parseGboardTsv(trimmed)
            }
            lowerName.endsWith(".csv") || looksLikeCsv(trimmed) -> {
                parseCsv(trimmed)
            }
            else -> {
                parseTxtOrTsv(trimmed)
            }
        }
    }

    private fun looksLikeCsv(text: String): Boolean {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        return firstLine.contains(",") && !firstLine.contains("\t")
    }

    private fun parseGboardTsv(text: String): ImportResult {
        val entries = mutableListOf<DictionaryEntity>()
        var skipped = 0
        val now = System.currentTimeMillis()
        for (line in text.lineSequence()) {
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) continue
            val parts = clean.split("\t")
            val word = when {
                parts.size >= 2 && parts[1].isNotBlank() -> parts[1].trim()
                parts.isNotEmpty() && parts[0].isNotBlank() -> parts[0].trim()
                else -> ""
            }
            if (word.isBlank()) {
                skipped++
                continue
            }
            val shortcut = parts.getOrNull(0)?.trim().orEmpty()
            val locale = parts.getOrNull(2)?.trim().orEmpty()
            val normalized = ArabicNormalizer.normalizeForSearch(word)
            if (normalized.isBlank()) {
                skipped++
                continue
            }
            entries.add(
                DictionaryEntity(
                    id = "gboard_${UUID.randomUUID().toString().take(12)}",
                    term = word,
                    normalizedTerm = normalized,
                    category = if (shortcut.isNotBlank() && shortcut != word) "typing" else "vocabulary",
                    meaning = if (shortcut.isNotBlank() && shortcut != word) "اختصار لوحة المفاتيح: $shortcut" else "مصطلح مستورد من قاموس Gboard الشخصي",
                    example = if (locale.isNotBlank()) "اللغة/المنطقة: $locale" else "",
                    region = "عام",
                    source = "gboard_tsv",
                    updatedAt = now
                )
            )
        }
        return ImportResult(entries, skipped, "GBOARD_TSV")
    }

    private fun parseCsv(text: String): ImportResult {
        val entries = mutableListOf<DictionaryEntity>()
        var skipped = 0
        val now = System.currentTimeMillis()
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        lines.forEachIndexed { idx, line ->
            val cols = parseCsvLine(line)
            if (idx == 0 && (cols.firstOrNull()?.lowercase() in listOf("term", "word", "الكلمة", "المصطلح"))) {
                return@forEachIndexed
            }
            val term = cols.getOrNull(0)?.trim().orEmpty()
            if (term.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            val category = normalizeCategoryKey(cols.getOrNull(1)?.trim().orEmpty())
            val meaning = cols.getOrNull(2)?.trim().orEmpty()
            val example = cols.getOrNull(3)?.trim().orEmpty()
            val region = cols.getOrNull(4)?.trim().orEmpty().ifBlank { "عام" }
            val normalized = ArabicNormalizer.normalizeForSearch(term)
            if (normalized.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            entries.add(
                DictionaryEntity(
                    id = "csv_${UUID.randomUUID().toString().take(12)}",
                    term = term,
                    normalizedTerm = normalized,
                    category = category,
                    meaning = meaning,
                    example = example,
                    region = region,
                    source = "csv",
                    updatedAt = now
                )
            )
        }
        return ImportResult(entries, skipped, "CSV")
    }

    private fun parseJson(text: String): ImportResult {
        val entries = mutableListOf<DictionaryEntity>()
        var skipped = 0
        val now = System.currentTimeMillis()
        val array = if (text.startsWith("[")) {
            JSONArray(text)
        } else {
            val obj = JSONObject(text)
            obj.optJSONArray("entries") ?: obj.optJSONArray("data") ?: obj.optJSONArray("words") ?: JSONArray()
        }
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val term = (item.optString("term").ifBlank { item.optString("word") }).trim()
            if (term.isBlank()) {
                skipped++
                continue
            }
            val normalized = ArabicNormalizer.normalizeForSearch(term)
            if (normalized.isBlank()) {
                skipped++
                continue
            }
            entries.add(
                DictionaryEntity(
                    id = "json_${UUID.randomUUID().toString().take(12)}",
                    term = term,
                    normalizedTerm = normalized,
                    category = normalizeCategoryKey(item.optString("category")),
                    meaning = item.optString("meaning").trim(),
                    example = item.optString("example").trim(),
                    region = item.optString("region").trim().ifBlank { "عام" },
                    source = "json",
                    updatedAt = now
                )
            )
        }
        return ImportResult(entries, skipped, "JSON")
    }

    private fun parseTxtOrTsv(text: String): ImportResult {
        val entries = mutableListOf<DictionaryEntity>()
        var skipped = 0
        val now = System.currentTimeMillis()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = when {
                line.contains("\t") -> line.split("\t")
                line.contains("|") -> line.split("|")
                else -> listOf(line)
            }
            val term = parts[0].trim()
            val normalized = ArabicNormalizer.normalizeForSearch(term)
            if (normalized.isBlank()) {
                skipped++
                continue
            }
            entries.add(
                DictionaryEntity(
                    id = "txt_${UUID.randomUUID().toString().take(12)}",
                    term = term,
                    normalizedTerm = normalized,
                    category = normalizeCategoryKey(parts.getOrNull(2)?.trim().orEmpty()),
                    meaning = parts.getOrNull(1)?.trim().orEmpty(),
                    example = parts.getOrNull(3)?.trim().orEmpty(),
                    region = parts.getOrNull(4)?.trim().orEmpty().ifBlank { "عام" },
                    source = "txt",
                    updatedAt = now
                )
            )
        }
        return ImportResult(entries, skipped, "TXT")
    }

    fun exportToJson(entries: List<DictionaryEntity>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("term", e.term)
                    put("normalizedTerm", e.normalizedTerm)
                    put("category", e.category)
                    put("meaning", e.meaning)
                    put("example", e.example)
                    put("region", e.region)
                    put("source", e.source)
                }
            )
        }
        return JSONObject().apply {
            put("database", "Egyptian Language Core")
            put("count", entries.size)
            put("entries", arr)
        }.toString(2)
    }

    fun exportToCsv(entries: List<DictionaryEntity>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("term,category,meaning,example,region,source")
        for (e in entries) {
            sb.appendLine(
                listOf(e.term, e.category, e.meaning, e.example, e.region, e.source)
                    .joinToString(",") { escapeCsv(it) }
            )
        }
        return sb.toString()
    }

    fun exportToTxt(entries: List<DictionaryEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("# Egyptian Language Core - AbDo AI Engine")
        for (e in entries) {
            sb.appendLine("${e.term} | ${e.meaning} | ${e.category} | ${e.region}")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return "\"$clean\""
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(c)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    private fun normalizeCategoryKey(raw: String): String {
        val lower = raw.lowercase().trim()
        val valid = DefaultEgyptianSeed.categories.map { it.first }
        return if (lower in valid) lower else "vocabulary"
    }
}
