package com.example

import android.content.Context
import com.example.data.AppDatabase
import com.example.data.PreferencesRepository
import com.example.engine.CloudHostPinger
import com.example.engine.ContainerIsolationManager
import com.example.engine.DeviceMetricsProvider
import com.example.engine.WatchdogEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferencesRepository = PreferencesRepository(appContext)
    val deviceMetricsProvider = DeviceMetricsProvider(appContext)
    val isolationManager = ContainerIsolationManager(appContext)
    val cloudHostPinger = CloudHostPinger()
    val geminiOpsAssistant = com.example.engine.GeminiOpsAssistant()
    val watchdogEngine = WatchdogEngine(
        cloneDao = database.cloneDao(),
        recoveryEventDao = database.recoveryEventDao(),
        preferencesRepository = preferencesRepository,
        scope = appScope
    )

    init {
        appScope.launch {
            AppDatabase.seedIfNeeded(database)
            watchdogEngine.start()
        }
    }
}
