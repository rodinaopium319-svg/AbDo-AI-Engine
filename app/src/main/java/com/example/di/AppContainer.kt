package com.example.di

import android.content.Context
import com.example.ai.AiEngineService
import com.example.bulk.BulkGenerationManager
import com.example.data.local.AbDoDatabase
import com.example.data.prefs.SettingsDataStore
import com.example.data.remote.FirestoreSyncRepository
import com.example.telegram.TelegramBotClient
import com.example.telegram.TelegramBotService

class AppContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: AbDoDatabase = AbDoDatabase.getInstance(appContext)
    val settingsStore: SettingsDataStore = SettingsDataStore(appContext)
    val firestoreSync: FirestoreSyncRepository = FirestoreSyncRepository(appContext)
    val aiEngine: AiEngineService = AiEngineService(database, firestoreSync)
    val bulkManager: BulkGenerationManager = BulkGenerationManager(appContext, database, aiEngine, firestoreSync)
    val telegramClient: TelegramBotClient = TelegramBotClient()
    val telegramService: TelegramBotService = TelegramBotService(
        client = telegramClient,
        database = database,
        aiEngine = aiEngine,
        bulkManager = bulkManager,
        settingsStore = settingsStore
    )

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context).also { INSTANCE = it }
            }
        }
    }
}
