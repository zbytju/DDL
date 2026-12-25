package com.ddl.app.domain

import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.RecurrenceRule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object RecurrenceEngine {

    /**
     * Computes the next due timestamp (and lunar fields if applicable) when a repeating DDL is completed.
     */
    fun nextOccurrence(item: DdlItem, zone: ZoneId = ZoneId.systemDefault()): DdlItem? {
        val rule = item.recurrenceEnum
        if (rule == RecurrenceRule.NONE) return null

        val interval = item.recurrenceInterval.coerceAtLeast(1)
        val currentDueZdt = Instant.ofEpochMilli(item.dueAtMillis).atZone(zone)
        val spanMillis = (item.dueAtMillis - item.startAtMillis).coerceAtLeast(3_600_000L)

        if (item.isLunar && (rule == RecurrenceRule.YEARLY || rule == RecurrenceRule.MONTHLY)) {
            val baseLunar = if (item.lunarYear > 0 && item.lunarMonth > 0 && item.lunarDay > 0) {
                LunarDate(item.lunarYear, item.lunarMonth, item.lunarDay, item.isLunarLeap)
            } else {
                LunarCalendarEngine.solarToLunar(currentDueZdt.toLocalDate())
            }
            val nextLunar = if (rule == RecurrenceRule.YEARLY) {
                val targetYear = baseLunar.year + interval
                val maxDay = LunarCalendarEngine.monthDays(targetYear, baseLunar.month)
                LunarDate(targetYear, baseLunar.month, baseLunar.day.coerceAtMost(maxDay), false)
            } else {
                var m = baseLunar.month + interval
                var y = baseLunar.year
                while (m > 12) {
                    m -= 12
                    y += 1
                }
                val maxDay = LunarCalendarEngine.monthDays(y, m)
                LunarDate(y, m, baseLunar.day.coerceAtMost(maxDay), false)
            }
            val nextSolarDate = LunarCalendarEngine.lunarToSolar(
                nextLunar.year,
                nextLunar.month,
                nextLunar.day,
                nextLunar.isLeap
            )
            val nextDue = nextSolarDate.atTime(currentDueZdt.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
            return item.copy(
                startAtMillis = nextDue - spanMillis,
                dueAtMillis = nextDue,
                lunarYear = nextLunar.year,
                lunarMonth = nextLunar.month,
                lunarDay = nextLunar.day,
                isLunarLeap = nextLunar.isLeap,
                progress = 0,
                completedAtMillis = null
            )
        }

        val nextDueZdt = when (rule) {
            RecurrenceRule.DAILY -> currentDueZdt.plusDays(interval.toLong())
            RecurrenceRule.WEEKLY -> currentDueZdt.plusWeeks(interval.toLong())
            RecurrenceRule.MONTHLY -> currentDueZdt.plusMonths(interval.toLong())
            RecurrenceRule.YEARLY -> currentDueZdt.plusYears(interval.toLong())
            RecurrenceRule.CUSTOM_DAYS -> currentDueZdt.plusDays(interval.toLong())
            RecurrenceRule.NONE -> return null
        }
        val nextDueMillis = nextDueZdt.toInstant().toEpochMilli()
        return item.copy(
            startAtMillis = nextDueMillis - spanMillis,
            dueAtMillis = nextDueMillis,
            progress = 0,
            completedAtMillis = null
        )
    }

    /**
     * Computes consecutive daily streak for a habit ending today or yesterday.
     */
    fun calculateHabitStreak(checkIns: List<HabitCheckIn>, today: LocalDate = LocalDate.now()): Int {
        if (checkIns.isEmpty()) return 0
        val days = checkIns.map { it.dateEpochDay }.toHashSet()
        var cursor = today.toEpochDay()
        if (!days.contains(cursor)) {
            cursor -= 1L
        }
        var streak = 0
        while (days.contains(cursor)) {
            streak++
            cursor -= 1L
        }
        return streak
    }
}
