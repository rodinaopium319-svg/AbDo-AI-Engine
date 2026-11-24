package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.core.DefaultEgyptianSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        DictionaryEntity::class,
        WritingStyleEntity::class,
        BulkJobEntity::class,
        GeneratedLineEntity::class,
        LineHashEntity::class,
        GenerationLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AbDoDatabase : RoomDatabase() {
    abstract fun dictionaryDao(): DictionaryDao
    abstract fun writingStyleDao(): WritingStyleDao
    abstract fun bulkJobDao(): BulkJobDao
    abstract fun generatedContentDao(): GeneratedContentDao
    abstract fun generationLogDao(): GenerationLogDao

    companion object {
        @Volatile
        private var INSTANCE: AbDoDatabase? = null

        fun getInstance(context: Context): AbDoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AbDoDatabase::class.java,
                    "abdo_ai_engine.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { db ->
                        INSTANCE = db
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaultsIfEmpty(db)
                        }
                    }
            }
        }

        suspend fun seedDefaultsIfEmpty(db: AbDoDatabase) {
            val existingCount = db.writingStyleDao().countOnce()
            if (existingCount == 0) {
                db.writingStyleDao().upsertAll(DefaultEgyptianSeed.defaultStyles())
            } else {
                val missing = DefaultEgyptianSeed.defaultStyles().filter { style ->
                    db.writingStyleDao().getById(style.id) == null
                }
                if (missing.isNotEmpty()) {
                    db.writingStyleDao().upsertAll(missing)
                }
            }
            if (db.dictionaryDao().countOnce() == 0) {
                db.dictionaryDao().upsertAll(DefaultEgyptianSeed.defaultDictionaryEntries())
            }
        }
    }
}
