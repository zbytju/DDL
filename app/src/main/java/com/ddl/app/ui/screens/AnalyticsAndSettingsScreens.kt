package com.ddl.app.ui.screens

import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ddl.app.data.model.AiProviderProfile
import com.ddl.app.data.model.AiProviderType
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.data.model.ThinkingLevel
import com.ddl.app.notification.NotificationChannels
import com.ddl.app.notification.SmartNotificationScheduler
import com.ddl.app.ui.DdlViewModel
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.theme.LocalDdlColors
import com.ddl.app.widget.AiPressureWidgetProvider
import com.ddl.app.widget.FocusHeroWidgetProvider
import com.ddl.app.widget.PanoramicWallWidgetProvider
import com.ddl.app.widget.UrgentListWidgetProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(viewModel: DdlViewModel) {
    val colors = LocalDdlColors.current
    val activeItems by viewModel.activeItems.collectAsState()
    val archivedItems by viewModel.archivedItems.collectAsState()
    val trashItems by viewModel.trashItems.collectAsState()
    val logs by viewModel.completionLogs.collectAsState()
    val snapshots by viewModel.aiSnapshots.collectAsState()
    val categories by viewModel.categories.collectAsState()

    val onTimeRate = remember(logs) {
        if (logs.isEmpty()) 100 else (logs.count { it.wasOnTime } * 100.0 / logs.size).roundToInt()
    }
    val avgLeadHours = remember(logs) {
        val ddlLogs = logs.filter { it.mode == DdlMode.DEADLINE.name }
        if (ddlLogs.isEmpty()) 0.0 else ddlLogs.map { it.leadTimeHours }.average()
    }
    val bestHabitStreak = remember(activeItems) {
        activeItems.filter { it.modeEnum == DdlMode.HABIT }.maxOfOrNull { it.habitStreak } ?: 0
    }
    val procrastinationIndex = remember(logs) {
        val ddlLogs = logs.filter { it.mode == DdlMode.DEADLINE.name }
        if (ddlLogs.isEmpty()) 0 else {
            val lastMinuteCount = ddlLogs.count { it.leadTimeHours < 3.0 }
            (lastMinuteCount * 100.0 / ddlLogs.size).roundToInt()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "an_header") {
            Column {
                Text("洞察与复盘", style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)
                Text("量化你的守约节律、拖延习惯与压力走势", style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
            }
        }

        // KPI Grid
        item(key = "an_kpi") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGlassTile("按时完成率", "$onTimeRate%", "累计 ${logs.size} 项交付", colors.calmStart, Modifier.weight(1f))
                    KpiGlassTile("拖延压线指数", "$procrastinationIndex%", "距截止 <3h 交付占比", colors.cautionStart, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiGlassTile("平均提前量", "${"%.1f".format(avgLeadHours)}h", "越早完成越从容", colors.calmEnd, Modifier.weight(1f))
                    KpiGlassTile("最长习惯连击", "${bestHabitStreak}天", "活跃任务 ${activeItems.size} 项", colors.criticalEnd, Modifier.weight(1f))
                }
            }
        }

        // 12-Week Completion Heatmap
        item(key = "an_heatmap") {
            val zone = ZoneId.systemDefault()
            val countsByEpochDay = remember(logs) {
                logs.groupingBy { Instant.ofEpochMilli(it.completedAtMillis).atZone(zone).toLocalDate().toEpochDay() }
                    .eachCount()
            }
            val today = remember { LocalDate.now() }

            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, elevated = true) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("近 12 周交付热力图", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    Canvas(modifier = Modifier.fillMaxWidth().height(112.dp)) {
                        val cols = 12
                        val rows = 7
                        val gap = 5.dp.toPx()
                        val cellW = (size.width - gap * (cols - 1)) / cols
                        val cellH = (size.height - gap * (rows - 1)) / rows
                        val cellSize = minOf(cellW, cellH)
                        val startOffsetX = (size.width - (cellSize * cols + gap * (cols - 1))) / 2f

                        for (c in 0 until cols) {
                            for (r in 0 until rows) {
                                val daysAgo = ((cols - 1 - c) * 7 + (rows - 1 - r)).toLong()
                                val epoch = today.minusDays(daysAgo).toEpochDay()
                                val cnt = countsByEpochDay[epoch] ?: 0
                                val cellColor = when {
                                    cnt >= 4 -> colors.calmStart
                                    cnt >= 2 -> colors.calmStart.copy(alpha = 0.65f)
                                    cnt == 1 -> colors.calmStart.copy(alpha = 0.34f)
                                    else -> colors.trackSubtle
                                }
                                drawRoundRect(
                                    color = cellColor,
                                    topLeft = Offset(startOffsetX + c * (cellSize + gap), r * (cellSize + gap)),
                                    size = Size(cellSize, cellSize),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }
        }

        // AI Pressure Curve
        item(key = "an_curve") {
            val points = remember(snapshots) {
                snapshots.take(14).reversed().map { it.pressureScore }
            }
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("AI 压力指数变化曲线", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                        Text("近 ${points.size} 次研判", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                    }
                    if (points.size < 2) {
                        Text("随着每日分析与进度更新累积，这里将呈现你的压力趋势平滑曲线。", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
                    } else {
                        Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                            val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                            val path = Path()
                            points.forEachIndexed { idx, score ->
                                val x = idx * stepX
                                val y = size.height - (score.coerceIn(0, 100) / 100f) * (size.height - 16.dp.toPx()) - 8.dp.toPx()
                                if (idx == 0) path.moveTo(x, y) else {
                                    val prevX = (idx - 1) * stepX
                                    val prevY = size.height - (points[idx - 1].coerceIn(0, 100) / 100f) * (size.height - 16.dp.toPx()) - 8.dp.toPx()
                                    val midX = (prevX + x) / 2f
                                    path.cubicTo(midX, prevY, midX, y, x, y)
                                }
                            }
                            drawPath(
                                path = path,
                                brush = Brush.horizontalGradient(listOf(colors.calmStart, colors.cautionStart, colors.criticalEnd)),
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }

        // Category Workload Breakdown
        item(key = "an_cats") {
            val total = activeItems.size.coerceAtLeast(1)
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("分类任务分布", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    if (activeItems.isEmpty()) {
                        Text(
                            "暂无活跃任务，点击首页右下角 + 添加你的第一条 DDL 后将自动统计分布。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkMuted
                        )
                    } else {
                        categories.forEach { cat ->
                            val count = activeItems.count { it.categoryId == cat.id }
                            if (count > 0) {
                                val ratio = count.toFloat() / total.toFloat()
                                val c = Color(cat.colorHex)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cat.name, style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                                        Text("$count 项 (${(ratio * 100).roundToInt()}%)", style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(colors.trackSubtle)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio.coerceIn(0.05f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(c)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Archive Manager
        if (archivedItems.isNotEmpty()) {
            item(key = "an_arch_header") {
                Text("已归档事项 (${archivedItems.size})", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            }
            items(archivedItems, key = { "arch_${it.id}" }) { item ->
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            Text("完成进度 ${item.progress}%", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                        IconButton(onClick = { viewModel.archiveItem(item.id, false) }) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = "移回主页", tint = colors.calmStart)
                        }
                    }
                }
            }
        }

        // Recycle Bin
        if (trashItems.isNotEmpty()) {
            item(key = "an_trash_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("回收站 (${trashItems.size})", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    TextButton(onClick = { viewModel.emptyTrash() }) {
                        Text("清空回收站", color = colors.criticalStart)
                    }
                }
            }
            items(trashItems, key = { "trash_${it.id}" }) { item ->
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.inkSecondary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.restoreItem(item.id) }) {
                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "恢复", tint = colors.calmStart)
                        }
                        IconButton(onClick = { viewModel.hardDeleteItem(item.id) }) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = "彻底删除", tint = colors.criticalStart)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiGlassTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    FrostedGlassCard(modifier = modifier, cornerRadius = 22.dp) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
            Text(value, style = MaterialTheme.typography.displayMedium, color = accent)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
        }
    }
}

@Composable
fun SettingsScreen(viewModel: DdlViewModel) {
    val colors = LocalDdlColors.current
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()

    var editingProfile by remember { mutableStateOf<AiProviderProfile?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }

    var webDavUrl by remember(settings.webDavConfig.url) { mutableStateOf(settings.webDavConfig.url) }
    var webDavUser by remember(settings.webDavConfig.username) { mutableStateOf(settings.webDavConfig.username) }
    var webDavPass by remember { mutableStateOf("") }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportBackupToUri(it) } }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBackupFromUri(it) } }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri -> uri?.let { viewModel.exportIcsToUri(it) } }

    val importIcsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importIcsFromUri(it) } }

    val hasNotifPerm = NotificationChannels.hasNotificationPermission(context)
    val hasExactAlarm = SmartNotificationScheduler.canScheduleExactAlarms(context)

    fun requestPinWidget(cls: Class<*>) {
        val awm = AppWidgetManager.getInstance(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && awm.isRequestPinAppWidgetSupported) {
            awm.requestPinAppWidget(ComponentName(context, cls), null, null)
            viewModel.emitMessage("已请求系统添加桌面小组件")
        } else {
            viewModel.emitMessage("请在手机桌面长按空白处 → 添加小组件 → 选择 DDL")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "set_header") {
            Column {
                Text("设置与模型工坊", style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)
                Text("所有 API Key 均通过 Android Keystore AES-256-GCM 硬件加密存储", style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
            }
        }

        // Section 1: Multi-Provider LLM Studio
        item(key = "set_llm") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, elevated = true) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("大模型 API 方案库", style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
                            Text("支持 DeepSeek / OpenAI 兼容 / Gemini / Claude 及思考等级", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.calmStart.copy(alpha = if (colors.isDark) 0.24f else 0.14f))
                                .border(1.dp, colors.calmStart.copy(alpha = 0.55f), RoundedCornerShape(50))
                                .clickable {
                                    editingProfile = null
                                    showProfileDialog = true
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "新增方案",
                                tint = if (colors.isDark) colors.calmEnd else colors.calmStart,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "添加",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (colors.isDark) colors.calmEnd else colors.calmStart
                            )
                        }
                    }

                    if (settings.aiProfiles.isEmpty()) {
                        Text(
                            "尚未配置大模型 API，当前运行在本地规则保底模式。添加你的 DeepSeek / Gemini / Claude / OpenAI 兼容接口即可解锁智能评估与自主通知调度。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary
                        )
                        Button(
                            onClick = {
                                editingProfile = null
                                showProfileDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.inkPrimary)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                tint = if (colors.isDark) Color(0xFF090C12) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "添加大模型 API 方案",
                                color = if (colors.isDark) Color(0xFF090C12) else Color.White
                            )
                        }
                    } else {
                        settings.aiProfiles.forEach { profile ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (profile.isActive) colors.calmStart.copy(alpha = 0.14f)
                                        else colors.trackSubtle
                                    )
                                    .border(
                                        1.dp,
                                        if (profile.isActive) colors.calmStart else Color.Transparent,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { viewModel.activateAiProfile(profile.id) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(profile.label, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                        if (profile.isActive) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.calmStart, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        "${profile.providerType.label} · ${profile.modelName} · ${profile.thinkingLevel.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkSecondary
                                    )
                                    if (profile.visionModelName.isNotBlank()) {
                                        Text("视觉槽位：${profile.visionModelName}", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                                    }
                                }
                                IconButton(onClick = {
                                    editingProfile = profile
                                    showProfileDialog = true
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = colors.inkPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { viewModel.deleteAiProfile(profile.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = colors.criticalStart, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Autonomous AI Analysis & Smart Notification Guardrails
        item(key = "set_auto_ai") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("AI 巡检与智能通知护栏", style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)

                    // Permission Health Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.trackSubtle)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "通知权限：${if (hasNotifPerm) "已授权" else "未开启"} · 精准定时：${if (hasExactAlarm) "已就绪" else "需授权"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (hasNotifPerm && hasExactAlarm) colors.calmStart else colors.cautionStart
                            )
                            Text("确保大模型规划的提醒能准时穿透锁屏送达", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                        if (!hasExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                }
                            }) { Text("去开启") }
                        }
                    }

                    SettingSwitchRow(
                        title = "新增 / 编辑 / 更新进度后自动触发 AI 分析",
                        subtitle = "内置防抖，拖动进度条松手后同步重新评估与调整通知",
                        checked = settings.autoAnalyzeOnChange,
                        onCheckedChange = { viewModel.updateAutoAnalyzeOnChange(it) }
                    )

                    SettingSwitchRow(
                        title = "每日定时 AI 态势巡检",
                        subtitle = "当前设定时间：%02d:%02d（点击修改时间）".format(settings.dailyAnalysisHour, settings.dailyAnalysisMinute),
                        checked = settings.dailyAnalysisEnabled,
                        onCheckedChange = {
                            viewModel.updateDailyAnalysis(it, settings.dailyAnalysisHour, settings.dailyAnalysisMinute)
                        },
                        onRowClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.updateDailyAnalysis(true, h, m) },
                                settings.dailyAnalysisHour,
                                settings.dailyAnalysisMinute,
                                true
                            ).show()
                        }
                    )

                    SettingSwitchRow(
                        title = "状态栏常驻实时秒级倒计时",
                        subtitle = "将置顶或最紧迫的 DDL 常驻通知栏实时跳动提醒",
                        checked = settings.pinnedOngoingEnabled,
                        onCheckedChange = { viewModel.updatePinnedOngoing(it) }
                    )

                    val qh = settings.quietHours
                    SettingSwitchRow(
                        title = "夜间免打扰护栏（%02d:%02d ~ %02d:%02d）".format(qh.startHour, qh.startMinute, qh.endHour, qh.endMinute),
                        subtitle = "点击调整起始时间，普通提醒自动顺延至次日唤醒时段",
                        checked = qh.enabled,
                        onCheckedChange = { viewModel.updateQuietHours(qh.copy(enabled = it)) },
                        onRowClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.updateQuietHours(qh.copy(startHour = h, startMinute = m)) },
                                qh.startHour,
                                qh.startMinute,
                                true
                            ).show()
                        }
                    )

                    if (qh.enabled) {
                        SettingSwitchRow(
                            title = "允许极端高危死线突破免打扰",
                            subtitle = "仅大模型判定为 URGENT_ALARM 级别时生效",
                            checked = qh.allowCriticalBreakthrough,
                            onCheckedChange = { viewModel.updateQuietHours(qh.copy(allowCriticalBreakthrough = it)) }
                        )
                    }
                }
            }
        }

        // Section 3: Desktop Widgets Quick-Pin Hub
        item(key = "set_widgets") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Widgets, contentDescription = null, tint = colors.calmStart)
                        Text("桌面小组件四件套一键上屏", style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
                    }
                    Text("所有小组件均支持独立配置液态磨砂透明度与深浅主题", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { requestPinWidget(FocusHeroWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("2×2 焦点杂志卡", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { requestPinWidget(UrgentListWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("4×2 紧迫清单流", style = MaterialTheme.typography.labelSmall) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { requestPinWidget(AiPressureWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("4×2 AI 压力盘", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { requestPinWidget(PanoramicWallWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("4×4 全景日程墙", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }

        // Section 4: Appearance & Biometric Lock
        item(key = "set_appearance") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("外观与安全", style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { tp ->
                            val active = settings.themePreference == tp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) colors.inkPrimary else colors.trackSubtle)
                                    .clickable { viewModel.setTheme(tp) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    tp.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) (if (colors.isDark) Color(0xFF090C12) else Color.White) else colors.inkSecondary
                                )
                            }
                        }
                    }
                    SettingSwitchRow(
                        title = "启用生物识别应用锁",
                        subtitle = "启动 DDL 时验证指纹或面容，保护个人任务与日程隐私",
                        checked = settings.biometricLockEnabled,
                        onCheckedChange = { viewModel.updateBiometricLock(it) }
                    )
                }
            }
        }

        // Section 5: Local JSON / ICS Backup & WebDAV Sync
        item(key = "set_backup") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("数据备份与 WebDAV 云同步", style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("ddl_backup.json") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("导出 JSON") }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("恢复 JSON") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportIcsLauncher.launch("ddl_calendar.ics") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("导出 .ics 日历") }
                        OutlinedButton(
                            onClick = { importIcsLauncher.launch(arrayOf("text/calendar", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("导入 .ics") }
                    }

                    Text("WebDAV 同步（密码经 Keystore 加密）", style = MaterialTheme.typography.labelLarge, color = colors.inkSecondary)
                    OutlinedTextField(
                        value = webDavUrl,
                        onValueChange = { webDavUrl = it },
                        label = { Text("WebDAV 目录或文件 URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = webDavUser,
                            onValueChange = { webDavUser = it },
                            label = { Text("账号") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = webDavPass,
                            onValueChange = { webDavPass = it },
                            label = { Text("应用密码(留空保持原密码)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.saveWebDavConfig(webDavUrl, webDavUser, webDavPass) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("保存配置") }
                        Button(
                            onClick = { viewModel.syncWebDavUpload() },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.calmStart)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("上传")
                        }
                        OutlinedButton(
                            onClick = { viewModel.syncWebDavDownload() },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("拉取")
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        AiProfileEditorDialog(
            initial = editingProfile,
            onDismiss = { showProfileDialog = false },
            onSave = { profile, rawKey ->
                viewModel.saveAiProfile(profile, rawKey)
                showProfileDialog = false
            },
            onTest = { profile, rawKey, cb ->
                viewModel.testAiProfile(profile, rawKey, cb)
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null
) {
    val colors = LocalDdlColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onRowClick != null) Modifier.clickable(onClick = onRowClick) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AiProfileEditorDialog(
    initial: AiProviderProfile?,
    onDismiss: () -> Unit,
    onSave: (AiProviderProfile, String?) -> Unit,
    onTest: (AiProviderProfile, String?, (String) -> Unit) -> Unit
) {
    val colors = LocalDdlColors.current
    var providerType by remember { mutableStateOf(initial?.providerType ?: AiProviderType.DEEPSEEK) }
    var label by remember { mutableStateOf(initial?.label ?: providerType.label) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: providerType.defaultBaseUrl) }
    var rawApiKey by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf(initial?.modelName ?: providerType.defaultModel) }
    var visionModelName by remember { mutableStateOf(initial?.visionModelName ?: providerType.defaultVisionModel) }
    var thinkingLevel by remember { mutableStateOf(initial?.thinkingLevel ?: ThinkingLevel.MEDIUM) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    fun buildCandidate(): AiProviderProfile = AiProviderProfile(
        id = initial?.id ?: UUID.randomUUID().toString(),
        label = label.trim().ifBlank { providerType.label },
        providerType = providerType,
        baseUrl = baseUrl.trim().ifBlank { providerType.defaultBaseUrl },
        encryptedApiKey = initial?.encryptedApiKey.orEmpty(),
        modelName = modelName.trim().ifBlank { providerType.defaultModel },
        visionModelName = visionModelName.trim(),
        thinkingLevel = thinkingLevel,
        isActive = initial?.isActive ?: true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增大模型方案" else "编辑大模型方案") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("选择接口厂商预设", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiProviderType.entries.forEach { pt ->
                        val active = providerType == pt
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) colors.calmStart.copy(alpha = 0.22f) else colors.trackSubtle)
                                .clickable {
                                    providerType = pt
                                    if (initial == null) {
                                        label = pt.label
                                        baseUrl = pt.defaultBaseUrl
                                        modelName = pt.defaultModel
                                        visionModelName = pt.defaultVisionModel
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(pt.label, style = MaterialTheme.typography.labelSmall, color = if (active) colors.calmStart else colors.inkPrimary)
                        }
                    }
                }

                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("方案名称") }, singleLine = true)
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, singleLine = true)
                OutlinedTextField(
                    value = rawApiKey,
                    onValueChange = { rawApiKey = it },
                    label = { Text(if (initial != null) "API Key（留空保持已加密密钥）" else "API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("主分析模型名（如 deepseek-flash / gemini-2.5-flash）") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = visionModelName,
                    onValueChange = { visionModelName = it },
                    label = { Text("视觉识图模型（可选，留空复用主模型）") },
                    singleLine = true
                )

                Text("思考等级（Thinking / Reasoning Effort）", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThinkingLevel.entries.forEach { lvl ->
                        val active = thinkingLevel == lvl
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) colors.inkPrimary else colors.trackSubtle)
                                .clickable { thinkingLevel = lvl }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                lvl.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) (if (colors.isDark) Color(0xFF090C12) else Color.White) else colors.inkPrimary
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        testing = true
                        testStatus = "正在测速与握手…"
                        onTest(buildCandidate(), rawApiKey) { msg ->
                            testing = false
                            testStatus = msg
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (testing) "连接测试中…" else "测试连接与响应延迟")
                }
                if (!testStatus.isNullOrBlank()) {
                    Text(testStatus.orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.calmStart)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(buildCandidate(), rawApiKey.takeIf { it.isNotBlank() }) }) {
                Text("保存方案")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
