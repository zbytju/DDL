package com.ddl.app.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ddl.app.DdlApplication
import com.ddl.app.ai.LlmClient
import com.ddl.app.ai.LlmImageAttachment
import com.ddl.app.data.crypto.SecureKeyStore
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.CompletionLog
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.QuickImportDraft
import com.ddl.app.data.model.QuietHoursConfig
import com.ddl.app.data.model.ScheduledAlert
import com.ddl.app.data.model.SubtaskItem
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.data.model.WebDavConfig
import com.ddl.app.data.prefs.AppSettingsState
import com.ddl.app.domain.BackupAndSyncEngine
import com.ddl.app.domain.PosterGenerator
import com.ddl.app.notification.DailyAiWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

enum class HomeViewMode(val label: String) {
    LIST("列表"),
    CALENDAR("日历"),
    MATRIX("四象限"),
    TIMELINE("热力轴")
}

enum class SortOrder(val label: String) {
    URGENCY("按紧迫度"),
    DUE_ASC("按截止最近"),
    IMPORTANCE_DESC("按重要度"),
    PROGRESS_ASC("按进度最低")
}

data class SnackbarNotice(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

class DdlViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DdlApplication
    val repository = app.repository
    val preferences = app.preferences

    val settings: StateFlow<AppSettingsState> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettingsState())

    val categories: StateFlow<List<DdlCategory>> = repository.categories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeItems: StateFlow<List<DdlItem>> = repository.activeItems
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val archivedItems: StateFlow<List<DdlItem>> = repository.archivedItems
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trashItems: StateFlow<List<DdlItem>> = repository.trashItems
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allSubtasks: StateFlow<List<SubtaskItem>> = repository.subtasks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allHabitCheckIns: StateFlow<List<HabitCheckIn>> = repository.habitCheckIns
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val aiSnapshots: StateFlow<List<AiAnalysisSnapshot>> = repository.aiSnapshots
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val scheduledAlerts: StateFlow<List<ScheduledAlert>> = repository.scheduledAlerts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val completionLogs: StateFlow<List<CompletionLog>> = repository.completionLogs
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val isAnalyzing: StateFlow<Boolean> = repository.isAnalyzing
    val lastAiError: StateFlow<String?> = repository.lastAiError

    // Live 1-second clock ticker for second-accurate countdowns
    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    // Home UI filters
    private val _homeViewMode = MutableStateFlow(HomeViewMode.LIST)
    val homeViewMode: StateFlow<HomeViewMode> = _homeViewMode.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.URGENCY)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _modeFilter = MutableStateFlow<DdlMode?>(null)
    val modeFilter: StateFlow<DdlMode?> = _modeFilter.asStateFlow()

    private val _categoryFilter = MutableStateFlow<String?>(null)
    val categoryFilter: StateFlow<String?> = _categoryFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Multi-select batch mode
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    // Celebration confetti trigger
    private val _confettiCounter = MutableStateFlow(0)
    val confettiCounter: StateFlow<Int> = _confettiCounter.asStateFlow()

    // Quick Import state
    private val _importParsing = MutableStateFlow(false)
    val importParsing: StateFlow<Boolean> = _importParsing.asStateFlow()

    private val _importDrafts = MutableStateFlow<List<QuickImportDraft>>(emptyList())
    val importDrafts: StateFlow<List<QuickImportDraft>> = _importDrafts.asStateFlow()

    // Messages
    private val _snackbarNotice = MutableSharedFlow<SnackbarNotice>(extraBufferCapacity = 8)
    val snackbarNotice: SharedFlow<SnackbarNotice> = _snackbarNotice.asSharedFlow()

    init {
        viewModelScope.launch {
            while (true) {
                _nowMillis.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    fun emitMessage(msg: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        _snackbarNotice.tryEmit(SnackbarNotice(msg, actionLabel, onAction))
    }

    fun setHomeViewMode(mode: HomeViewMode) { _homeViewMode.value = mode }
    fun setSortOrder(order: SortOrder) { _sortOrder.value = order }
    fun setModeFilter(mode: DdlMode?) { _modeFilter.value = mode }
    fun setCategoryFilter(catId: String?) { _categoryFilter.value = catId }
    fun setSearchQuery(q: String) { _searchQuery.value = q }

    fun toggleSelect(id: String) {
        _selectedIds.value = _selectedIds.value.toMutableSet().apply {
            if (!add(id)) remove(id)
        }
    }

    fun clearSelection() { _selectedIds.value = emptySet() }

    fun saveItem(item: DdlItem, subtasks: List<SubtaskItem>, isNew: Boolean) {
        viewModelScope.launch {
            repository.saveItemWithSubtasks(item, subtasks, isNew)
            emitMessage(if (isNew) "已创建「${item.title}」" else "已保存修改")
        }
    }

    fun updateProgress(ddlId: String, progress: Int, showFeedback: Boolean = false) {
        viewModelScope.launch {
            val clamped = progress.coerceIn(0, 100)
            if (clamped >= 100) _confettiCounter.value += 1
            repository.updateProgress(ddlId, clamped)
            if (showFeedback) {
                emitMessage("进度已更新为 $clamped%")
            }
        }
    }

    fun toggleSubtask(subtask: SubtaskItem) {
        viewModelScope.launch { repository.toggleSubtask(subtask) }
    }

    fun completeItem(ddlId: String) {
        viewModelScope.launch {
            val receipt = repository.completeItem(ddlId) ?: return@launch
            _confettiCounter.value += 1
            if (receipt.wasRecurringAdvanced) {
                emitMessage("已完成本周期「${receipt.title}」，已推进至下一周期")
            } else {
                emitMessage(
                    msg = "已将「${receipt.title}」标为 100% 完成",
                    actionLabel = "撤销",
                    onAction = {
                        undoCompleteItem(receipt.ddlId, receipt.previousProgress, receipt.completionLogId)
                    }
                )
            }
        }
    }

    fun undoCompleteItem(ddlId: String, restoreProgress: Int, completionLogId: String?) {
        viewModelScope.launch {
            repository.undoCompleteItem(ddlId, restoreProgress, completionLogId)
            emitMessage("已撤销完成，进度恢复为 $restoreProgress%")
        }
    }

    fun reopenItem(ddlId: String, targetProgress: Int) {
        viewModelScope.launch {
            val clamped = targetProgress.coerceIn(0, 99)
            repository.reopenItem(ddlId, clamped)
            emitMessage("已恢复为进行中（进度 $clamped%）")
        }
    }

    fun toggleHabitToday(ddlId: String) {
        viewModelScope.launch {
            repository.toggleHabitToday(ddlId)
        }
    }

    fun togglePin(ddlId: String) {
        viewModelScope.launch { repository.togglePin(ddlId) }
    }

    fun toggleStar(ddlId: String) {
        viewModelScope.launch { repository.toggleStar(ddlId) }
    }

    fun batchCompleteSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            _confettiCounter.value += 1
            ids.forEach { repository.completeItem(it) }
            clearSelection()
            emitMessage("已批量完成 ${ids.size} 项任务")
        }
    }

    fun batchArchiveSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.archiveItems(ids, true)
            clearSelection()
            emitMessage("已归档 ${ids.size} 项任务")
        }
    }

    fun batchDeleteSelected() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.softDeleteItems(ids)
            clearSelection()
            emitMessage("已移入回收站")
        }
    }

    fun softDeleteItem(id: String) {
        viewModelScope.launch {
            repository.softDeleteItems(listOf(id))
            emitMessage("已移入回收站，可在洞察页恢复")
        }
    }

    fun archiveItem(id: String, archived: Boolean) {
        viewModelScope.launch {
            repository.archiveItems(listOf(id), archived)
            emitMessage(if (archived) "已归档" else "已取消归档")
        }
    }

    fun restoreItem(id: String) {
        viewModelScope.launch {
            repository.restoreItem(id)
            emitMessage("已恢复到主列表")
        }
    }

    fun hardDeleteItem(id: String) {
        viewModelScope.launch {
            repository.hardDeleteItem(id)
            emitMessage("已彻底删除")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
            emitMessage("回收站已清空")
        }
    }

    fun addCategory(name: String, colorHex: Long) {
        viewModelScope.launch {
            val cat = DdlCategory(
                id = "cat_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                colorHex = colorHex,
                sortOrder = categories.value.size
            )
            repository.upsertCategory(cat)
            emitMessage("已添加分类「${cat.name}」")
        }
    }

    // AI Operations
    fun triggerManualAiAnalysis() {
        viewModelScope.launch {
            val outcome = repository.runAiAnalysis("用户手动深度分析")
            if (outcome.errorMessage != null) {
                emitMessage(outcome.errorMessage)
            } else {
                emitMessage("AI 深度研判与通知排期已更新")
            }
        }
    }

    fun cancelAlert(alertId: String) {
        viewModelScope.launch {
            repository.cancelScheduledAlert(alertId)
            emitMessage("已取消该条定时提醒")
        }
    }

    fun testFireAlert(alert: ScheduledAlert) {
        viewModelScope.launch {
            repository.testFireAlertNow(alert)
            emitMessage("已发送测试通知到系统通知栏")
        }
    }

    fun parseQuickImportInput(text: String, imageUris: List<Uri>) {
        viewModelScope.launch {
            _importParsing.value = true
            try {
                val attachments = withContext(Dispatchers.IO) {
                    imageUris.mapNotNull { uri -> encodeUriToBase64Attachment(uri) }
                }
                val result = repository.parseQuickImport(text, attachments)
                result.fold(
                    onSuccess = { drafts ->
                        _importDrafts.value = drafts
                        emitMessage("识别完成：共提取 ${drafts.size} 条 DDL 草稿")
                    },
                    onFailure = { err ->
                        emitMessage("识别失败：${err.message}")
                    }
                )
            } finally {
                _importParsing.value = false
            }
        }
    }

    fun updateImportDraft(index: Int, updated: QuickImportDraft) {
        val list = _importDrafts.value.toMutableList()
        if (index in list.indices) {
            list[index] = updated
            _importDrafts.value = list
        }
    }

    fun clearImportDrafts() {
        _importDrafts.value = emptyList()
    }

    fun commitImportDrafts(onDone: () -> Unit) {
        viewModelScope.launch {
            val count = repository.saveQuickImportDrafts(_importDrafts.value)
            _importDrafts.value = emptyList()
            emitMessage("已批量导入 $count 项 DDL")
            onDone()
        }
    }

    private fun encodeUriToBase64Attachment(uri: Uri): LlmImageAttachment? {
        return runCatching {
            val cr = app.contentResolver
            val rawBytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            val maxDim = 1280
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            bmp.recycle()
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            LlmImageAttachment(mimeType = "image/jpeg", base64Data = b64)
        }.getOrNull()
    }

    // Settings updates
    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { preferences.setThemePreference(theme) }
    }

    fun setAiPersona(persona: AiPersona) {
        viewModelScope.launch {
            preferences.setAiPersona(persona)
            emitMessage("AI 人设已切换为「${persona.label}」")
        }
    }

    fun saveAiProfile(profile: AiProviderProfile, rawApiKeyInput: String?) {
        viewModelScope.launch {
            val encrypted = if (!rawApiKeyInput.isNullOrBlank()) {
                SecureKeyStore.encrypt(rawApiKeyInput.trim())
            } else {
                profile.encryptedApiKey
            }
            val updated = profile.copy(encryptedApiKey = encrypted)
            val current = settings.value.aiProfiles.toMutableList()
            val idx = current.indexOfFirst { it.id == updated.id }
            val shouldBeActive = updated.isActive || current.isEmpty()
            val normalizedList = current.map {
                if (shouldBeActive) it.copy(isActive = false) else it
            }.toMutableList()
            if (idx >= 0) {
                normalizedList[idx] = updated.copy(isActive = shouldBeActive)
            } else {
                normalizedList.add(updated.copy(isActive = shouldBeActive))
            }
            preferences.saveAiProfiles(normalizedList)
            emitMessage("模型方案「${updated.label}」已加密保存")
        }
    }

    fun activateAiProfile(profileId: String) {
        viewModelScope.launch {
            val updated = settings.value.aiProfiles.map { it.copy(isActive = it.id == profileId) }
            preferences.saveAiProfiles(updated)
            emitMessage("已切换当前激活模型方案")
        }
    }

    fun deleteAiProfile(profileId: String) {
        viewModelScope.launch {
            val remaining = settings.value.aiProfiles.filterNot { it.id == profileId }.toMutableList()
            if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
                remaining[0] = remaining[0].copy(isActive = true)
            }
            preferences.saveAiProfiles(remaining)
            emitMessage("已删除模型方案")
        }
    }

    fun testAiProfile(profile: AiProviderProfile, rawApiKeyOverride: String?, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val key = rawApiKeyOverride?.takeIf { it.isNotBlank() }
                ?: SecureKeyStore.decrypt(profile.encryptedApiKey)
            if (key.isBlank()) {
                onResult("请先填写 API Key")
                return@launch
            }
            val res = LlmClient.testConnection(profile, key)
            res.fold(
                onSuccess = {
                    onResult("连接成功 · ${it.latencyMs}ms · 模型 ${it.modelUsed}")
                },
                onFailure = {
                    onResult("连接失败：${it.message}")
                }
            )
        }
    }

    fun updateDailyAnalysis(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            preferences.setDailyAnalysis(enabled, hour, minute)
            DailyAiWorker.schedule(app, enabled, hour, minute)
            emitMessage(if (enabled) "每日定时巡检已设为 %02d:%02d".format(hour, minute) else "已关闭每日定时巡检")
        }
    }

    fun updateAutoAnalyzeOnChange(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoAnalyzeOnChange(enabled) }
    }

    fun updateQuietHours(config: QuietHoursConfig) {
        viewModelScope.launch { preferences.setQuietHours(config) }
    }

    fun updateBiometricLock(enabled: Boolean) {
        viewModelScope.launch { preferences.setBiometricLock(enabled) }
    }

    fun updatePinnedOngoing(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setPinnedOngoingEnabled(enabled)
            repository.refreshPinnedOngoingNotification()
        }
    }

    fun saveWebDavConfig(url: String, username: String, rawPassword: String?) {
        viewModelScope.launch {
            val prev = settings.value.webDavConfig
            val enc = if (!rawPassword.isNullOrBlank()) SecureKeyStore.encrypt(rawPassword) else prev.encryptedPassword
            preferences.setWebDavConfig(prev.copy(url = url.trim(), username = username.trim(), encryptedPassword = enc))
            emitMessage("WebDAV 配置已保存")
        }
    }

    fun syncWebDavUpload() {
        viewModelScope.launch {
            val cfg = settings.value.webDavConfig
            if (cfg.url.isBlank()) {
                emitMessage("请先填写 WebDAV 地址")
                return@launch
            }
            val bundle = repository.buildBackupBundle()
            val payload = BackupAndSyncEngine.encodeBackupJson(bundle)
            val pass = SecureKeyStore.decrypt(cfg.encryptedPassword)
            val res = BackupAndSyncEngine.uploadToWebDav(cfg.url, cfg.username, pass, payload)
            res.fold(
                onSuccess = {
                    preferences.setWebDavConfig(cfg.copy(lastSyncMillis = System.currentTimeMillis()))
                    emitMessage(it)
                },
                onFailure = { emitMessage(it.message ?: "上传失败") }
            )
        }
    }

    fun syncWebDavDownload() {
        viewModelScope.launch {
            val cfg = settings.value.webDavConfig
            if (cfg.url.isBlank()) {
                emitMessage("请先填写 WebDAV 地址")
                return@launch
            }
            val pass = SecureKeyStore.decrypt(cfg.encryptedPassword)
            val res = BackupAndSyncEngine.downloadFromWebDav(cfg.url, cfg.username, pass)
            res.fold(
                onSuccess = { bundle ->
                    val count = repository.restoreBackupBundle(bundle)
                    preferences.setWebDavConfig(cfg.copy(lastSyncMillis = System.currentTimeMillis()))
                    emitMessage("已从 WebDAV 恢复 $count 条记录")
                },
                onFailure = { emitMessage(it.message ?: "拉取失败") }
            )
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val bundle = repository.buildBackupBundle()
                val text = BackupAndSyncEngine.encodeBackupJson(bundle)
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.fold(
                onSuccess = { emitMessage("JSON 完整备份已导出（不含 API 密钥）") },
                onFailure = { emitMessage("导出失败：${it.message}") }
            )
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("无法读取备份文件")
                }
                val bundle = BackupAndSyncEngine.decodeBackupJson(text)
                repository.restoreBackupBundle(bundle)
            }.fold(
                onSuccess = { emitMessage("已无损导入 $it 条 DDL 记录") },
                onFailure = { emitMessage("导入失败：${it.message}") }
            )
        }
    }

    fun exportIcsToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val ics = repository.exportIcsString()
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(ics.toByteArray(Charsets.UTF_8)) }
                }
            }.fold(
                onSuccess = { emitMessage(".ics 日历文件已导出") },
                onFailure = { emitMessage("导出 .ics 失败：${it.message}") }
            )
        }
    }

    fun importIcsFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("无法读取 .ics 文件")
                }
                repository.importIcsString(raw)
            }.fold(
                onSuccess = { emitMessage("已从 .ics 导入 $it 项日程") },
                onFailure = { emitMessage("导入 .ics 失败：${it.message}") }
            )
        }
    }

    fun syncItemToSystemCalendar(item: DdlItem) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                BackupAndSyncEngine.syncItemToAndroidCalendar(app, item)
            }
            res.fold(
                onSuccess = { emitMessage("已写入系统日历（事件 #$it）") },
                onFailure = { emitMessage("同步系统日历失败：${it.message}") }
            )
        }
    }

    fun sharePosterForItem(item: DdlItem) {
        viewModelScope.launch {
            runCatching {
                val cat = categories.value.firstOrNull { it.id == item.categoryId }
                val quote = aiSnapshots.value.firstOrNull()?.headline
                val file = withContext(Dispatchers.IO) {
                    PosterGenerator.generateSharePoster(app, item, cat, System.currentTimeMillis(), quote)
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "DDL · ${item.title}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(Intent.createChooser(shareIntent, "分享倒计时杂志海报").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                emitMessage("生成海报失败：${it.message}")
            }
        }
    }
}
