package com.ddl.app.data

import android.content.Context
import com.ddl.app.ai.AnalysisOutcome
import com.ddl.app.ai.DdlAiAnalyzer
import com.ddl.app.ai.LlmImageAttachment
import com.ddl.app.data.crypto.SecureKeyStore
import com.ddl.app.data.db.DdlDao
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.AiNotificationDirective
import com.ddl.app.data.model.AiTaskRisk
import com.ddl.app.data.model.AlertSource
import com.ddl.app.data.model.AlertStatus
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.DefaultCategories
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.QuickImportDraft
import com.ddl.app.data.model.ScheduledAlert
import com.ddl.app.data.model.SubtaskItem
import com.ddl.app.data.prefs.AppPreferences
import com.ddl.app.domain.BackupAndSyncEngine
import com.ddl.app.domain.CountdownEngine
import com.ddl.app.domain.DdlBackupBundle
import com.ddl.app.domain.RecurrenceEngine
import com.ddl.app.notification.NotificationChannels
import com.ddl.app.notification.SmartNotificationScheduler
import com.ddl.app.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

data class CompletionReceipt(
    val ddlId: String,
    val title: String,
    val previousProgress: Int,
    val completionLogId: String,
    val wasRecurringAdvanced: Boolean
)

class DdlRepository(
    private val context: Context,
    private val dao: DdlDao,
    val preferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val aiMutex = Mutex()
    private var debounceJob: Job? = null
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _lastAiError = MutableStateFlow<String?>(null)
    val lastAiError: StateFlow<String?> = _lastAiError.asStateFlow()

    val categories: Flow<List<DdlCategory>> = dao.observeCategories()
    val activeItems: Flow<List<DdlItem>> = dao.observeActiveItems()
    val archivedItems: Flow<List<DdlItem>> = dao.observeArchivedItems()
    val trashItems: Flow<List<DdlItem>> = dao.observeTrashItems()
    val subtasks: Flow<List<SubtaskItem>> = dao.observeAllSubtasks()
    val habitCheckIns: Flow<List<HabitCheckIn>> = dao.observeAllHabitCheckIns()
    val aiSnapshots: Flow<List<AiAnalysisSnapshot>> = dao.observeAiSnapshots()
    val scheduledAlerts: Flow<List<ScheduledAlert>> = dao.observeScheduledAlerts()
    val completionLogs: Flow<List<CompletionLog>> = dao.observeCompletionLogs()

    suspend fun bootstrapIfEmpty() {
        val existingCats = dao.getCategoriesOnce()
        if (existingCats.isEmpty()) {
            dao.upsertCategories(DefaultCategories.all)
        }
        // Detect if a previous AI sync was killed mid-flight (cold-start sentinel)
        val settings = preferences.getSettingsOnce()
        if (settings.aiInflightAtMillis > 0L && System.currentTimeMillis() - settings.aiInflightAtMillis > 60_000L) {
            preferences.setAiInflight(0L)
            _lastAiError.value = "上次 AI 分析在后台被中断，已保留上一份有效报告"
        }

        // Remove untouched legacy v1.0.0 seeded sample items on upgrade; never seed sample items for new users
        val legacySamples = mapOf(
            "季度产品复盘与路演终稿提交" to "重点核对核心转化率指标，并提前 30 分钟在会议室调试投屏。\n参考文档：https://develop.fanghai.xyz",
            "论文实验消融数据整理与图表精修" to "补跑最后两组基线对照实验，导出 300dpi PDF 矢量图。",
            "每日深度阅读 30 分钟" to "远离手机碎片信息，保持每天睡前专注阅读。",
            "全新一年启程纪念日" to "记录每一个值得铭记的起点。"
        )
        val existingItems = dao.getAllItemsOnce()
        val matchedLegacy = existingItems.filter { legacySamples[it.title] == it.notes }
        if (matchedLegacy.isNotEmpty()) {
            matchedLegacy.forEach { dao.hardDeleteItem(it.id) }
            dao.deleteAiSnapshotsByReason("首次启动初始化评估")
            if (dao.getActiveItemsOnce().isEmpty()) {
                dao.getPendingScheduledAlertsOnce()
                    .filter { it.sourceEnum == AlertSource.LOCAL_RULE }
                    .forEach { SmartNotificationScheduler.cancelAlarm(context, it.id) }
                dao.clearPendingAlertsBySource(AlertSource.LOCAL_RULE.name)
            }
        }

        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
    }

    suspend fun saveItemWithSubtasks(
        item: DdlItem,
        subtasks: List<SubtaskItem>,
        isNew: Boolean
    ) {
        val now = System.currentTimeMillis()
        val computedProgress = if (item.syncProgressWithSubtasks && subtasks.isNotEmpty()) {
            ((subtasks.count { it.isCompleted } * 100.0) / subtasks.size).roundToInt().coerceIn(0, 100)
        } else {
            item.progress.coerceIn(0, 100)
        }
        val completedAt = if (computedProgress >= 100 && item.modeEnum == DdlMode.DEADLINE) {
            item.completedAtMillis ?: now
        } else if (computedProgress < 100) {
            null
        } else {
            item.completedAtMillis
        }

        val finalItem = item.copy(
            progress = computedProgress,
            completedAtMillis = completedAt,
            updatedAtMillis = now
        )
        dao.upsertItem(finalItem)

        // Diff subtasks cleanly without triggering cascade delete on parent
        val existingSubs = dao.getSubtasksForDdl(finalItem.id)
        val incomingIds = subtasks.map { it.id }.toSet()
        existingSubs.filter { it.id !in incomingIds }.forEach { dao.deleteSubtaskById(it.id) }
        if (subtasks.isNotEmpty()) {
            dao.upsertSubtasks(subtasks.mapIndexed { idx, s -> s.copy(ddlId = finalItem.id, sortOrder = idx) })
        }

        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis(if (isNew) "新增 DDL「${finalItem.title}」" else "更新 DDL「${finalItem.title}」")
    }

    suspend fun updateProgress(ddlId: String, newProgress: Int) {
        val clamped = newProgress.coerceIn(0, 100)
        val item = dao.getItemById(ddlId) ?: return
        val now = System.currentTimeMillis()
        if (clamped >= 100 && item.modeEnum == DdlMode.DEADLINE && !item.isCompleted) {
            completeItem(ddlId)
            return
        }
        dao.updateItemProgress(ddlId, clamped, if (clamped >= 100) now else null, now)
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis("进度更新「${item.title}」→ $clamped%")
    }

    suspend fun toggleSubtask(subtask: SubtaskItem) {
        val updated = subtask.copy(isCompleted = !subtask.isCompleted)
        dao.upsertSubtask(updated)
        val parent = dao.getItemById(subtask.ddlId) ?: return
        if (parent.syncProgressWithSubtasks) {
            val allSubs = dao.getSubtasksForDdl(parent.id)
            if (allSubs.isNotEmpty()) {
                val pct = ((allSubs.count { it.isCompleted } * 100.0) / allSubs.size).roundToInt()
                updateProgress(parent.id, pct)
                return
            }
        }
        WidgetRefresher.refreshAll(context)
    }

    suspend fun completeItem(ddlId: String): CompletionReceipt? {
        val item = dao.getItemById(ddlId) ?: return null
        val previousProgress = item.progress.coerceIn(0, 99)
        val now = System.currentTimeMillis()
        val wasOnTime = now <= item.dueAtMillis
        val leadHours = (item.dueAtMillis - now) / 3_600_000.0
        val logId = UUID.randomUUID().toString()
        dao.upsertCompletionLog(
            CompletionLog(
                id = logId,
                ddlId = item.id,
                title = item.title,
                categoryId = item.categoryId,
                dueAtMillis = item.dueAtMillis,
                completedAtMillis = now,
                wasOnTime = wasOnTime,
                leadTimeHours = leadHours,
                mode = item.mode
            )
        )

        val next = RecurrenceEngine.nextOccurrence(item)
        val recurringAdvanced = next != null && item.modeEnum == DdlMode.DEADLINE
        if (recurringAdvanced && next != null) {
            // Advance repeating DDL to its next cycle and reset subtasks
            dao.upsertItem(next.copy(updatedAtMillis = now))
            val subs = dao.getSubtasksForDdl(item.id)
            if (subs.isNotEmpty()) {
                dao.upsertSubtasks(subs.map { it.copy(isCompleted = false) })
            }
        } else {
            dao.updateItemProgress(ddlId, 100, now, now)
        }
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis("完成 DDL「${item.title}」")
        return CompletionReceipt(
            ddlId = item.id,
            title = item.title,
            previousProgress = previousProgress,
            completionLogId = logId,
            wasRecurringAdvanced = recurringAdvanced
        )
    }

    suspend fun undoCompleteItem(ddlId: String, restoreProgress: Int, completionLogId: String?) {
        val item = dao.getItemById(ddlId) ?: return
        val clamped = restoreProgress.coerceIn(0, 99)
        val now = System.currentTimeMillis()
        dao.updateItemProgress(ddlId, clamped, null, now)
        if (!completionLogId.isNullOrBlank()) {
            dao.deleteCompletionLogById(completionLogId)
        }
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis("撤销完成「${item.title}」→ $clamped%")
    }

    suspend fun reopenItem(ddlId: String, targetProgress: Int) {
        val item = dao.getItemById(ddlId) ?: return
        val clamped = targetProgress.coerceIn(0, 99)
        val now = System.currentTimeMillis()
        dao.updateItemProgress(ddlId, clamped, null, now)
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis("恢复进行中「${item.title}」→ $clamped%")
    }

    suspend fun toggleHabitToday(ddlId: String) {
        val item = dao.getItemById(ddlId) ?: return
        val today = LocalDate.now()
        val epochDay = today.toEpochDay()
        val existing = dao.getHabitCheckInsForDdl(ddlId)
        val alreadyChecked = existing.any { it.dateEpochDay == epochDay }
        val now = System.currentTimeMillis()

        if (alreadyChecked) {
            dao.deleteHabitCheckIn(ddlId, epochDay)
        } else {
            dao.insertHabitCheckIn(
                HabitCheckIn(
                    id = UUID.randomUUID().toString(),
                    ddlId = ddlId,
                    dateEpochDay = epochDay,
                    checkedAtMillis = now
                )
            )
            dao.upsertCompletionLog(
                CompletionLog(
                    id = UUID.randomUUID().toString(),
                    ddlId = ddlId,
                    title = item.title,
                    categoryId = item.categoryId,
                    dueAtMillis = now,
                    completedAtMillis = now,
                    wasOnTime = true,
                    leadTimeHours = 0.0,
                    mode = DdlMode.HABIT.name
                )
            )
        }
        val refreshedCheckIns = dao.getHabitCheckInsForDdl(ddlId)
        val newStreak = RecurrenceEngine.calculateHabitStreak(refreshedCheckIns, today)
        dao.updateItem(item.copy(habitStreak = newStreak, updatedAtMillis = now))
        WidgetRefresher.refreshAll(context)
    }

    suspend fun togglePin(ddlId: String) {
        val item = dao.getItemById(ddlId) ?: return
        dao.updateItem(item.copy(isPinned = !item.isPinned, updatedAtMillis = System.currentTimeMillis()))
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
    }

    suspend fun toggleStar(ddlId: String) {
        val item = dao.getItemById(ddlId) ?: return
        dao.updateItem(item.copy(isStarred = !item.isStarred, updatedAtMillis = System.currentTimeMillis()))
        WidgetRefresher.refreshAll(context)
    }

    suspend fun archiveItems(ids: Collection<String>, archived: Boolean = true) {
        val now = System.currentTimeMillis()
        ids.forEach { dao.setArchived(it, archived, now) }
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
    }

    suspend fun softDeleteItems(ids: Collection<String>) {
        val now = System.currentTimeMillis()
        ids.forEach { dao.softDeleteItem(it, now) }
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        scheduleDebouncedAiAnalysis("移除 ${ids.size} 项任务")
    }

    suspend fun restoreItem(id: String) {
        dao.restoreItem(id, System.currentTimeMillis())
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
    }

    suspend fun hardDeleteItem(id: String) {
        dao.hardDeleteItem(id)
    }

    suspend fun emptyTrash() {
        dao.emptyTrash()
    }

    suspend fun upsertCategory(category: DdlCategory) {
        dao.upsertCategory(category)
    }

    suspend fun saveQuickImportDrafts(drafts: List<QuickImportDraft>): Int {
        val now = System.currentTimeMillis()
        var savedCount = 0
        drafts.filter { it.selected && it.title.isNotBlank() }.forEach { draft ->
            val dueMillis = runCatching { OffsetDateTime.parse(draft.dueAtIso).toInstant().toEpochMilli() }
                .getOrElse { now + 24 * 3_600_000L }
            val startMillis = draft.startAtIso?.let {
                runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
            } ?: minOf(now, dueMillis - 3_600_000L)
            val id = UUID.randomUUID().toString()
            val item = DdlItem(
                id = id,
                title = draft.title.trim(),
                notes = draft.notes.trim(),
                categoryId = draft.categoryId.ifBlank { "other" },
                mode = runCatching { DdlMode.valueOf(draft.mode).name }.getOrDefault(DdlMode.DEADLINE.name),
                startAtMillis = startMillis,
                dueAtMillis = dueMillis,
                importance = draft.importance.coerceIn(1, 5),
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertItem(item)
            if (draft.subtasks.isNotEmpty()) {
                dao.upsertSubtasks(
                    draft.subtasks.mapIndexed { idx, t ->
                        SubtaskItem(
                            id = UUID.randomUUID().toString(),
                            ddlId = id,
                            title = t.trim(),
                            sortOrder = idx,
                            createdAtMillis = now
                        )
                    }
                )
            }
            savedCount++
        }
        if (savedCount > 0) {
            refreshPinnedOngoingNotification()
            WidgetRefresher.refreshAll(context)
            scheduleDebouncedAiAnalysis("AI 批量导入 $savedCount 项 DDL")
        }
        return savedCount
    }

    suspend fun parseQuickImport(text: String, images: List<LlmImageAttachment>): Result<List<QuickImportDraft>> {
        val settings = preferences.getSettingsOnce()
        val profile = settings.activeAiProfile
        val key = profile?.let { SecureKeyStore.decrypt(it.encryptedApiKey) }.orEmpty()
        return DdlAiAnalyzer.parseQuickImport(profile, key, text, images)
    }

    fun scheduleDebouncedAiAnalysis(reason: String) {
        scope.launch {
            val settings = preferences.getSettingsOnce()
            if (!settings.autoAnalyzeOnChange) return@launch
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(settings.autoAnalyzeDebounceSec.coerceIn(3, 60) * 1000L)
                runAiAnalysis(triggerReason = reason)
            }
        }
    }

    suspend fun runAiAnalysis(triggerReason: String): AnalysisOutcome = aiMutex.withLock {
        _isAnalyzing.value = true
        _lastAiError.value = null
        val now = System.currentTimeMillis()
        preferences.setAiInflight(now)
        try {
            val settings = preferences.getSettingsOnce()
            val profile = settings.activeAiProfile
            val decryptedKey = profile?.let { SecureKeyStore.decrypt(it.encryptedApiKey) }.orEmpty()
            val items = dao.getActiveItemsOnce()
            val allSubs = dao.getAllSubtasksOnce().groupBy { it.ddlId }
            val catMap = dao.getCategoriesOnce().associateBy { it.id }
            val recentLogs = dao.getAllCompletionLogsOnce().take(30)

            val outcome = DdlAiAnalyzer.analyzeWorkspace(
                profile = profile,
                decryptedApiKey = decryptedKey,
                activeItems = items,
                subtasksByDdl = allSubs,
                categoriesById = catMap,
                recentLogs = recentLogs,
                persona = settings.aiPersona,
                quietHours = settings.quietHours,
                triggerReason = triggerReason,
                nowMillis = now
            )

            dao.upsertAiSnapshot(outcome.snapshot)
            _lastAiError.value = outcome.errorMessage

            // Sync per-task AI risks into ddl_items
            val risks = runCatching {
                json.decodeFromString<List<AiTaskRisk>>(outcome.snapshot.taskRisksJson)
            }.getOrDefault(emptyList())
            risks.forEach { risk ->
                dao.updateAiRisk(risk.ddlId, risk.riskLevel, risk.comment)
            }

            // Sync autonomous notification schedule
            val directives = runCatching {
                json.decodeFromString<List<AiNotificationDirective>>(outcome.snapshot.notificationPlanJson)
            }.getOrDefault(emptyList())
            val source = if (outcome.snapshot.isOfflineFallback) AlertSource.LOCAL_RULE else AlertSource.AI
            applyAutonomousNotifications(directives, source, settings.quietHours, now)

            refreshPinnedOngoingNotification()
            WidgetRefresher.refreshAll(context)
            outcome
        } finally {
            preferences.setAiInflight(0L)
            _isAnalyzing.value = false
        }
    }

    private suspend fun applyAutonomousNotifications(
        directives: List<AiNotificationDirective>,
        source: AlertSource,
        quietHours: com.ddl.app.data.model.QuietHoursConfig,
        nowMillis: Long
    ) {
        // Cancel stale pending alarms from AI / LOCAL_RULE before writing the new schedule
        val existingPending = dao.getPendingScheduledAlertsOnce()
        existingPending.filter { it.sourceEnum != AlertSource.USER_CUSTOM }.forEach { old ->
            SmartNotificationScheduler.cancelAlarm(context, old.id)
        }
        dao.clearPendingAlertsBySource(AlertSource.AI.name)
        dao.clearPendingAlertsBySource(AlertSource.LOCAL_RULE.name)

        val newAlerts = SmartNotificationScheduler.convertDirectivesToAlerts(
            directives = directives,
            source = source,
            quietHours = quietHours,
            nowMillis = nowMillis,
            zone = ZoneId.systemDefault()
        )
        if (newAlerts.isNotEmpty()) {
            dao.upsertAlerts(newAlerts)
            newAlerts.forEach { SmartNotificationScheduler.scheduleAlarm(context, it) }
        }
    }

    suspend fun cancelScheduledAlert(alertId: String) {
        SmartNotificationScheduler.cancelAlarm(context, alertId)
        dao.updateAlertStatus(alertId, AlertStatus.CANCELLED.name)
    }

    suspend fun testFireAlertNow(alert: ScheduledAlert) {
        NotificationChannels.postAlert(context, alert)
    }

    suspend fun rescheduleAllPendingAlerts() {
        dao.getPendingScheduledAlertsOnce().forEach { alert ->
            if (alert.triggerAtMillis > System.currentTimeMillis()) {
                SmartNotificationScheduler.scheduleAlarm(context, alert)
            }
        }
    }

    suspend fun refreshPinnedOngoingNotification() {
        val settings = preferences.getSettingsOnce()
        val active = dao.getActiveItemsOnce().filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
        val focus = active.firstOrNull { it.isPinned }
            ?: active.minByOrNull { it.dueAtMillis }
        NotificationChannels.updatePinnedOngoingCountdown(context, focus, settings.pinnedOngoingEnabled)
    }

    // Backup / Restore / ICS
    suspend fun buildBackupBundle(): DdlBackupBundle {
        return DdlBackupBundle(
            exportedAtMillis = System.currentTimeMillis(),
            categories = dao.getCategoriesOnce(),
            items = dao.getAllItemsOnce(),
            subtasks = dao.getAllSubtasksOnce(),
            habitCheckIns = dao.getAllHabitCheckInsOnce(),
            completionLogs = dao.getAllCompletionLogsOnce(),
            aiSnapshots = dao.getAllAiSnapshotsOnce()
        )
    }

    suspend fun restoreBackupBundle(bundle: DdlBackupBundle): Int {
        if (bundle.categories.isNotEmpty()) dao.upsertCategories(bundle.categories)
        if (bundle.items.isNotEmpty()) dao.upsertItems(bundle.items)
        if (bundle.subtasks.isNotEmpty()) dao.upsertSubtasks(bundle.subtasks)
        if (bundle.habitCheckIns.isNotEmpty()) dao.insertHabitCheckIns(bundle.habitCheckIns)
        if (bundle.completionLogs.isNotEmpty()) dao.upsertCompletionLogs(bundle.completionLogs)
        if (bundle.aiSnapshots.isNotEmpty()) dao.upsertAiSnapshots(bundle.aiSnapshots)
        refreshPinnedOngoingNotification()
        WidgetRefresher.refreshAll(context)
        return bundle.items.size
    }

    suspend fun exportIcsString(): String {
        return BackupAndSyncEngine.exportToIcs(dao.getActiveItemsOnce())
    }

    suspend fun importIcsString(rawIcs: String): Int {
        val imported = BackupAndSyncEngine.importFromIcs(rawIcs)
        if (imported.isNotEmpty()) {
            dao.upsertItems(imported)
            WidgetRefresher.refreshAll(context)
            scheduleDebouncedAiAnalysis("ICS 导入 ${imported.size} 项任务")
        }
        return imported.size
    }
}
