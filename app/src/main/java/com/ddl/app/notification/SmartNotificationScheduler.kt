package com.ddl.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ddl.app.data.model.AiNotificationDirective
import com.ddl.app.data.model.AlertSource
import com.ddl.app.data.model.AlertStatus
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.QuietHoursConfig
import com.ddl.app.data.model.ScheduledAlert
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

data class GuardrailResolution(
    val effectiveTriggerMillis: Long,
    val wasDeferredByQuietHours: Boolean,
    val note: String
)

object QuietHoursGuardrail {

    fun isInsideQuietHours(time: LocalTime, config: QuietHoursConfig): Boolean {
        if (!config.enabled) return false
        val start = LocalTime.of(config.startHour.coerceIn(0, 23), config.startMinute.coerceIn(0, 59))
        val end = LocalTime.of(config.endHour.coerceIn(0, 23), config.endMinute.coerceIn(0, 59))
        if (start == end) return false
        return if (start.isBefore(end)) {
            !time.isBefore(start) && time.isBefore(end)
        } else {
            // Spans midnight (e.g. 23:00 -> 07:30)
            !time.isBefore(start) || time.isBefore(end)
        }
    }

    fun resolve(
        requestedMillis: Long,
        tier: AlertTier,
        config: QuietHoursConfig,
        zone: ZoneId = ZoneId.systemDefault()
    ): GuardrailResolution {
        if (!config.enabled) {
            return GuardrailResolution(requestedMillis, false, "")
        }
        val zdt = Instant.ofEpochMilli(requestedMillis).atZone(zone)
        if (!isInsideQuietHours(zdt.toLocalTime(), config)) {
            return GuardrailResolution(requestedMillis, false, "")
        }
        if (tier == AlertTier.URGENT_ALARM && config.allowCriticalBreakthrough) {
            return GuardrailResolution(requestedMillis, false, "高危死线已获准突破夜间免打扰")
        }

        // Shift forward to next quiet-hours end time
        val endTime = LocalTime.of(config.endHour.coerceIn(0, 23), config.endMinute.coerceIn(0, 59))
        var nextWake: ZonedDateTime = zdt.with(endTime)
        if (!nextWake.isAfter(zdt)) {
            nextWake = nextWake.plusDays(1)
        }
        return GuardrailResolution(
            effectiveTriggerMillis = nextWake.toInstant().toEpochMilli(),
            wasDeferredByQuietHours = true,
            note = "原定夜间免打扰时段，已自动顺延至次日 %02d:%02d".format(config.endHour, config.endMinute)
        )
    }
}

object SmartNotificationScheduler {

    const val EXTRA_ALERT_ID = "extra_alert_id"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun convertDirectivesToAlerts(
        directives: List<AiNotificationDirective>,
        source: AlertSource,
        quietHours: QuietHoursConfig,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledAlert> {
        return directives.mapNotNull { d ->
            val rawTrigger = parseTriggerMillis(d, nowMillis) ?: return@mapNotNull null
            val minFuture = nowMillis + 60_000L
            val clampedRaw = rawTrigger.coerceAtLeast(minFuture)
            val tier = runCatching { AlertTier.valueOf(d.urgencyTier.uppercase()) }
                .getOrDefault(AlertTier.STANDARD)
            val resolved = QuietHoursGuardrail.resolve(clampedRaw, tier, quietHours, zone)
            val fullReason = listOf(d.reason, resolved.note).filter { it.isNotBlank() }.joinToString(" · ")
            ScheduledAlert(
                id = UUID.randomUUID().toString(),
                ddlId = d.ddlId?.takeIf { it.isNotBlank() && it != "null" },
                triggerAtMillis = resolved.effectiveTriggerMillis,
                urgencyTier = tier.name,
                title = d.title.ifBlank { "DDL 智能提醒" },
                body = d.body.ifBlank { "请注意查收即将到期的死线任务" },
                reason = fullReason,
                source = source.name,
                status = AlertStatus.SCHEDULED.name,
                createdAtMillis = nowMillis
            )
        }.sortedBy { it.triggerAtMillis }
    }

    private fun parseTriggerMillis(d: AiNotificationDirective, nowMillis: Long): Long? {
        if (d.triggerAtIso.isNotBlank()) {
            val parsed = runCatching { OffsetDateTime.parse(d.triggerAtIso).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching { Instant.parse(d.triggerAtIso).toEpochMilli() }.getOrNull()
            if (parsed != null) return parsed
        }
        if (d.triggerInMinutes != null && d.triggerInMinutes > 0) {
            return nowMillis + d.triggerInMinutes * 60_000L
        }
        return null
    }

    fun scheduleAlarm(context: Context, alert: ScheduledAlert) {
        if (alert.statusEnum != AlertStatus.SCHEDULED) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlertReceiver::class.java).apply {
            putExtra(EXTRA_ALERT_ID, alert.id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alert.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAt = alert.triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        runCatching {
            if (canScheduleExactAlarms(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    fun cancelAlarm(context: Context, alertId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlertReceiver::class.java).apply {
            putExtra(EXTRA_ALERT_ID, alertId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alertId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }
}
