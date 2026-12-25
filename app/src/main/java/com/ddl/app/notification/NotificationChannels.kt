package com.ddl.app.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ddl.app.MainActivity
import com.ddl.app.R
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.ScheduledAlert

object NotificationChannels {
    const val CHANNEL_SILENT = "ddl_silent_nudge"
    const val CHANNEL_STANDARD = "ddl_standard"
    const val CHANNEL_URGENT = "ddl_urgent_alarm"
    const val CHANNEL_PINNED = "ddl_pinned_ongoing"

    const val PINNED_NOTIFICATION_ID = 88001

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val silent = NotificationChannel(
            CHANNEL_SILENT,
            "AI 静默轻提示",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "温和不打扰的进度提醒与每日概览"
            setSound(null, null)
            enableVibration(false)
        }

        val standard = NotificationChannel(
            CHANNEL_STANDARD,
            "AI 常规提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "常规 DDL 截止提醒与智能排期推送"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
        }

        val urgent = NotificationChannel(
            CHANNEL_URGENT,
            "AI 高危紧急告警",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "临近死线或严重滞后的强提醒告警"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 320, 160, 320, 160, 480)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val pinned = NotificationChannel(
            CHANNEL_PINNED,
            "状态栏常驻秒级倒计时",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "在通知栏常驻展示最紧迫 DDL 的实时倒计时"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        manager.createNotificationChannels(listOf(silent, standard, urgent, pinned))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postAlert(context: Context, alert: ScheduledAlert) {
        if (!hasNotificationPermission(context)) return
        ensureCreated(context)

        val channelId = when (alert.tierEnum) {
            AlertTier.SILENT_NUDGE -> CHANNEL_SILENT
            AlertTier.STANDARD -> CHANNEL_STANDARD
            AlertTier.URGENT_ALARM -> CHANNEL_URGENT
            AlertTier.PINNED_ONGOING -> CHANNEL_PINNED
        }
        val priority = when (alert.tierEnum) {
            AlertTier.SILENT_NUDGE -> NotificationCompat.PRIORITY_LOW
            AlertTier.STANDARD -> NotificationCompat.PRIORITY_DEFAULT
            AlertTier.URGENT_ALARM -> NotificationCompat.PRIORITY_HIGH
            AlertTier.PINNED_ONGOING -> NotificationCompat.PRIORITY_LOW
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            alert.ddlId?.let { putExtra(MainActivity.EXTRA_DDL_ID, it) }
        }
        val pi = PendingIntent.getActivity(
            context,
            alert.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_tile_ddl)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (alert.reason.isNotBlank()) "${alert.body}\n\nAI 调度依据：${alert.reason}" else alert.body
            ))
            .setPriority(priority)
            .setContentIntent(pi)
            .setAutoCancel(alert.tierEnum != AlertTier.PINNED_ONGOING)
            .setCategory(
                if (alert.tierEnum == AlertTier.URGENT_ALARM) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER
            )

        runCatching {
            NotificationManagerCompat.from(context).notify(alert.id.hashCode(), builder.build())
        }
    }

    /**
     * Posts or updates a live, zero-battery second-accurate chronometer notification in status bar.
     */
    fun updatePinnedOngoingCountdown(context: Context, item: DdlItem?, enabled: Boolean) {
        val nm = NotificationManagerCompat.from(context)
        if (!enabled || item == null || item.isCompleted || !hasNotificationPermission(context)) {
            nm.cancel(PINNED_NOTIFICATION_ID)
            return
        }
        ensureCreated(context)

        val now = System.currentTimeMillis()
        val remaining = item.dueAtMillis - now
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_DDL_ID, item.id)
        }
        val pi = PendingIntent.getActivity(
            context,
            PINNED_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_PINNED)
            .setSmallIcon(R.drawable.ic_tile_ddl)
            .setContentTitle("DDL · ${item.title}")
            .setContentText(
                if (remaining > 0L) "当前进度 ${item.progress}% · 点击更新进度或查看详情"
                else "已逾期 · 当前进度 ${item.progress}% · 请尽快处理"
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(pi)
            .setProgress(100, item.progress.coerceIn(0, 100), false)

        if (remaining in 1L..(7L * 86_400_000L)) {
            // Native Chronometer countdown ticks every second right inside Android status bar & shade!
            builder
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(item.dueAtMillis)
        } else {
            builder.setWhen(now)
        }

        runCatching {
            nm.notify(PINNED_NOTIFICATION_ID, builder.build())
        }
    }
}
