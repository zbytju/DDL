package com.ddl.app

import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.domain.CountdownEngine
import com.ddl.app.domain.EisenhowerQuadrant
import com.ddl.app.domain.UrgencyTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CountdownAndPressureEngineTest {

    @Test
    fun exactSecondCountdownBreakdown() {
        val now = 1_700_000_000_000L
        val due = now + (2L * 86400 + 3L * 3600 + 4L * 60 + 5L) * 1000L
        val item = DdlItem(
            id = "t1",
            title = "精准秒级测试",
            startAtMillis = now - 86400_000L,
            dueAtMillis = due,
            createdAtMillis = now - 86400_000L,
            updatedAtMillis = now
        )
        val b = CountdownEngine.compute(item, now)
        assertFalse(b.isOverdue)
        assertEquals(2L, b.days)
        assertEquals(3L, b.hours)
        assertEquals(4L, b.minutes)
        assertEquals(5L, b.seconds)
        assertEquals("03:04:05", b.formatClockOnly())
        assertEquals("2天 03:04:05", b.formatPrimaryCompact())
    }

    @Test
    fun progressUpdateReducesEffectiveUrgencyAndChangesTone() {
        val now = 1_700_000_000_000L
        val start = now - 80L * 3600_000L
        val due = now + 20L * 3600_000L // 80% elapsed, 20h left

        val behindItem = DdlItem(
            id = "t2",
            title = "进度滞后任务",
            startAtMillis = start,
            dueAtMillis = due,
            progress = 10,
            importance = 4,
            createdAtMillis = start,
            updatedAtMillis = now
        )
        val almostDoneItem = behindItem.copy(progress = 92)

        val bBehind = CountdownEngine.compute(behindItem, now)
        val bAlmost = CountdownEngine.compute(almostDoneItem, now)

        assertEquals(UrgencyTone.CRITICAL, bBehind.tone)
        assertTrue(bBehind.pacingGap > 0.6f)
        assertTrue("Higher progress must lower urgency score", bAlmost.effectiveUrgencyScore < bBehind.effectiveUrgencyScore - 30f)
    }

    @Test
    fun anniversaryCountsUpAndEisenhowerClassifiesCorrectly() {
        val now = 1_700_000_000_000L
        val anniv = DdlItem(
            id = "a1",
            title = "入职纪念日",
            mode = DdlMode.ANNIVERSARY.name,
            startAtMillis = now - 100L * 86400_000L,
            dueAtMillis = now - 100L * 86400_000L,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val bAnniv = CountdownEngine.compute(anniv, now)
        assertTrue(bAnniv.isCountUp)
        assertEquals(100L, bAnniv.days)

        val q1 = DdlItem(
            id = "q1",
            title = "核心交付",
            startAtMillis = now - 3600_000L,
            dueAtMillis = now + 6L * 3600_000L,
            importance = 5,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val q2 = q1.copy(id = "q2", dueAtMillis = now + 20L * 86400_000L, importance = 5)
        assertEquals(EisenhowerQuadrant.Q1_DO_FIRST, CountdownEngine.classifyQuadrant(q1, now))
        assertEquals(EisenhowerQuadrant.Q2_SCHEDULE, CountdownEngine.classifyQuadrant(q2, now))
    }

    @Test
    fun offlineFallbackGeneratesPressureScoreAndNotifications() {
        val now = 1_700_000_000_000L
        val urgent = DdlItem(
            id = "u1",
            title = "答辩终稿",
            startAtMillis = now - 48L * 3600_000L,
            dueAtMillis = now + 5L * 3600_000L,
            progress = 20,
            importance = 5,
            createdAtMillis = now - 48L * 3600_000L,
            updatedAtMillis = now
        )
        val snapshot = CountdownEngine.buildOfflineFallbackSnapshot(
            activeItems = listOf(urgent),
            nowMillis = now,
            persona = AiPersona.DRILL,
            triggerReason = "unit-test"
        )
        assertTrue(snapshot.pressureScore >= 60)
        assertTrue(snapshot.notificationPlanJson.contains("u1"))
        assertTrue(snapshot.isOfflineFallback)
    }
}
