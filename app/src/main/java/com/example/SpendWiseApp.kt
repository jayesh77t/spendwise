package com.example

import android.app.Application
import com.example.data.SpendWiseRepository
import com.example.data.local.PreferencesStore
import com.example.data.local.SpendWiseDatabase
import com.example.data.remote.SyncManager
import com.example.voice.OfflineTranslatorManager

class AppContainer(app: Application) {
    val database: SpendWiseDatabase by lazy { SpendWiseDatabase.getInstance(app) }
    val preferences: PreferencesStore by lazy { PreferencesStore(app) }
    val syncManager: SyncManager by lazy { SyncManager(app, database, preferences) }
    val repository: SpendWiseRepository by lazy { SpendWiseRepository(database, preferences, syncManager) }
    val translatorManager: OfflineTranslatorManager by lazy { OfflineTranslatorManager() }
}

class SpendWiseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
