package com.ddl.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class DdlMode(val label: String) {
    DEADLINE("死线倒数"),
    ANNIVERSARY("纪念正数"),
    HABIT("周期习惯")
}

@Serializable
enum class RecurrenceRule(val label: String) {
    NONE("不重复"),
    DAILY("每天"),
    WEEKLY("每周"),
    MONTHLY("每月"),
    YEARLY("每年"),
    CUSTOM_DAYS("自定义间隔天")
}

@Serializable
enum class StressLevel(val label: String) {
    CALM("从容可控"),
    MODERATE("节奏紧凑"),
    HIGH("高压预警"),
    CRITICAL("极限冲刺")
}

@Serializable
enum class AlertTier(val label: String) {
    SILENT_NUDGE("静默轻提示"),
    STANDARD("常规推送"),
    URGENT_ALARM("紧急强告警"),
    PINNED_ONGOING("状态栏常驻")
}

@Serializable
enum class AlertSource(val label: String) {
    AI("AI 自主调度"),
    LOCAL_RULE("离线规则保底"),
    USER_CUSTOM("手动自定义")
}

@Serializable
enum class AlertStatus(val label: String) {
    SCHEDULED("待触发"),
    FIRED("已送达"),
    CANCELLED("已取消"),
    SUPPRESSED_DND("免打扰延后")
}

@Serializable
enum class AiProviderType(
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val defaultVisionModel: String
) {
    DEEPSEEK(
        label = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        defaultVisionModel = ""
    ),
    OPENAI_COMPAT(
        label = "OpenAI 兼容",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        defaultVisionModel = "gpt-4o"
    ),
    GEMINI(
        label = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        defaultVisionModel = "gemini-2.5-flash"
    ),
    ANTHROPIC(
        label = "Anthropic Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        defaultVisionModel = "claude-sonnet-4-20250514"
    )
}

@Serializable
enum class ThinkingLevel(val label: String, val apiValue: String) {
    OFF("关闭思考", "none"),
    LOW("轻度思考", "low"),
    MEDIUM("标准思考", "medium"),
    HIGH("深度思考", "high"),
    MAX("极限思考", "max")
}

@Serializable
enum class AiPersona(val label: String, val tagline: String, val promptDirective: String) {
    ADVISOR(
        label = "理性顾问",
        tagline = "冷静客观、拆解清晰、数据驱动",
        promptDirective = "以顶级项目经理和理性时间顾问的口吻交流：克制、精准、给出可立即落地的优先级排期与时间分配建议。"
    ),
    DRILL(
        label = "严厉督促",
        tagline = "直击拖延、干脆利落、倒逼行动",
        promptDirective = "以严格但负责任的教练口吻交流：直接指出进度滞后风险，不粉饰太平，用短促有力的命令式建议推动立即开工。"
    ),
    WARM(
        label = "温柔鼓励",
        tagline = "舒缓焦虑、拆分小步、稳定心态",
        promptDirective = "以温和、共情、减压的陪伴者口吻交流：先安抚压力，再把大任务拆成轻松可迈出的第一步，给予正向反馈。"
    ),
    SHARP(
        label = "毒舌唤醒",
        tagline = "犀利吐槽、幽默扎心、专治摆烂",
        promptDirective = "以幽默犀利、一针见血但善意的损友口吻交流：用生动调侃戳破拖延借口，同时给出切实可行的救场方案。"
    )
}

@Serializable
enum class ThemePreference(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("晨雾浅色"),
    DARK("黑曜深色")
}

@Serializable
@Entity(tableName = "categories")
data class DdlCategory(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: Long,
    val iconKey: String = "bookmark",
    val sortOrder: Int = 0
)

@Serializable
@Entity(
    tableName = "ddl_items",
    indices = [
        Index(value = ["dueAtMillis"]),
        Index(value = ["categoryId"]),
        Index(value = ["isArchived", "isDeleted"])
    ]
)
data class DdlItem(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String = "",
    val categoryId: String = "work",
    val mode: String = DdlMode.DEADLINE.name,
    val startAtMillis: Long,
    val dueAtMillis: Long,
    val isLunar: Boolean = false,
    val lunarYear: Int = 0,
    val lunarMonth: Int = 0,
    val lunarDay: Int = 0,
    val isLunarLeap: Boolean = false,
    val progress: Int = 0, // 0..100 manual or subtask-synced
    val syncProgressWithSubtasks: Boolean = true,
    val importance: Int = 3, // 1..5
    val isPinned: Boolean = false,
    val isStarred: Boolean = false,
    val isArchived: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null,
    val completedAtMillis: Long? = null,
    val recurrenceRule: String = RecurrenceRule.NONE.name,
    val recurrenceInterval: Int = 1,
    val habitStreak: Int = 0,
    val habitTargetPerWeek: Int = 7,
    val estimatedMinutes: Int = 60,
    val calendarEventId: Long? = null,
    val aiRiskLevel: String = StressLevel.CALM.name,
    val aiRiskNote: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    val modeEnum: DdlMode
        get() = runCatching { DdlMode.valueOf(mode) }.getOrDefault(DdlMode.DEADLINE)

    val recurrenceEnum: RecurrenceRule
        get() = runCatching { RecurrenceRule.valueOf(recurrenceRule) }.getOrDefault(RecurrenceRule.NONE)

    val aiRiskEnum: StressLevel
        get() = runCatching { StressLevel.valueOf(aiRiskLevel) }.getOrDefault(StressLevel.CALM)

    val isCompleted: Boolean
        get() = completedAtMillis != null || progress >= 100
}

