package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredModel: String = "gemini-3.8-flash",
    val defaultTemperature: Double = 0.9,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WritingStyleDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val systemInstruction: String = "",
    val temperature: Double = 0.9,
    val customStyle: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.take(100),
        "description" to description.take(400),
        "systemInstruction" to systemInstruction.take(4000),
        "temperature" to temperature.coerceIn(0.0, 2.0),
        "customStyle" to customStyle,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class DictionaryEntryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val term: String = "",
    val normalizedTerm: String = "",
    val category: String = "vocabulary",
    val meaning: String = "",
    val example: String = "",
    val region: String = "عام",
    val source: String = "manual",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "term" to term.take(200),
        "normalizedTerm" to normalizedTerm.take(200),
        "category" to category.take(80),
        "meaning" to meaning.take(500),
        "example" to example.take(500),
        "region" to region.take(80),
        "source" to source.take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class GenerationJobDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val modeId: String = "casual",
    val modeName: String = "كتابة مصرية عامية",
    val targetLines: Long = 100L,
    val generatedLines: Long = 0L,
    val duplicateSkipped: Long = 0L,
    val fileCount: Long = 1L,
    val outputFormat: String = "TXT",
    val status: String = "QUEUED",
    val modelName: String = "gemini-3.8-flash",
    val temperature: Double = 0.9,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "title" to title.take(150),
            "prompt" to prompt.take(4000),
            "modeId" to modeId.take(80),
            "modeName" to modeName.take(100),
            "targetLines" to targetLines.coerceIn(1L, 1_000_000L),
            "generatedLines" to generatedLines.coerceIn(0L, 1_000_000L),
            "duplicateSkipped" to duplicateSkipped.coerceIn(0L, 1_000_000L),
            "fileCount" to fileCount.coerceIn(1L, 200L),
            "outputFormat" to (if (outputFormat in listOf("TXT", "JSON", "CSV")) outputFormat else "TXT"),
            "status" to (if (status in listOf("QUEUED", "RUNNING", "PAUSED", "COMPLETED", "CANCELLED", "FAILED")) status else "QUEUED"),
            "modelName" to modelName.take(120),
            "temperature" to temperature.coerceIn(0.0, 2.0),
            "errorMessage" to errorMessage?.take(500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}
