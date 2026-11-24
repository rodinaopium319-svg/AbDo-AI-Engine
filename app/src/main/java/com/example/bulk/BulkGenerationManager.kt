package com.example.bulk

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.ai.AiEngineService
import com.example.core.ArabicNormalizer
import com.example.data.local.AbDoDatabase
import com.example.data.local.BulkJobEntity
import com.example.data.local.GeneratedLineEntity
import com.example.data.local.GenerationLogEntity
import com.example.data.local.WritingStyleEntity
import com.example.data.prefs.EngineSettings
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.GenerationJobDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "BulkGenManager"

class BulkGenerationManager(
    private val context: Context,
    private val database: AbDoDatabase,
    private val aiEngine: AiEngineService,
    private val firestoreSync: FirestoreSyncRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeTasks = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()

    fun exportsRootDir(): File {
        val dir = File(context.filesDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getJobOutputFiles(jobId: String): List<File> {
        val dir = File(exportsRootDir(), jobId)
        if (!dir.exists()) return emptyList()
        return dir.listFiles()?.sortedBy { it.name } ?: emptyList()
    }

    suspend fun startNewJob(
        title: String,
        prompt: String,
        style: WritingStyleEntity,
        targetLines: Int,
        fileCount: Int,
        outputFormat: String,
        settings: EngineSettings
    ): String {
        val jobId = "job_${UUID.randomUUID().toString().take(10)}"
        val safeTarget = targetLines.coerceIn(10, 500_000)
        val safeFiles = fileCount.coerceIn(1, 50)
        val safeFormat = if (outputFormat in listOf("TXT", "JSON", "CSV")) outputFormat else "TXT"
        val jobDir = File(exportsRootDir(), jobId).apply { mkdirs() }

        val jobEntity = BulkJobEntity(
            id = jobId,
            title = title.trim().ifBlank { "مهمة توليد $safeTarget سطر" }.take(140),
            prompt = prompt.trim(),
            modeId = style.id,
            modeName = style.name,
            targetLines = safeTarget,
            generatedLines = 0,
            duplicateSkipped = 0,
            fileCount = safeFiles,
            outputFormat = safeFormat,
            status = "RUNNING",
            modelName = settings.modelName,
            temperature = settings.temperature,
            outputDir = jobDir.absolutePath
        )

        database.bulkJobDao().upsertJob(jobEntity)
        firestoreSync.syncGenerationJobCreate(
            jobId,
            GenerationJobDoc(
                title = jobEntity.title,
                prompt = jobEntity.prompt,
                modeId = jobEntity.modeId,
                modeName = jobEntity.modeName,
                targetLines = jobEntity.targetLines.toLong(),
                generatedLines = 0L,
                duplicateSkipped = 0L,
                fileCount = jobEntity.fileCount.toLong(),
                outputFormat = jobEntity.outputFormat,
                status = "RUNNING",
                modelName = jobEntity.modelName,
                temperature = jobEntity.temperature
            )
        )

        launchWorker(jobId, style, settings)
        return jobId
    }

    fun pauseJob(jobId: String) {
        pauseFlags[jobId] = true
    }

    fun cancelJob(jobId: String) {
        cancelFlags[jobId] = true
        scope.launch {
            database.bulkJobDao().updateStatus(jobId, "CANCELLED")
            val job = database.bulkJobDao().getJob(jobId)
            if (job != null) {
                firestoreSync.syncGenerationJobProgress(
                    jobId = jobId,
                    generatedLines = job.generatedLines.toLong(),
                    duplicateSkipped = job.duplicateSkipped.toLong(),
                    status = "CANCELLED",
                    errorMessage = null
                )
            }
        }
    }

    fun resumeJob(jobId: String, settings: EngineSettings) {
        if (activeTasks[jobId]?.isActive == true) return
        scope.launch {
            val job = database.bulkJobDao().getJob(jobId) ?: return@launch
            if (job.status == "COMPLETED" || job.status == "CANCELLED") return@launch
            val style = database.writingStyleDao().getById(job.modeId)
                ?: database.writingStyleDao().observeAll().let {
                    com.example.core.DefaultEgyptianSeed.defaultStyles().first()
                }
            pauseFlags[jobId] = false
            cancelFlags[jobId] = false
            database.bulkJobDao().updateStatus(jobId, "RUNNING", null)
            launchWorker(jobId, style, settings)
        }
    }

    suspend fun recoverInterruptedJobs(settings: EngineSettings) {
        val interrupted = database.bulkJobDao().getRunningJobs()
        for (job in interrupted) {
            // Mark as PAUSED on cold start so user sees accurate state and can resume cleanly,
            // or auto-resume safely from confirmed SQLite count.
            val confirmedCount = database.generatedContentDao().countLinesForJob(job.id)
            val newStatus = if (confirmedCount >= job.targetLines) "COMPLETED" else "PAUSED"
            database.bulkJobDao().updateProgress(
                jobId = job.id,
                generatedLines = confirmedCount,
                duplicateSkipped = job.duplicateSkipped,
                status = newStatus,
                errorMessage = if (newStatus == "PAUSED") "توقف مؤقت للاسترداد بعد إعادة تشغيل التطبيق" else null
            )
        }
    }

    suspend fun deleteJob(jobId: String) = withContext(Dispatchers.IO) {
        cancelFlags[jobId] = true
        activeTasks[jobId]?.cancel()
        database.generatedContentDao().deleteLinesForJob(jobId)
        database.generatedContentDao().deleteHashesForJob(jobId)
        database.bulkJobDao().deleteJob(jobId)
        File(exportsRootDir(), jobId).deleteRecursively()
    }

    suspend fun writeSingleMergedFileToUri(jobId: String, file: File, targetUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { outStream ->
                    BufferedOutputStream(outStream).use { bos ->
                        BufferedInputStream(FileInputStream(file)).use { bis ->
                            bis.copyTo(bos, bufferSize = 32 * 1024)
                        }
                        bos.flush()
                    }
                } ?: return@withContext Result.failure(IllegalStateException("تعذر فتح مسار الحفظ."))
                Result.success(file.length())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun launchWorker(
        jobId: String,
        style: WritingStyleEntity,
        settings: EngineSettings
    ) {
        pauseFlags[jobId] = false
        cancelFlags[jobId] = false

        val workerJob = scope.launch {
            var batchNum = 0
            val recentHints = ArrayDeque<String>(12)

            try {
                while (true) {
                    if (cancelFlags[jobId] == true) {
                        database.bulkJobDao().updateStatus(jobId, "CANCELLED")
                        break
                    }
                    if (pauseFlags[jobId] == true) {
                        val current = database.bulkJobDao().getJob(jobId)
                        database.bulkJobDao().updateStatus(jobId, "PAUSED")
                        if (current != null) {
                            firestoreSync.syncGenerationJobProgress(
                                jobId = jobId,
                                generatedLines = current.generatedLines.toLong(),
                                duplicateSkipped = current.duplicateSkipped.toLong(),
                                status = "PAUSED",
                                errorMessage = null
                            )
                        }
                        break
                    }

                    val job = database.bulkJobDao().getJob(jobId) ?: break
                    val confirmedTotal = database.generatedContentDao().countLinesForJob(jobId)
                    if (confirmedTotal >= job.targetLines) {
                        database.bulkJobDao().updateProgress(
                            jobId = jobId,
                            generatedLines = confirmedTotal,
                            duplicateSkipped = job.duplicateSkipped,
                            status = "COMPLETED",
                            errorMessage = null
                        )
                        firestoreSync.syncGenerationJobProgress(
                            jobId = jobId,
                            generatedLines = confirmedTotal.toLong(),
                            duplicateSkipped = job.duplicateSkipped.toLong(),
                            status = "COMPLETED",
                            errorMessage = null
                        )
                        database.generationLogDao().insert(
                            GenerationLogEntity(
                                jobId = jobId,
                                source = "BULK",
                                level = "INFO",
                                message = "اكتملت المهمة ${job.title}: $confirmedTotal سطر مؤكد في قاعدة البيانات."
                            )
                        )
                        break
                    }

                    batchNum++
                    val remaining = job.targetLines - confirmedTotal
                    val batchTarget = remaining.coerceAtMost(45)

                    val generatedBatch = aiEngine.generateBulkBatchWithRetry(
                        jobId = jobId,
                        topicPrompt = job.prompt,
                        style = style,
                        settings = settings,
                        batchSize = batchTarget,
                        batchNumber = batchNum,
                        recentSampleHints = recentHints.toList()
                    )

                    if (generatedBatch.isEmpty()) {
                        delay(1000L)
                        continue
                    }

                    val linesPerFile = (job.targetLines + job.fileCount - 1) / job.fileCount
                    val candidates = mutableListOf<GeneratedLineEntity>()
                    var runningIndex = confirmedTotal
                    for (text in generatedBatch) {
                        if (candidates.size >= remaining) break
                        val hash = ArabicNormalizer.sha256Normalized(text)
                        val fIndex = (runningIndex / linesPerFile).coerceIn(0, job.fileCount - 1)
                        candidates.add(
                            GeneratedLineEntity(
                                jobId = jobId,
                                fileIndex = fIndex,
                                lineIndex = runningIndex,
                                text = text,
                                lineHash = hash
                            )
                        )
                        runningIndex++
                    }

                    val (insertedCount, skippedCount) = database.generatedContentDao()
                        .insertUniqueBatch(jobId, candidates)

                    // Stream newly inserted unique lines directly to their respective disk files without holding in RAM
                    if (insertedCount > 0) {
                        val writtenSlice = candidates.take(insertedCount)
                        streamAppendToSplitFiles(job, writtenSlice)
                        writtenSlice.takeLast(4).forEach {
                            if (recentHints.size >= 10) recentHints.removeFirst()
                            recentHints.addLast(it.text)
                        }
                    }

                    val newConfirmedTotal = database.generatedContentDao().countLinesForJob(jobId)
                    val newSkippedTotal = job.duplicateSkipped + skippedCount
                    val nextStatus = when {
                        cancelFlags[jobId] == true -> "CANCELLED"
                        pauseFlags[jobId] == true -> "PAUSED"
                        newConfirmedTotal >= job.targetLines -> "COMPLETED"
                        else -> "RUNNING"
                    }

                    database.bulkJobDao().updateProgress(
                        jobId = jobId,
                        generatedLines = newConfirmedTotal,
                        duplicateSkipped = newSkippedTotal,
                        status = nextStatus,
                        errorMessage = null
                    )

                    if (batchNum % 5 == 0 || nextStatus != "RUNNING") {
                        firestoreSync.syncGenerationJobProgress(
                            jobId = jobId,
                            generatedLines = newConfirmedTotal.toLong(),
                            duplicateSkipped = newSkippedTotal.toLong(),
                            status = nextStatus,
                            errorMessage = null
                        )
                    }

                    if (nextStatus != "RUNNING") break
                    // Polite rate-limiting gap between API calls
                    delay(450L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Bulk job $jobId failed", e)
                val confirmedTotal = database.generatedContentDao().countLinesForJob(jobId)
                val job = database.bulkJobDao().getJob(jobId)
                database.bulkJobDao().updateProgress(
                    jobId = jobId,
                    generatedLines = confirmedTotal,
                    duplicateSkipped = job?.duplicateSkipped ?: 0,
                    status = "FAILED",
                    errorMessage = e.localizedMessage ?: "خطأ غير متوقع أثناء التوليد"
                )
                firestoreSync.syncGenerationJobProgress(
                    jobId = jobId,
                    generatedLines = confirmedTotal.toLong(),
                    duplicateSkipped = (job?.duplicateSkipped ?: 0).toLong(),
                    status = "FAILED",
                    errorMessage = e.localizedMessage
                )
                database.generationLogDao().insert(
                    GenerationLogEntity(
                        jobId = jobId,
                        source = "BULK",
                        level = "ERROR",
                        message = "فشل المهمة $jobId: ${e.localizedMessage}"
                    )
                )
            } finally {
                activeTasks.remove(jobId)
            }
        }
        activeTasks[jobId] = workerJob
    }

    private fun streamAppendToSplitFiles(job: BulkJobEntity, lines: List<GeneratedLineEntity>) {
        val dir = File(job.outputDir).apply { if (!exists()) mkdirs() }
        val grouped = lines.groupBy { it.fileIndex }
        val ext = job.outputFormat.lowercase()

        for ((fileIdx, fileLines) in grouped) {
            val fileNumber = (fileIdx + 1).toString().padStart(2, '0')
            val file = File(dir, "abdo_${job.id}_part_$fileNumber.$ext")
            val isNewFile = !file.exists() || file.length() == 0L

            BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8), 16 * 1024).use { writer ->
                when (job.outputFormat) {
                    "CSV" -> {
                        if (isNewFile) {
                            writer.write("\uFEFF") // UTF-8 BOM for Excel Arabic support
                            writer.write("line_index,mode,text\n")
                        }
                        for (line in fileLines) {
                            val escaped = line.text.replace("\"", "\"\"")
                            writer.write("${line.lineIndex + 1},\"${job.modeName}\",\"$escaped\"\n")
                        }
                    }
                    "JSON" -> {
                        // Stream NDJSON (newline-delimited JSON objects) for O(1) memory & append safety
                        for (line in fileLines) {
                            val obj = JSONObject()
                                .put("index", line.lineIndex + 1)
                                .put("mode", job.modeName)
                                .put("text", line.text)
                                .toString()
                            writer.write(obj)
                            writer.write("\n")
                        }
                    }
                    else -> { // TXT
                        for (line in fileLines) {
                            writer.write(line.text)
                            writer.write("\n")
                        }
                    }
                }
                writer.flush()
            }
        }
    }
}