@Serializable
@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = DdlItem::class,
            parentColumns = ["id"],
            childColumns = ["ddlId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["ddlId"])]
)
data class SubtaskItem(
    @PrimaryKey val id: String,
    val ddlId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
    val createdAtMillis: Long
)

@Serializable
@Entity(
    tableName = "habit_checkins",
    foreignKeys = [
        ForeignKey(
            entity = DdlItem::class,
            parentColumns = ["id"],
            childColumns = ["ddlId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["ddlId", "dateEpochDay"], unique = true)]
)
data class HabitCheckIn(
    @PrimaryKey val id: String,
    val ddlId: String,
    val dateEpochDay: Long,
    val checkedAtMillis: Long,
    val note: String = ""
)

@Serializable
@Entity(
    tableName = "ai_snapshots",
    indices = [Index(value = ["createdAtMillis"])]
)
data class AiAnalysisSnapshot(
    @PrimaryKey val id: String,
    val createdAtMillis: Long,
    val triggerReason: String,
    val providerLabel: String,
    val modelName: String,
    val pressureScore: Int, // 0..100
    val stressLevel: String,
    val headline: String,
    val briefing: String,
    val workloadSummary: String,
    val actionPlanJson: String, // JSON list of AiActionStep
    val taskRisksJson: String,  // JSON list of AiTaskRisk
    val notificationPlanJson: String, // JSON list of AiNotificationDirective
    val rawThinking: String = "",
    val isOfflineFallback: Boolean = false
) {
    val stressLevelEnum: StressLevel
        get() = runCatching { StressLevel.valueOf(stressLevel) }.getOrDefault(StressLevel.CALM)
}

@Serializable
@Entity(
    tableName = "scheduled_alerts",
    indices = [
        Index(value = ["triggerAtMillis"]),
        Index(value = ["ddlId"]),
        Index(value = ["status"])
    ]
)
data class ScheduledAlert(
    @PrimaryKey val id: String,
    val ddlId: String? = null,
    val triggerAtMillis: Long,
    val urgencyTier: String = AlertTier.STANDARD.name,
    val title: String,
    val body: String,
    val reason: String = "",
    val source: String = AlertSource.AI.name,
    val status: String = AlertStatus.SCHEDULED.name,
    val createdAtMillis: Long
) {
    val tierEnum: AlertTier
        get() = runCatching { AlertTier.valueOf(urgencyTier) }.getOrDefault(AlertTier.STANDARD)

    val sourceEnum: AlertSource
        get() = runCatching { AlertSource.valueOf(source) }.getOrDefault(AlertSource.AI)

    val statusEnum: AlertStatus
        get() = runCatching { AlertStatus.valueOf(status) }.getOrDefault(AlertStatus.SCHEDULED)
}

@Serializable
@Entity(
    tableName = "completion_logs",
    indices = [Index(value = ["completedAtMillis"])]
)
data class CompletionLog(
    @PrimaryKey val id: String,
    val ddlId: String,
    val title: String,
    val categoryId: String,
    val dueAtMillis: Long,
    val completedAtMillis: Long,
    val wasOnTime: Boolean,
    val leadTimeHours: Double,
    val mode: String = DdlMode.DEADLINE.name
)

@Serializable
data class AiActionStep(
    val title: String,
    val detail: String,
    val ddlId: String? = null,
    val estimatedMinutes: Int = 30
)

@Serializable
data class AiTaskRisk(
    val ddlId: String,
    val riskLevel: String = StressLevel.MODERATE.name,
    val comment: String = ""
)

@Serializable
data class AiNotificationDirective(
    val ddlId: String? = null,
    val triggerAtIso: String = "",
    val triggerInMinutes: Int? = null,
    val urgencyTier: String = AlertTier.STANDARD.name,
    val title: String,
    val body: String,
    val reason: String = ""
)

@Serializable
data class QuickImportDraft(
    val title: String,
    val dueAtIso: String,
    val startAtIso: String? = null,
    val categoryId: String = "work",
    val importance: Int = 3,
    val notes: String = "",
    val mode: String = DdlMode.DEADLINE.name,
    val subtasks: List<String> = emptyList(),
    val selected: Boolean = true
)

@Serializable
data class AiProviderProfile(
    val id: String,
    val label: String,
    val providerType: AiProviderType = AiProviderType.DEEPSEEK,
    val baseUrl: String = AiProviderType.DEEPSEEK.defaultBaseUrl,
    val encryptedApiKey: String = "",
    val modelName: String = AiProviderType.DEEPSEEK.defaultModel,
    val visionModelName: String = "",
    val thinkingLevel: ThinkingLevel = ThinkingLevel.MEDIUM,
    val isActive: Boolean = false
)

@Serializable
data class QuietHoursConfig(
    val enabled: Boolean = true,
    val startHour: Int = 23,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 30,
    val allowCriticalBreakthrough: Boolean = true
)

@Serializable
data class WebDavConfig(
    val url: String = "",
    val username: String = "",
    val encryptedPassword: String = "",
    val lastSyncMillis: Long = 0L
)

@Serializable
data class WidgetStyleConfig(
    val widgetId: Int,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val frostedAlpha: Float = 0.84f,
    val pinnedDdlId: String? = null
)

object DefaultCategories {
    val all = listOf(
        DdlCategory("work", "工作项目", 0xFF0EA5A4, "work", 0),
        DdlCategory("study", "学业考试", 0xFF3B82F6, "school", 1),
        DdlCategory("life", "生活账单", 0xFFF59E0B, "home", 2),
        DdlCategory("health", "健康习惯", 0xFF10B981, "favorite", 3),
        DdlCategory("event", "纪念重要日", 0xFFEC4899, "celebration", 4),
        DdlCategory("other", "其他事项", 0xFF8B5CF6, "bookmark", 5)
    )
}
