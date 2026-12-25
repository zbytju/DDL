package com.ddl.app.ai

import com.ddl.app.data.model.AiActionStep
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.AiNotificationDirective
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.AiTaskRisk
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.QuickImportDraft
import com.ddl.app.data.model.QuietHoursConfig
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.SubtaskItem
import com.ddl.app.domain.CountdownEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

@Serializable
internal data class LlmAnalysisResponseDto(
    val pressureScore: Int = 40,
    val stressLevel: String = StressLevel.MODERATE.name,
    val headline: String = "",
    val briefing: String = "",
    val workloadSummary: String = "",
    val actionPlan: List<AiActionStep> = emptyList(),
    val taskRisks: List<AiTaskRisk> = emptyList(),
    val notificationPlan: List<AiNotificationDirective> = emptyList()
)

@Serializable
internal data class LlmQuickImportResponseDto(
    val items: List<QuickImportDraft> = emptyList()
)

data class AnalysisOutcome(
    val snapshot: AiAnalysisSnapshot,
    val errorMessage: String? = null
)

object DdlAiAnalyzer {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    suspend fun analyzeWorkspace(
        profile: AiProviderProfile?,
        decryptedApiKey: String,
        activeItems: List<DdlItem>,
        subtasksByDdl: Map<String, List<SubtaskItem>>,
        categoriesById: Map<String, DdlCategory>,
        recentLogs: List<CompletionLog>,
        persona: AiPersona,
        quietHours: QuietHoursConfig,
        triggerReason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AnalysisOutcome {
        if (profile == null || decryptedApiKey.isBlank()) {
            val fallback = CountdownEngine.buildOfflineFallbackSnapshot(
                activeItems = activeItems,
                nowMillis = nowMillis,
                persona = persona,
                triggerReason = triggerReason
            )
            return AnalysisOutcome(snapshot = fallback, errorMessage = null)
        }

        val zone = ZoneId.systemDefault()
        val nowIso = Instant.ofEpochMilli(nowMillis).atZone(zone).format(isoFormatter)
        val onTimeRate = if (recentLogs.isEmpty()) "暂无历史记录" else {
            val rate = (recentLogs.count { it.wasOnTime } * 100.0 / recentLogs.size).roundToInt()
            "${rate}% (近 ${recentLogs.size} 项)"
        }

        val tasksDescription = activeItems
            .filter { !it.isCompleted }
            .sortedBy { it.dueAtMillis }
            .take(25)
            .joinToString("\n") { item ->
                val b = CountdownEngine.compute(item, nowMillis)
                val catName = categoriesById[item.categoryId]?.name ?: item.categoryId
                val subs = subtasksByDdl[item.id].orEmpty()
                val subSummary = if (subs.isEmpty()) "无子任务" else {
                    "子任务 ${subs.count { it.isCompleted }}/${subs.size} 完成"
                }
                val dueIso = Instant.ofEpochMilli(item.dueAtMillis).atZone(zone).format(isoFormatter)
                val totalHours = (b.totalAbsSeconds / 3600.0)
                val detailedSpan = "${b.days}天${b.hours}小时${b.minutes}分(总计约${"%.1f".format(totalHours)}小时)"
                val statusStr = if (b.isOverdue) "已逾期 $detailedSpan" else "剩余 $detailedSpan"
                "- id=${item.id} | 标题=${item.title} | 模式=${item.modeEnum.label} | 分类=$catName | 重要度=${item.importance}/5 | 截止=$dueIso ($statusStr) | 时间已过=${(b.timeElapsedRatio * 100).roundToInt()}% | 用户完成进度=${item.progress}% | $subSummary | 预计耗时=${item.estimatedMinutes}分钟 | 备注=${item.notes.take(80)}"
            }.ifBlank { "当前无未完成任务。" }

        val systemPrompt = """
你是「DDL」应用的内置智能时间参谋与自主通知调度引擎。
【人设风格】${persona.label}：${persona.promptDirective}
【核心任务】
1. 综合所有任务的剩余时间、时间流逝比例、用户已更新的完成进度(%)、重要度与历史按时完成率，评估当前真实紧张程度与心理压力指数（0~100）。
2. 给出极具可执行性的今日行动方案（actionPlan）和逐任务风险点评（taskRisks）。
3. 自主决策接下来 24~48 小时内**什么时候发通知、以什么紧急级别发、发什么内容**（notificationPlan）：
   - urgencyTier 仅限: "SILENT_NUDGE"（静默轻提示）、"STANDARD"（常规铃声震动）、"URGENT_ALARM"（高危强告警震动）、"PINNED_ONGOING"（状态栏常驻秒级倒计时）。
   - 合理控制频率（通常 1~5 条精准提醒），优先提醒进度明显落后于时间线、或 24h 内高危的任务；尽量避开用户免打扰时段，除非有极高危死线必须突破。
   - triggerAtIso 必须使用带时区的 ISO-8601 时间（如 2026-12-22T09:30:00+08:00），且晚于当前时间。

严格输出单个合法 JSON 对象，不要输出任何额外解释或 Markdown 包裹，结构如下：
{
  "pressureScore": 0到100的整数,
  "stressLevel": "CALM" | "MODERATE" | "HIGH" | "CRITICAL",
  "headline": "18字以内的杂志风精炼标题",
  "briefing": "80~180字的深度态势分析与压力建议",
  "workloadSummary": "一句话量化概览",
  "actionPlan": [
    {"title": "动作标题", "detail": "具体做法", "ddlId": "对应id或null", "estimatedMinutes": 30}
  ],
  "taskRisks": [
    {"ddlId": "对应id", "riskLevel": "CALM|MODERATE|HIGH|CRITICAL", "comment": "20字内精准点评"}
  ],
  "notificationPlan": [
    {
      "ddlId": "对应id或null",
      "triggerAtIso": "ISO-8601时间",
      "urgencyTier": "SILENT_NUDGE|STANDARD|URGENT_ALARM|PINNED_ONGOING",
      "title": "通知标题(16字内)",
      "body": "符合人设风格的精准通知正文(45字内)",
      "reason": "为何选这个时间与级别"
    }
  ]
}
        """.trimIndent()

        val quietStr = if (quietHours.enabled) {
            "%02d:%02d ~ %02d:%02d（高危突破=${if (quietHours.allowCriticalBreakthrough) "允许" else "禁止"}）"
                .format(quietHours.startHour, quietHours.startMinute, quietHours.endHour, quietHours.endMinute)
        } else {
            "未开启"
        }

        val userPrompt = """
当前本地时间：$nowIso
触发原因：$triggerReason
历史按时完成率：$onTimeRate
用户免打扰时段：$quietStr

活跃任务清单：
$tasksDescription

请输出完整 JSON 分析与自主通知调度方案。
        """.trimIndent()

        val llmResult = LlmClient.complete(
            profile = profile,
            decryptedApiKey = decryptedApiKey,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            useVisionModel = false,
            expectJson = true,
            maxTokens = 8192
        )

        return llmResult.fold(
            onSuccess = { completion ->
                parseAnalysisCompletion(
                    completion = completion,
                    profile = profile,
                    activeItems = activeItems,
                    persona = persona,
                    triggerReason = triggerReason,
                    nowMillis = nowMillis
                )
            },
            onFailure = { err ->
                val fallback = CountdownEngine.buildOfflineFallbackSnapshot(
                    activeItems = activeItems,
                    nowMillis = nowMillis,
                    persona = persona,
                    triggerReason = "$triggerReason (回退本地)"
                )
                AnalysisOutcome(
                    snapshot = fallback,
                    errorMessage = "大模型调用失败，已使用本地规则保底：${err.message}"
                )
            }
        )
    }

    internal fun parseAnalysisCompletion(
        completion: LlmCompletionResult,
        profile: AiProviderProfile,
        activeItems: List<DdlItem>,
        persona: AiPersona,
        triggerReason: String,
        nowMillis: Long
    ): AnalysisOutcome {
        return runCatching {
            val cleanedJson = LlmClient.extractAndRepairJson(completion.content)
            val dto = json.decodeFromString<LlmAnalysisResponseDto>(cleanedJson)
            val clampedScore = dto.pressureScore.coerceIn(0, 100)
            val normalizedLevel = runCatching { StressLevel.valueOf(dto.stressLevel.uppercase()) }
                .getOrElse {
                    when {
                        clampedScore >= 80 -> StressLevel.CRITICAL
                        clampedScore >= 58 -> StressLevel.HIGH
                        clampedScore >= 32 -> StressLevel.MODERATE
                        else -> StressLevel.CALM
                    }
                }
            val normalizedNotifications = dto.notificationPlan.map { n ->
                val tier = runCatching { AlertTier.valueOf(n.urgencyTier.uppercase()) }
                    .getOrDefault(AlertTier.STANDARD)
                n.copy(urgencyTier = tier.name)
            }

            val snapshot = AiAnalysisSnapshot(
                id = UUID.randomUUID().toString(),
                createdAtMillis = nowMillis,
                triggerReason = triggerReason,
                providerLabel = profile.label,
                modelName = completion.modelUsed.ifBlank { profile.modelName },
                pressureScore = clampedScore,
                stressLevel = normalizedLevel.name,
                headline = dto.headline.ifBlank { "AI 态势研判完成 · 压力指数 $clampedScore" },
                briefing = dto.briefing.ifBlank { completion.content.take(260) },
                workloadSummary = dto.workloadSummary.ifBlank { "共分析 ${activeItems.size} 项活跃任务" },
                actionPlanJson = json.encodeToString(dto.actionPlan),
                taskRisksJson = json.encodeToString(dto.taskRisks),
                notificationPlanJson = json.encodeToString(normalizedNotifications),
                rawThinking = completion.thinking,
                isOfflineFallback = false
            )
            AnalysisOutcome(snapshot = snapshot, errorMessage = null)
        }.getOrElse { parseErr ->
            val fallback = CountdownEngine.buildOfflineFallbackSnapshot(
                activeItems = activeItems,
                nowMillis = nowMillis,
                persona = persona,
                triggerReason = "$triggerReason (解析回退)"
            )
            AnalysisOutcome(
                snapshot = fallback,
                errorMessage = "模型返回 JSON 解析异常，已自动降级本地分析：${parseErr.message}"
            )
        }
    }

    /**
     * Parses natural language sentences, pasted notices, or multiple screenshots into DDL drafts.
     */
    suspend fun parseQuickImport(
        profile: AiProviderProfile?,
        decryptedApiKey: String,
        inputText: String,
        images: List<LlmImageAttachment>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<List<QuickImportDraft>> {
        if (profile == null || decryptedApiKey.isBlank()) {
            if (images.isNotEmpty()) {
                return Result.failure(IllegalStateException("截图识别需要先在「设置 → 模型工坊」配置支持视觉的大模型 API Key"))
            }
            return Result.success(parseNaturalLanguageOffline(inputText, nowMillis))
        }

        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val systemPrompt = """
你是「DDL」应用的智能信息提取助手。用户会输入一句自然语言、一整段通知公告，或上传多张日程/群聊/作业截图。
请精准提取出其中所有的截止任务（DDL）、重要事件或周期习惯，生成草稿清单。
当前本地时间：${nowZdt.format(isoFormatter)}（星期${nowZdt.dayOfWeek.value}）。
categoryId 仅限: "work", "study", "life", "health", "event", "other"。
mode 仅限: "DEADLINE", "ANNIVERSARY", "HABIT"。
strict JSON 输出（不要额外说明）：
{
  "items": [
    {
      "title": "简洁明确的任务标题",
      "dueAtIso": "ISO-8601带时区截止时间，若未写具体时分默认当天23:59",
      "categoryId": "work|study|life|health|event|other",
      "importance": 1到5整数,
      "notes": "提取出的提交方式、地点、链接或关键细节",
      "mode": "DEADLINE",
      "subtasks": ["可选拆解出的子步骤1", "子步骤2"]
    }
  ]
}
        """.trimIndent()

        val userPrompt = buildString {
            if (inputText.isNotBlank()) {
                appendLine("用户输入文本：")
                appendLine(inputText)
            }
            if (images.isNotEmpty()) {
                appendLine("附带 ${images.size} 张通知/聊天/日程截图，请仔细识别图片中的所有截止日期与要求。")
            }
        }

        val result = LlmClient.complete(
            profile = profile,
            decryptedApiKey = decryptedApiKey,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            images = images,
            useVisionModel = images.isNotEmpty(),
            expectJson = true,
            maxTokens = 4096
        )

        return result.mapCatching { completion ->
            val cleaned = LlmClient.extractAndRepairJson(completion.content)
            val dto = json.decodeFromString<LlmQuickImportResponseDto>(cleaned)
            if (dto.items.isEmpty()) {
                error("未能识别出有效 DDL 条目，请补充更明确的时间或任务描述")
            }
            dto.items
        }
    }

    /**
     * Lightweight offline natural-language fallback parser for Chinese/English quick phrases.
     */
    fun parseNaturalLanguageOffline(text: String, nowMillis: Long): List<QuickImportDraft> {
        val zone = ZoneId.systemDefault()
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        return lines.map { line ->
            var targetDate = now.toLocalDate()
            var targetHour = 23
            var targetMin = 59

            when {
                line.contains("大后天") -> targetDate = targetDate.plusDays(3)
                line.contains("后天") -> targetDate = targetDate.plusDays(2)
                line.contains("明天") || line.contains("明日") -> targetDate = targetDate.plusDays(1)
                line.contains("下周") -> targetDate = targetDate.plusWeeks(1)
            }

            // Match explicit MM月DD日 or YYYY-MM-DD
            val dateRegex = Regex("(?:(\\d{4})[-/.年])?(\\d{1,2})[-/.月](\\d{1,2})[日号]?")
            dateRegex.find(line)?.let { m ->
                val y = m.groupValues[1].toIntOrNull() ?: targetDate.year
                val mo = m.groupValues[2].toIntOrNull()?.coerceIn(1, 12) ?: targetDate.monthValue
                val d = m.groupValues[3].toIntOrNull()?.coerceIn(1, 28) ?: targetDate.dayOfMonth
                runCatching { targetDate = LocalDate.of(y, mo, d) }
            }

            // Match HH:mm or X点
            val timeRegex = Regex("(\\d{1,2})[:：点时](\\d{1,2})?")
            timeRegex.find(line)?.let { m ->
                var h = m.groupValues[1].toIntOrNull() ?: 23
                val min = m.groupValues[2].toIntOrNull() ?: 0
                if ((line.contains("下午") || line.contains("晚上")) && h in 1..11) h += 12
                targetHour = h.coerceIn(0, 23)
                targetMin = min.coerceIn(0, 59)
            }

            val dueZdt = LocalDateTime.of(targetDate.year, targetDate.monthValue, targetDate.dayOfMonth, targetHour, targetMin)
                .atZone(zone)
            val category = when {
                line.contains("论文") || line.contains("作业") || line.contains("考试") || line.contains("实验") -> "study"
                line.contains("汇报") || line.contains("项目") || line.contains("会议") || line.contains("上线") -> "work"
                line.contains("还款") || line.contains("房租") || line.contains("水电") || line.contains("续费") -> "life"
                line.contains("生日") || line.contains("纪念") -> "event"
                else -> "other"
            }

            QuickImportDraft(
                title = line.take(36),
                dueAtIso = dueZdt.format(isoFormatter),
                categoryId = category,
                importance = if (line.contains("重要") || line.contains("紧急") || line.contains("考试")) 5 else 3,
                notes = "由本地快速语义解析创建",
                mode = DdlMode.DEADLINE.name
            )
        }
    }
}
