package com.ddl.app.domain

import com.ddl.app.data.model.AiActionStep
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.AiNotificationDirective
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiTaskRisk
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.StressLevel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class UrgencyTone {
    CALM,     // Deep Teal / Cerulean
    CAUTION,  // Warm Amber / Burnished Gold
    CRITICAL  // Editorial Crimson / Coral
}

enum class EisenhowerQuadrant(val title: String, val subtitle: String) {
    Q1_DO_FIRST("重要且紧急", "立即优先攻克"),
    Q2_SCHEDULE("重要不紧急", "规划稳步推进"),
    Q3_DELEGATE("紧急不重要", "速战速决/精简"),
    Q4_ELIMINATE("不紧急不重要", "从容安排/延后")
}

data class CountdownBreakdown(
    val isOverdue: Boolean,
    val isCountUp: Boolean,
    val totalAbsSeconds: Long,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
    val timeElapsedRatio: Float, // 0f..1f
    val workProgressRatio: Float, // 0f..1f
    val pacingGap: Float, // timeElapsedRatio - workProgressRatio (>0 means behind schedule)
    val effectiveUrgencyScore: Float, // 0..100
    val tone: UrgencyTone
) {
    fun formatPrimaryCompact(): String {
        return when {
            days > 0 -> "${days}天 ${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
            else -> "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        }
    }

    fun formatClockOnly(): String {
        return "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

object CountdownEngine {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun compute(item: DdlItem, nowMillis: Long): CountdownBreakdown {
        val mode = item.modeEnum
        val workRatio = (item.progress.coerceIn(0, 100)) / 100f

        if (mode == DdlMode.ANNIVERSARY) {
            val diffMillis = nowMillis - item.dueAtMillis
            val absSec = abs(diffMillis) / 1000L
            val days = absSec / 86400L
            val hours = (absSec % 86400L) / 3600L
            val minutes = (absSec % 3600L) / 60L
            val seconds = absSec % 60L
            return CountdownBreakdown(
                isOverdue = false,
                isCountUp = diffMillis >= 0L,
                totalAbsSeconds = absSec,
                days = days,
                hours = hours,
                minutes = minutes,
                seconds = seconds,
                timeElapsedRatio = if (diffMillis >= 0L) 1f else 0f,
                workProgressRatio = workRatio,
                pacingGap = 0f,
                effectiveUrgencyScore = 10f,
                tone = UrgencyTone.CALM
            )
        }

        val remainingMillis = item.dueAtMillis - nowMillis
        val isOverdue = remainingMillis < 0L
        val absSec = abs(remainingMillis) / 1000L
        val days = absSec / 86400L
        val hours = (absSec % 86400L) / 3600L
        val minutes = (absSec % 3600L) / 60L
        val seconds = absSec % 60L

        val totalSpan = max(60_000L, item.dueAtMillis - item.startAtMillis)
        val elapsedMillis = (nowMillis - item.startAtMillis).coerceIn(0L, totalSpan)
        val timeElapsedRatio = (elapsedMillis.toDouble() / totalSpan.toDouble()).toFloat().coerceIn(0f, 1f)
        val pacingGap = (timeElapsedRatio - workRatio).coerceIn(-1f, 1f)

        val remainingHours = remainingMillis / 3_600_000.0
        val remainingWork = (1f - workRatio).coerceIn(0f, 1f)

        val timePressure = when {
            item.isCompleted -> 0f
            isOverdue -> 100f
            remainingHours <= 2.0 -> 96f
            remainingHours <= 12.0 -> 86f
            remainingHours <= 24.0 -> 75f
            remainingHours <= 72.0 -> 58f
            remainingHours <= 168.0 -> 38f
            else -> max(8f, 30f - (remainingHours / 24.0).toFloat() * 0.6f)
        }

        // Factor in user progress: high completion dramatically reduces effective pressure,
        // while lagging behind elapsed time amplifies urgency.
        val progressAdjusted = if (item.isCompleted) {
            0f
        } else {
            val base = timePressure * (0.30f + 0.70f * remainingWork)
            val lagPenalty = if (pacingGap > 0.15f) pacingGap * 28f else 0f
            val importanceBoost = (item.importance - 3) * 5f
            (base + lagPenalty + importanceBoost).coerceIn(0f, 100f)
        }

        val tone = when {
            item.isCompleted -> UrgencyTone.CALM
            isOverdue || progressAdjusted >= 72f || (remainingHours <= 24.0 && remainingWork > 0.25f) -> UrgencyTone.CRITICAL
            progressAdjusted >= 42f || pacingGap >= 0.22f || remainingHours <= 72.0 -> UrgencyTone.CAUTION
            else -> UrgencyTone.CALM
        }

        return CountdownBreakdown(
            isOverdue = isOverdue,
            isCountUp = false,
            totalAbsSeconds = absSec,
            days = days,
            hours = hours,
            minutes = minutes,
            seconds = seconds,
            timeElapsedRatio = timeElapsedRatio,
            workProgressRatio = workRatio,
            pacingGap = pacingGap,
            effectiveUrgencyScore = progressAdjusted,
            tone = tone
        )
    }

    fun classifyQuadrant(item: DdlItem, nowMillis: Long): EisenhowerQuadrant {
        val breakdown = compute(item, nowMillis)
        val isImportant = item.importance >= 4 || item.isStarred || item.isPinned
        val isUrgent = breakdown.tone == UrgencyTone.CRITICAL ||
            breakdown.effectiveUrgencyScore >= 55f ||
            (!breakdown.isCountUp && (item.dueAtMillis - nowMillis) <= 72L * 3_600_000L)
        return when {
            isImportant && isUrgent -> EisenhowerQuadrant.Q1_DO_FIRST
            isImportant && !isUrgent -> EisenhowerQuadrant.Q2_SCHEDULE
            !isImportant && isUrgent -> EisenhowerQuadrant.Q3_DELEGATE
            else -> EisenhowerQuadrant.Q4_ELIMINATE
        }
    }

    fun buildOfflineFallbackSnapshot(
        activeItems: List<DdlItem>,
        nowMillis: Long,
        persona: AiPersona,
        triggerReason: String
    ): AiAnalysisSnapshot {
        val deadlines = activeItems.filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
        val breakdowns = deadlines.map { it to compute(it, nowMillis) }
            .sortedByDescending { it.second.effectiveUrgencyScore }

        val topScore = breakdowns.firstOrNull()?.second?.effectiveUrgencyScore ?: 0f
        val avgTop3 = if (breakdowns.isEmpty()) 0f else {
            breakdowns.take(3).map { it.second.effectiveUrgencyScore }.average().toFloat()
        }
        val densityBonus = min(22f, breakdowns.count { it.second.effectiveUrgencyScore >= 55f } * 6f)
        val pressureScore = if (deadlines.isEmpty()) 8 else {
            (topScore * 0.55f + avgTop3 * 0.35f + densityBonus).roundToInt().coerceIn(5, 100)
        }

        val stressLevel = when {
            pressureScore >= 80 -> StressLevel.CRITICAL
            pressureScore >= 58 -> StressLevel.HIGH
            pressureScore >= 32 -> StressLevel.MODERATE
            else -> StressLevel.CALM
        }

        val criticalCount = breakdowns.count { it.second.tone == UrgencyTone.CRITICAL }
        val behindCount = breakdowns.count { it.second.pacingGap > 0.2f }

        val headline = when {
            deadlines.isEmpty() -> "清风朗月 · 当前暂无未完成的死线任务"
            stressLevel == StressLevel.CRITICAL -> "红线告警 · ${criticalCount} 项高危死线逼近，建议即刻进入冲刺"
            stressLevel == StressLevel.HIGH -> "节奏紧张 · 共 ${deadlines.size} 项活跃 DDL，其中 ${behindCount} 项进度落后于时间线"
            stressLevel == StressLevel.MODERATE -> "稳步推进 · 优先盯紧最临近的 ${min(2, deadlines.size)} 项核心截止节点"
            else -> "从容有度 · 时间余量充裕，适合提前推进关键子任务"
        }

        val topItem = breakdowns.firstOrNull()
        val briefing = buildString {
            if (topItem == null) {
                append("目前没有迫在眉睫的截止任务。可以趁现在整理下周计划，或为长期目标添加阶段性里程碑。")
            } else {
                val (item, b) = topItem
                val prefix = when (persona) {
                    AiPersona.ADVISOR -> "【离线分析】"
                    AiPersona.DRILL -> "【行动指令】"
                    AiPersona.WARM -> "【节奏陪伴】"
                    AiPersona.SHARP -> "【清醒播报】"
                }
                append(prefix)
                if (b.isOverdue) {
                    append("「${item.title}」已逾期 ${b.formatPrimaryCompact()}，当前进度 ${item.progress}%，请优先收尾或重新评估截止时间。")
                } else {
                    append("最紧迫任务「${item.title}」剩余 ${b.formatPrimaryCompact()}，时间已走 ${(b.timeElapsedRatio * 100).roundToInt()}%，你的进度为 ${item.progress}%。")
                }
                if (behindCount > 0) {
                    append(" 另有 ${behindCount} 项任务的完成进度明显落后于时间流逝速度，建议优先推进进度条以压低焦虑。")
                }
                append("（在设置中配置大模型 API Key 后，将升级为大模型深度推理与动态智能调度。）")
            }
        }

        val actions = breakdowns.take(3).map { (item, b) ->
            val targetProgress = min(100, item.progress + 25)
            AiActionStep(
                title = "推进「${item.title}」至 ${targetProgress}%",
                detail = if (b.isOverdue) {
                    "已逾期，建议立即集中处理核心交付物"
                } else {
                    "剩余 ${b.formatPrimaryCompact()} · 预计还需约 ${(item.estimatedMinutes * (100 - item.progress) / 100).coerceAtLeast(15)} 分钟"
                },
                ddlId = item.id,
                estimatedMinutes = (item.estimatedMinutes * (100 - item.progress) / 100).coerceIn(15, 120)
            )
        }

        val risks = breakdowns.map { (item, b) ->
            val risk = when (b.tone) {
                UrgencyTone.CRITICAL -> StressLevel.CRITICAL
                UrgencyTone.CAUTION -> StressLevel.HIGH
                UrgencyTone.CALM -> if (b.effectiveUrgencyScore >= 25f) StressLevel.MODERATE else StressLevel.CALM
            }
            val note = when {
                b.isOverdue -> "已逾期，亟需处理"
                b.pacingGap > 0.25f -> "进度落后时间线 ${(b.pacingGap * 100).roundToInt()}%"
                b.tone == UrgencyTone.CRITICAL -> "临近死线，建议立刻聚焦"
                else -> "节奏良好，稳步推进"
            }
            AiTaskRisk(ddlId = item.id, riskLevel = risk.name, comment = note)
        }

        val notifications = mutableListOf<AiNotificationDirective>()
        val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val zone = ZoneId.systemDefault()
        breakdowns.take(4).forEach { (item, b) ->
            if (!b.isOverdue) {
                val remainingMs = item.dueAtMillis - nowMillis
                val leadMs = when {
                    remainingMs > 24 * 3_600_000L -> 24 * 3_600_000L
                    remainingMs > 3 * 3_600_000L -> 2 * 3_600_000L
                    remainingMs > 45 * 60_000L -> 30 * 60_000L
                    else -> max(5 * 60_000L, remainingMs / 2)
                }
                val triggerAt = (item.dueAtMillis - leadMs).coerceAtLeast(nowMillis + 5 * 60_000L)
                val tier = when {
                    remainingMs <= 6 * 3_600_000L && item.progress < 80 -> AlertTier.URGENT_ALARM
                    remainingMs <= 24 * 3_600_000L -> AlertTier.STANDARD
                    else -> AlertTier.SILENT_NUDGE
                }
                notifications += AiNotificationDirective(
                    ddlId = item.id,
                    triggerAtIso = Instant.ofEpochMilli(triggerAt).atZone(zone).format(isoFormatter),
                    urgencyTier = tier.name,
                    title = if (tier == AlertTier.URGENT_ALARM) "死线告警：${item.title}" else "进度提醒：${item.title}",
                    body = "当前进度 ${item.progress}%，距离截止越来越近，建议抓紧推进下一步。",
                    reason = "离线保底规则按剩余时间与当前进度自动规划"
                )
            }
        }

        return AiAnalysisSnapshot(
            id = UUID.randomUUID().toString(),
            createdAtMillis = nowMillis,
            triggerReason = triggerReason,
            providerLabel = "本地规则引擎",
            modelName = "Offline-Heuristic-v1",
            pressureScore = pressureScore,
            stressLevel = stressLevel.name,
            headline = headline,
            briefing = briefing,
            workloadSummary = "活跃死线 ${deadlines.size} 项 · 高危 ${criticalCount} 项 · 滞后 ${behindCount} 项",
            actionPlanJson = json.encodeToString(actions),
            taskRisksJson = json.encodeToString(risks),
            notificationPlanJson = json.encodeToString(notifications),
            rawThinking = "",
            isOfflineFallback = true
        )
    }
}
