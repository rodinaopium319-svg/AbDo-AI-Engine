package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM language_dictionary ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DictionaryEntity>>

    @Query("SELECT COUNT(*) FROM language_dictionary")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM language_dictionary ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomContextEntries(limit: Int = 18): List<DictionaryEntity>

    @Query(
        "SELECT * FROM language_dictionary " +
            "WHERE (:category = 'ALL' OR category = :category) " +
            "AND (:query = '' OR normalizedTerm LIKE '%' || :query || '%' OR term LIKE '%' || :query || '%' OR meaning LIKE '%' || :query || '%') " +
            "ORDER BY updatedAt DESC LIMIT 500"
    )
    fun searchEntries(category: String, query: String): Flow<List<DictionaryEntity>>

    @Query("SELECT * FROM language_dictionary ORDER BY category, term")
    suspend fun getAllForExport(): List<DictionaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DictionaryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DictionaryEntity)

    @Query("DELETE FROM language_dictionary WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM language_dictionary")
    suspend fun countOnce(): Int
}

@Dao
interface WritingStyleDao {
    @Query("SELECT * FROM writing_styles ORDER BY isCustom ASC, updatedAt DESC")
    fun observeAll(): Flow<List<WritingStyleEntity>>

    @Query("SELECT * FROM writing_styles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WritingStyleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(styles: List<WritingStyleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(style: WritingStyleEntity)

    @Query("DELETE FROM writing_styles WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomById(id: String)

    @Query("SELECT COUNT(*) FROM writing_styles")
    suspend fun countOnce(): Int
}

@Dao
interface BulkJobDao {
    @Query("SELECT * FROM generation_jobs ORDER BY createdAt DESC")
    fun observeAllJobs(): Flow<List<BulkJobEntity>>

    @Query("SELECT * FROM generation_jobs WHERE id = :jobId LIMIT 1")
    suspend fun getJob(jobId: String): BulkJobEntity?

    @Query("SELECT * FROM generation_jobs WHERE status = 'RUNNING'")
    suspend fun getRunningJobs(): List<BulkJobEntity>

    @Query("SELECT COALESCE(SUM(generatedLines), 0) FROM generation_jobs")
    fun observeTotalGeneratedLines(): Flow<Long>

    @Query("SELECT COUNT(*) FROM generation_jobs WHERE status IN ('RUNNING', 'QUEUED', 'PAUSED')")
    fun observeActiveJobCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM generation_jobs WHERE status = 'COMPLETED'")
    fun observeCompletedJobCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileCount), 0) FROM generation_jobs WHERE status = 'COMPLETED'")
    fun observeCompletedFilesCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: BulkJobEntity)

    @Query(
        "UPDATE generation_jobs SET generatedLines = :generatedLines, duplicateSkipped = :duplicateSkipped, " +
            "status = :status, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :jobId"
    )
    suspend fun updateProgress(
        jobId: String,
        generatedLines: Int,
        duplicateSkipped: Int,
        status: String,
        errorMessage: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE generation_jobs SET status = :status, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :jobId")
    suspend fun updateStatus(
        jobId: String,
        status: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM generation_jobs WHERE id = :jobId")
    suspend fun deleteJob(jobId: String)
}

@Dao
interface GeneratedContentDao {
    @Query("SELECT * FROM generated_content WHERE jobId = :jobId ORDER BY lineIndex DESC LIMIT 60")
    fun observeRecentLinesForJob(jobId: String): Flow<List<GeneratedLineEntity>>

    @Query("SELECT COUNT(*) FROM generated_content WHERE jobId = :jobId")
    suspend fun countLinesForJob(jobId: String): Int

    @Query("SELECT COUNT(*) FROM line_hashes WHERE jobId = :jobId AND hash = :hash")
    suspend fun hashExists(jobId: String, hash: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHashes(hashes: List<LineHashEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLines(lines: List<GeneratedLineEntity>)

    @Transaction
    suspend fun insertUniqueBatch(
        jobId: String,
        candidates: List<GeneratedLineEntity>
    ): Pair<Int, Int> {
        val uniqueLines = mutableListOf<GeneratedLineEntity>()
        val newHashes = mutableListOf<LineHashEntity>()
        var skipped = 0
        val seenInBatch = HashSet<String>(candidates.size)

        for (candidate in candidates) {
            if (!seenInBatch.add(candidate.lineHash)) {
                skipped++
                continue
            }
            if (hashExists(jobId, candidate.lineHash) > 0) {
                skipped++
                continue
            }
            uniqueLines.add(candidate)
            newHashes.add(LineHashEntity(jobId = jobId, hash = candidate.lineHash))
        }
        if (newHashes.isNotEmpty()) {
            insertHashes(newHashes)
            insertLines(uniqueLines)
        }
        return uniqueLines.size to skipped
    }

    @Query("SELECT * FROM generated_content WHERE jobId = :jobId AND fileIndex = :fileIndex ORDER BY lineIndex ASC LIMIT :limit OFFSET :offset")
    suspend fun getChunkForFile(jobId: String, fileIndex: Int, limit: Int, offset: Int): List<GeneratedLineEntity>

    @Query("DELETE FROM generated_content WHERE jobId = :jobId")
    suspend fun deleteLinesForJob(jobId: String)

    @Query("DELETE FROM line_hashes WHERE jobId = :jobId")
    suspend fun deleteHashesForJob(jobId: String)
}

@Dao
interface GenerationLogDao {
    @Query("SELECT * FROM generation_logs ORDER BY createdAt DESC LIMIT 120")
    fun observeRecentLogs(): Flow<List<GenerationLogEntity>>

    @Query("SELECT COUNT(*) FROM generation_logs WHERE level = 'INFO' AND source IN ('STUDIO', 'BULK', 'TELEGRAM')")
    fun observeApiCallCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(tokensEst), 0) FROM generation_logs")
    fun observeTotalTokensEst(): Flow<Long>

    @Insert
    suspend fun insert(log: GenerationLogEntity)

    @Query("DELETE FROM generation_logs")
    suspend fun clearAll()
}
