package com.ddl.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ddl.app.DdlApplication
import com.ddl.app.data.model.AlertStatus
import com.ddl.app.data.model.AlertTier
import com.ddl.app.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alertId = intent.getStringExtra(SmartNotificationScheduler.EXTRA_ALERT_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                val dao = app.database.ddlDao()
                val alert = dao.getAlertById(alertId) ?: return@launch
                if (alert.statusEnum != AlertStatus.SCHEDULED) return@launch

                // If linked DDL is already completed or deleted, skip silently
                val linkedItem = alert.ddlId?.let { dao.getItemById(it) }
                if (linkedItem != null && (linkedItem.isCompleted || linkedItem.isDeleted || linkedItem.isArchived)) {
                    dao.updateAlertStatus(alert.id, AlertStatus.CANCELLED.name)
                    return@launch
                }

                if (alert.tierEnum == AlertTier.PINNED_ONGOING && linkedItem != null) {
                    NotificationChannels.updatePinnedOngoingCountdown(context, linkedItem, true)
                } else {
                    NotificationChannels.postAlert(context, alert)
                }
                dao.updateAlertStatus(alert.id, AlertStatus.FIRED.name)
                WidgetRefresher.refreshAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                app.repository.rescheduleAllPendingAlerts()
                app.repository.refreshPinnedOngoingNotification()
                val settings = app.preferences.getSettingsOnce()
                DailyAiWorker.schedule(context, settings.dailyAnalysisEnabled, settings.dailyAnalysisHour, settings.dailyAnalysisMinute)
                WidgetRefresher.refreshAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class DailyAiWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val app = applicationContext as DdlApplication
            app.repository.runAiAnalysis(triggerReason = "每日定时 AI 态势巡检")
            app.repository.refreshPinnedOngoingNotification()
            WidgetRefresher.refreshAll(applicationContext)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "ddl_daily_ai_briefing"

        fun schedule(context: Context, enabled: Boolean, hour: Int, minute: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val now = LocalDateTime.now()
            var target = now.with(LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
            if (!target.isAfter(now)) {
                target = target.plusDays(1)
            }
            val initialDelayMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(1L)
            val request = PeriodicWorkRequestBuilder<DailyAiWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
