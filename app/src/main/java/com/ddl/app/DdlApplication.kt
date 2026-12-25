package com.ddl.app

import android.app.Application
import com.ddl.app.data.DdlRepository
import com.ddl.app.data.db.DdlDatabase
import com.ddl.app.data.prefs.AppPreferences
import com.ddl.app.notification.DailyAiWorker
import com.ddl.app.notification.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DdlApplication : Application() {
    lateinit var database: DdlDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var repository: DdlRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
        database = DdlDatabase.getInstance(this)
        preferences = AppPreferences(this)
        repository = DdlRepository(this, database.ddlDao(), preferences)

        appScope.launch {
            repository.bootstrapIfEmpty()
            val settings = preferences.getSettingsOnce()
            DailyAiWorker.schedule(
                this@DdlApplication,
                settings.dailyAnalysisEnabled,
                settings.dailyAnalysisHour,
                settings.dailyAnalysisMinute
            )
        }
    }
}
