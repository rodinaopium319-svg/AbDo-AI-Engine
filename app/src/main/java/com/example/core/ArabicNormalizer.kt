package com.example.core

import java.security.MessageDigest

/**
 * Egyptian Arabic normalization & deduplication utility.
 * Handles Alef variations, Ya/Alef Maqsura, Ta Marbuta, Tashkeel diacritics,
 * Arabic punctuation, and common Egyptian colloquial spelling variants.
 */
object ArabicNormalizer {

    private val diacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val multiSpaceRegex = Regex("\\s+")
    private val punctuationRegex = Regex("[،؛؟!.,:;\"'()\\[\\]{}\\-–—]+")

    private val egyptianSpellingMap = mapOf(
        "مافيش" to "مفيش",
        "علشان" to "عشان",
        "إزاي" to "ازاي",
        "ازاى" to "ازاي",
        "كدا" to "كده",
        "دالوقتي" to "دلوقتي",
        "دلوقت" to "دلوقتي",
        "هوا" to "هو",
        "هيا" to "هي",
        "اللى" to "اللي",
        "الى" to "الي",
        "عليا" to "علي",
        "معلش" to "معلش",
        "امبارح" to "امبارح",
        "النهارده" to "النهاردة",
        "بكره" to "بكرة",
        "ليه" to "ليه",
        "ايه" to "ايه",
        "إيه" to "ايه",
        "فين" to "فين",
        "مش" to "مش",
        "عايز" to "عايز",
        "عاوز" to "عايز"
    )

    /**
     * Normalizes Arabic text for search indexing, dictionary lookup, and duplicate hashing.
     */
    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        val noDiacritics = input.replace(diacriticsRegex, "")
        for (ch in noDiacritics) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                '،' -> sb.append(',')
                '؛' -> sb.append(';')
                '؟' -> sb.append('?')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .trim()
            .replace(multiSpaceRegex, " ")
            .lowercase()
    }

    /**
     * Produces a canonical dialect-aware representation used for deduplication hashing
     * so minor spelling differences (e.g. كده vs كدا, عشان vs علشان) are caught as duplicates.
     */
    fun normalizeForDeduplication(line: String): String {
        val base = normalizeForSearch(line)
            .replace(punctuationRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
        if (base.isEmpty()) return ""
        return base.split(" ")
            .joinToString(" ") { token -> egyptianSpellingMap[token] ?: token }
    }

    /**
     * Computes SHA-256 hex digest of the normalized line for compact SQLite hash indexing.
     */
    fun sha256Normalized(line: String): String {
        val canonical = normalizeForDeduplication(line)
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Cleans raw generated line text from numbering bullets or markdown artifacts.
     */
    fun cleanGeneratedLine(raw: String): String {
        return raw.trim()
            .removePrefix("- ")
            .removePrefix("• ")
            .replace(Regex("^\\d+[.)\\-:]\\s+"), "")
            .trim()
    }
}
