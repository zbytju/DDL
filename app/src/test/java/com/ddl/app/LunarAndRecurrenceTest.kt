package com.ddl.app

import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.RecurrenceRule
import com.ddl.app.domain.LunarCalendarEngine
import com.ddl.app.domain.RecurrenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LunarAndRecurrenceTest {

    @Test
    fun solarToLunarKnownSpringFestivalDatesAndRoundTrip() {
        // 2025-01-29 is Lunar 2025-01-01 (正月初一)
        val sf2025 = LunarCalendarEngine.solarToLunar(LocalDate.of(2025, 1, 29))
        assertEquals(2025, sf2025.year)
        assertEquals(1, sf2025.month)
        assertEquals(1, sf2025.day)
        assertFalse(sf2025.isLeap)
        assertEquals("正月初一", sf2025.formatChinese())
        assertEquals(LocalDate.of(2025, 1, 29), LunarCalendarEngine.lunarToSolar(2025, 1, 1, false))

        // 2026-02-17 is Lunar 2026-01-01 (正月初一)
        val sf2026 = LunarCalendarEngine.solarToLunar(LocalDate.of(2026, 2, 17))
        assertEquals(2026, sf2026.year)
        assertEquals(1, sf2026.month)
        assertEquals(1, sf2026.day)
        assertEquals(LocalDate.of(2026, 2, 17), LunarCalendarEngine.lunarToSolar(2026, 1, 1, false))
    }

    @Test
    fun lunarYearlyRecurrenceAdvancesToNextLunarYear() {
        val zone = ZoneId.of("Asia/Shanghai")
        val due2025 = LocalDate.of(2025, 1, 29).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val item = DdlItem(
            id = "lunar1",
            title = "农历新年复盘",
            startAtMillis = due2025 - 86400_000L,
            dueAtMillis = due2025,
            isLunar = true,
            lunarYear = 2025,
            lunarMonth = 1,
            lunarDay = 1,
            recurrenceRule = RecurrenceRule.YEARLY.name,
            recurrenceInterval = 1,
            progress = 100,
            createdAtMillis = due2025,
            updatedAtMillis = due2025
        )
        val next = RecurrenceEngine.nextOccurrence(item, zone)
        assertNotNull(next)
        assertEquals(2026, next!!.lunarYear)
        assertEquals(1, next.lunarMonth)
        assertEquals(1, next.lunarDay)
        assertEquals(0, next.progress)
        val nextSolar = java.time.Instant.ofEpochMilli(next.dueAtMillis).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 2, 17), nextSolar)
    }

    @Test
    fun habitStreakCalculationHandlesTodayYesterdayAndGap() {
        val today = LocalDate.of(2026, 12, 21)
        val checkIns = listOf(
            HabitCheckIn("1", "h1", today.toEpochDay(), 0L),
            HabitCheckIn("2", "h1", today.minusDays(1).toEpochDay(), 0L),
            HabitCheckIn("3", "h1", today.minusDays(2).toEpochDay(), 0L),
            HabitCheckIn("4", "h1", today.minusDays(5).toEpochDay(), 0L)
        )
        assertEquals(3, RecurrenceEngine.calculateHabitStreak(checkIns, today))

        val yesterdayOnly = checkIns.drop(1)
        assertEquals(2, RecurrenceEngine.calculateHabitStreak(yesterdayOnly, today))
    }
}
