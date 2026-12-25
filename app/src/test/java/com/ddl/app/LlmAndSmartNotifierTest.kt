package com.ddl.app

import com.ddl.app.ai.DdlAiAnalyzer
import com.ddl.app.ai.LlmClient
import com.ddl.app.ai.LlmCompletionResult
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.AiProviderType
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DefaultCategories
import com.ddl.app.data.model.QuietHoursConfig
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.ThinkingLevel
import com.ddl.app.domain.BackupAndSyncEngine
import com.ddl.app.domain.DdlBackupBundle
import com.ddl.app.notification.QuietHoursGuardrail
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class LlmAndSmartNotifierTest {

    @Test
    fun deepSeekThinkingPayloadConfiguresThinkingAndOmitsTemperature() {
        val payload = LlmClient.buildOpenAiPayload(
            providerType = AiProviderType.DEEPSEEK,
            model = "deepseek-flash",
            systemPrompt = "sys",
            userPrompt = "usr",
            images = emptyList(),
            expectJson = true,
            maxTokens = 8192,
            thinkingLevel = ThinkingLevel.HIGH,
            minimalFallback = false
        )
        assertEquals("enabled", payload["thinking"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        assertEquals("high", payload["reasoning_effort"]?.jsonPrimitive?.content)
        assertNull("temperature must be omitted when thinking is enabled", payload["temperature"])
    }

    @Test
    fun extractAndRepairJsonStripsThinkBlockAndFixesTrailingCommas() {
        val noisy = """
            <think>Analyzing 3 deadlines carefully...</think>
            ```json
            {
              "pressureScore": 78,
              "stressLevel": "HIGH",
              "headline": "双死线叠加预警",
              "briefing": "今晚优先推进论文终稿。",
              "workloadSummary": "2项高危",
              "actionPlan": [],
              "taskRisks": [],
              "notificationPlan": [],
            }
            ```
        """.trimIndent()

        val cleaned = LlmClient.extractAndRepairJson(noisy)
        assertTrue(cleaned.startsWith("{"))
        assertFalse(cleaned.contains("<think>"))

        val profile = AiProviderProfile(id = "p1", label = "DeepSeek", providerType = AiProviderType.DEEPSEEK, modelName = "deepseek-flash")
        val outcome = DdlAiAnalyzer.parseAnalysisCompletion(
            completion = LlmCompletionResult(content = noisy, thinking = "internal"),
            profile = profile,
            activeItems = emptyList(),
            persona = AiPersona.ADVISOR,
            triggerReason = "test",
            nowMillis = 1_700_000_000_000L
        )
        assertNull(outcome.errorMessage)
        assertEquals(78, outcome.snapshot.pressureScore)
        assertEquals(StressLevel.HIGH, outcome.snapshot.stressLevelEnum)
        assertEquals("双死线叠加预警", outcome.snapshot.headline)
    }

    @Test
    fun quietHoursGuardrailDefersStandardAndAllowsCriticalBreakthrough() {
        val zone = ZoneId.of("Asia/Shanghai")
        val config = QuietHoursConfig(
            enabled = true,
            startHour = 23,
            startMinute = 0,
            endHour = 7,
            endMinute = 30,
            allowCriticalBreakthrough = true
        )
        val lateNight = LocalDate.of(2026, 12, 21).atTime(LocalTime.of(23, 45)).atZone(zone).toInstant().toEpochMilli()

        val stdRes = QuietHoursGuardrail.resolve(lateNight, AlertTier.STANDARD, config, zone)
        assertTrue(stdRes.wasDeferredByQuietHours)
        val deferredLocal = java.time.Instant.ofEpochMilli(stdRes.effectiveTriggerMillis).atZone(zone).toLocalDateTime()
        assertEquals(LocalDate.of(2026, 12, 22), deferredLocal.toLocalDate())
        assertEquals(LocalTime.of(7, 30), deferredLocal.toLocalTime())

        val urgentRes = QuietHoursGuardrail.resolve(lateNight, AlertTier.URGENT_ALARM, config, zone)
        assertFalse(urgentRes.wasDeferredByQuietHours)
        assertEquals(lateNight, urgentRes.effectiveTriggerMillis)

        val strictConfig = config.copy(allowCriticalBreakthrough = false)
        val strictUrgent = QuietHoursGuardrail.resolve(lateNight, AlertTier.URGENT_ALARM, strictConfig, zone)
        assertTrue(strictUrgent.wasDeferredByQuietHours)
    }

    @Test
    fun jsonBackupAndIcsExportImportRoundTrip() {
        val now = 1_766_300_000_000L
        val item = DdlItem(
            id = "b1",
            title = "提交系统设计文档",
            notes = "附架构图与评审记录",
            startAtMillis = now - 3600_000L,
            dueAtMillis = now + 48 * 3600_000L,
            progress = 45,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val bundle = DdlBackupBundle(
            exportedAtMillis = now,
            categories = DefaultCategories.all,
            items = listOf(item),
            subtasks = emptyList(),
            habitCheckIns = emptyList(),
            completionLogs = emptyList()
        )
        val encoded = BackupAndSyncEngine.encodeBackupJson(bundle)
        val decoded = BackupAndSyncEngine.decodeBackupJson(encoded)
        assertEquals(1, decoded.items.size)
        assertEquals("提交系统设计文档", decoded.items.first().title)
        assertEquals(45, decoded.items.first().progress)

        val ics = BackupAndSyncEngine.exportToIcs(listOf(item))
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        val imported = BackupAndSyncEngine.importFromIcs(ics, now)
        assertEquals(1, imported.size)
        assertEquals("提交系统设计文档", imported.first().title)
    }
}
