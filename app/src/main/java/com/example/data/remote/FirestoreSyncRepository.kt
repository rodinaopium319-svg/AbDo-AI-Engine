package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private fun safeFirestore(context: Context): FirebaseFirestore? = try {
    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
        FirebaseApp.initializeApp(appCtx)
    }
    if (FirebaseApp.getApps(appCtx).isEmpty()) null
    else FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
} catch (_: Exception) {
    null
}

private fun safeAuth(context: Context): FirebaseAuth? = try {
    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) null else Firebase.auth
} catch (_: Exception) {
    null
}

class FirestoreSyncRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth?
) {
    constructor(context: Context) : this(
        safeFirestore(context),
        safeAuth(context)
    )

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureUserProfile(displayName: String): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val path = "users/$uid"
        return try {
            val docRef = database.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "مستخدم AbDo" }.take(100)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredModel" to "gemini-3.8-flash",
                        "defaultTemperature" to 0.9,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeWritingStyles(userId: String): Flow<List<WritingStyleDoc>> {
        val database = db ?: return flowOf(emptyList())
        if (auth?.currentUser?.uid != userId) return flowOf(emptyList())
        return flow {
            require(userId.isNotBlank())
            val path = "users/$userId/writing_styles"
            emitAll(
                database.collection("users").document(userId).collection("writing_styles")
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            WritingStyleDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (auth?.currentUser?.uid == userId) {
                            handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    suspend fun upsertWritingStyle(styleId: String, doc: WritingStyleDoc): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        var path = "users/unknown/writing_styles/$styleId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(styleId)
            val docRef = database.collection("users").document(uid).collection("writing_styles").document(safeId)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to doc.name.take(100),
                        "description" to doc.description.take(400),
                        "systemInstruction" to doc.systemInstruction.take(4000),
                        "temperature" to doc.temperature.coerceIn(0.0, 2.0),
                        "customStyle" to doc.customStyle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertDictionaryEntry(entryId: String, doc: DictionaryEntryDoc): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        var path = "users/unknown/dictionary_entries/$entryId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(entryId)
            val docRef = database.collection("users").document(uid).collection("dictionary_entries").document(safeId)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "term" to doc.term.take(200),
                        "normalizedTerm" to doc.normalizedTerm.take(200),
                        "category" to doc.category.take(80),
                        "meaning" to doc.meaning.take(500),
                        "example" to doc.example.take(500),
                        "region" to doc.region.take(80),
                        "source" to doc.source.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncGenerationJobCreate(jobId: String, doc: GenerationJobDoc): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        var path = "users/unknown/generation_jobs/$jobId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(jobId)
            val docRef = database.collection("users").document(uid).collection("generation_jobs").document(safeId)
            path = docRef.path
            docRef.set(doc.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncGenerationJobProgress(
        jobId: String,
        generatedLines: Long,
        duplicateSkipped: Long,
        status: String,
        errorMessage: String?
    ): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        var path = "users/unknown/generation_jobs/$jobId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(jobId)
            val docRef = database.collection("users").document(uid).collection("generation_jobs").document(safeId)
            path = docRef.path
            val updateMap = mutableMapOf<String, Any>(
                "generatedLines" to generatedLines.coerceIn(0L, 1_000_000L),
                "duplicateSkipped" to duplicateSkipped.coerceIn(0L, 1_000_000L),
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!errorMessage.isNullOrBlank()) {
                updateMap["errorMessage"] = errorMessage.take(500)
            }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logApiUsage(
        provider: String,
        modelName: String,
        promptTokensEst: Int,
        outputTokensEst: Int,
        linesGenerated: Int,
        succeeded: Boolean,
        latencyMs: Long
    ): Result<Unit> {
        val database = db ?: return Result.success(Unit)
        var path = "users/unknown/usage_logs"
        return try {
            val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
            val docRef = database.collection("users").document(uid).collection("usage_logs").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "provider" to provider.take(80),
                    "modelName" to modelName.take(120),
                    "promptTokensEst" to promptTokensEst.coerceAtLeast(0),
                    "outputTokensEst" to outputTokensEst.coerceAtLeast(0),
                    "linesGenerated" to linesGenerated.coerceAtLeast(0),
                    "succeeded" to succeeded,
                    "latencyMs" to latencyMs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun sanitizeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "doc_item" }
    }
}
