package com.ddl.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class LunarDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val isLeap: Boolean
) {
    fun formatChinese(): String {
        val monthNames = arrayOf(
            "", "正", "二", "三", "四", "五", "六",
            "七", "八", "九", "十", "冬", "腊"
        )
        val dayPrefix = arrayOf("初", "十", "廿", "三")
        val dayDigits = arrayOf("十", "一", "二", "三", "四", "五", "六", "七", "八", "九")
        val dayStr = when (day) {
            10 -> "初十"
            20 -> "二十"
            30 -> "三十"
            else -> "${dayPrefix[(day - 1) / 10]}${dayDigits[day % 10]}"
        }
        val leapPrefix = if (isLeap) "闰" else ""
        val monthStr = monthNames.getOrElse(month) { month.toString() }
        return "${leapPrefix}${monthStr}月$dayStr"
    }

    fun formatFull(): String = "农历${year}年 ${formatChinese()}"
}

/**
 * Self-contained Chinese Lunar <-> Solar calendar engine covering years 1900..2100.
 */
object LunarCalendarEngine {
    // Each entry encodes 1 year (1900..2100):
    // bits 0..3: leap month (0 if none)
    // bits 4..15: 12 normal months (1 = 30 days, 0 = 29 days, bit 15 is month 1)
    // bit 16: leap month days (1 = 30 days, 0 = 29 days)
    private val LUNAR_INFO = intArrayOf(
        0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2,
        0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977,
        0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970,
        0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950,
        0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557,
        0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5d0, 0x14573, 0x052d0, 0x0a9a8, 0x0e950, 0x06aa0,
        0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0,
        0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b5a0, 0x195a6,
        0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570,
        0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x055c0, 0x0ab60, 0x096d5, 0x092e0,
        0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5,
        0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930,
        0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530,
        0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45,
        0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0,
        0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0,
        0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4,
        0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0,
        0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160,
        0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252,
        0x0d520
    )

    private val BASE_SOLAR = LocalDate.of(1900, 1, 31)

    fun leapMonth(year: Int): Int {
        val idx = (year - 1900).coerceIn(0, LUNAR_INFO.lastIndex)
        return LUNAR_INFO[idx] and 0xf
    }

    fun leapMonthDays(year: Int): Int {
        val idx = (year - 1900).coerceIn(0, LUNAR_INFO.lastIndex)
        return if (leapMonth(year) != 0) {
            if ((LUNAR_INFO[idx] and 0x10000) != 0) 30 else 29
        } else 0
    }

    fun monthDays(year: Int, month: Int): Int {
        val idx = (year - 1900).coerceIn(0, LUNAR_INFO.lastIndex)
        val m = month.coerceIn(1, 12)
        return if ((LUNAR_INFO[idx] and (0x10000 shr m)) != 0) 30 else 29
    }

    fun yearDays(year: Int): Int {
        var sum = 348
        val idx = (year - 1900).coerceIn(0, LUNAR_INFO.lastIndex)
        var mask = 0x8000
        while (mask > 0x8) {
            if ((LUNAR_INFO[idx] and mask) != 0) sum += 1
            mask = mask shr 1
        }
        return sum + leapMonthDays(year)
    }

    fun solarToLunar(solarDate: LocalDate): LunarDate {
        var offset = ChronoUnit.DAYS.between(BASE_SOLAR, solarDate).toInt()
        if (offset < 0) return LunarDate(solarDate.year, solarDate.monthValue, solarDate.dayOfMonth, false)

        var year = 1900
        while (year < 2100 && offset > 0) {
            val daysInYear = yearDays(year)
            if (offset < daysInYear) break
            offset -= daysInYear
            year++
        }

        val leap = leapMonth(year)
        var isLeap = false
        var month = 1
        while (month <= 12 && offset >= 0) {
            val daysInMonth = if (leap > 0 && month == leap + 1 && !isLeap) {
                month--
                isLeap = true
                leapMonthDays(year)
            } else {
                monthDays(year, month)
            }
            if (offset < daysInMonth) break
            offset -= daysInMonth
            if (isLeap && month == leap) {
                isLeap = false
            }
            month++
        }
        return LunarDate(year = year, month = month.coerceIn(1, 12), day = (offset + 1).coerceIn(1, 30), isLeap = isLeap)
    }

    fun lunarToSolar(year: Int, month: Int, day: Int, isLeap: Boolean = false): LocalDate {
        val clampedYear = year.coerceIn(1900, 2099)
        var offset = 0L
        for (y in 1900 until clampedYear) {
            offset += yearDays(y)
        }
        val leap = leapMonth(clampedYear)
        for (m in 1 until month.coerceIn(1, 12)) {
            offset += monthDays(clampedYear, m)
            if (leap == m) offset += leapMonthDays(clampedYear)
        }
        if (isLeap && leap == month) {
            offset += monthDays(clampedYear, month)
        }
        val maxDay = if (isLeap && leap == month) leapMonthDays(clampedYear) else monthDays(clampedYear, month)
        offset += (day.coerceIn(1, maxDay) - 1)
        return BASE_SOLAR.plusDays(offset)
    }
}
