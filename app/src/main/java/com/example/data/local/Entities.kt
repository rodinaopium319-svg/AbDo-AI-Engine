package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "language_dictionary",
    indices = [
        Index(value = ["normalizedTerm"]),
        Index(value = ["category"]),
        Index(value = ["region"])
    ]
)
data class DictionaryEntity(
    @PrimaryKey val id: String,
    val term: String,
    val normalizedTerm: String,
    val category: String,
    val meaning: String,
    val example: String,
    val region: String,
    val source: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "writing_styles")
data class WritingStyleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val systemInstruction: String,
    val temperature: Double,
    val isCustom: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "generation_jobs")
data class BulkJobEntity(
    @PrimaryKey val id: String,
    val title: String,
    val prompt: String,
    val modeId: String,
    val modeName: String,
    val targetLines: Int,
    val generatedLines: Int,
    val duplicateSkipped: Int,
    val fileCount: Int,
    val outputFormat: String, // TXT, JSON, CSV
    val status: String, // QUEUED, RUNNING, PAUSED, COMPLETED, CANCELLED, FAILED
    val modelName: String,
    val temperature: Double,
    val outputDir: String,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "generated_content",
    indices = [
        Index(value = ["jobId", "lineIndex"])
    ]
)
data class GeneratedLineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: String,
    val fileIndex: Int,
    val lineIndex: Int,
    val text: String,
    val lineHash: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "line_hashes",
    primaryKeys = ["jobId", "hash"]
)
data class LineHashEntity(
    val jobId: String,
    val hash: String
)

@Entity(tableName = "generation_logs")
data class GenerationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: String?,
    val source: String, // STUDIO, BULK, TELEGRAM, SYSTEM
    val level: String, // INFO, WARN, ERROR
    val message: String,
    val tokensEst: Int = 0,
    val latencyMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)
