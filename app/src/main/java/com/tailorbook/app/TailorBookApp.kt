package com.tailorbook.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.work.Notifications
import com.tailorbook.app.work.WorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class TailorBookApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settings: SettingsRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Keep startup light: everything else happens off the main thread.
        appScope.launch {
            Notifications.createChannels(this@TailorBookApp)
            val s = settings.current()
            WorkScheduler.scheduleReminders(this@TailorBookApp, s.reminderHour)
            WorkScheduler.scheduleAutoBackup(this@TailorBookApp, s.autoBackupEnabled)
        }
    }
}
