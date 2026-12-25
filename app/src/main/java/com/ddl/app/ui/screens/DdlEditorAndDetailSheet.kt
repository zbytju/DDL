package com.ddl.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.RecurrenceRule
import com.ddl.app.data.model.SubtaskItem
import com.ddl.app.domain.CountdownEngine
import com.ddl.app.domain.LunarCalendarEngine
import com.ddl.app.ui.components.DualProgressRibbon
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.components.LiveSecondCountdownBlock
import com.ddl.app.ui.theme.LocalDdlColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DdlDetailSheet(
    item: DdlItem,
    category: DdlCategory?,
    subtasks: List<SubtaskItem>,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onUpdateProgress: (Int) -> Unit,
    onToggleSubtask: (SubtaskItem) -> Unit,
    onComplete: () -> Unit,
    onReopen: (Int) -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onSyncCalendar: () -> Unit,
    onSharePoster: () -> Unit
) {
    val colors = LocalDdlColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val breakdown = CountdownEngine.compute(item, nowMillis)
    val (accentStart, accentEnd) = colors.accentPair(breakdown.tone)
    var sliderVal by remember(item.id, item.progress) { mutableFloatStateOf(item.progress.toFloat()) }
    var hasAdjustedSlider by remember(item.id) { mutableStateOf(false) }
    var showCompleteConfirm by remember { mutableStateOf(false) }

    val fmt = remember { DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm").withZone(ZoneId.systemDefault()) }
    val extractedUrls = remember(item.notes) {
        Regex("https?://\\S+").findAll(item.notes).map { it.value.trimEnd(')', ']', '，', '。') }.toList()
    }

    fun saveAndDismiss() {
        val target = sliderVal.roundToInt()
        if (item.modeEnum == DdlMode.DEADLINE && target != item.progress) {
            onUpdateProgress(target)
        }
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = { saveAndDismiss() },
        sheetState = sheetState,
        containerColor = if (colors.isDark) Color(0xFF111622) else Color(0xFFF9F8F4)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentStart.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${item.modeEnum.label} · ${category?.name ?: "未分类"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (colors.isDark) accentEnd else accentStart
                    )
                }
                Row {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "置顶",
                            tint = if (item.isPinned) accentStart else colors.inkMuted
                        )
                    }
                    IconButton(onClick = onToggleStar) {
                        Icon(
                            if (item.isStarred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "星标",
                            tint = if (item.isStarred) colors.cautionStart else colors.inkMuted
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = colors.inkPrimary)
                    }
                }
            }

            Text(item.title, style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)

            // Live Second-Precision Countdown Card
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, elevated = true) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveSecondCountdownBlock(breakdown = breakdown, isHero = true)
                    val dueLunar = remember(item.dueAtMillis) {
                        LunarCalendarEngine.solarToLunar(
                            Instant.ofEpochMilli(item.dueAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                        ).formatChinese()
                    }
                    Text(
                        text = "目标时间：${fmt.format(Instant.ofEpochMilli(item.dueAtMillis))} · 农历$dueLunar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    if (item.modeEnum == DdlMode.DEADLINE) {
                        DualProgressRibbon(
                            timeElapsedRatio = breakdown.timeElapsedRatio,
                            workProgressPercent = sliderVal.roundToInt(),
                            accentStart = accentStart,
                            accentEnd = accentEnd
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("手动进度", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            Slider(
                                value = sliderVal,
                                onValueChange = {
                                    sliderVal = it
                                    hasAdjustedSlider = true
                                },
                                onValueChangeFinished = {
                                    val target = sliderVal.roundToInt()
                                    if (target != item.progress) {
                                        onUpdateProgress(target)
                                    }
                                },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentStart,
                                    activeTrackColor = accentStart
                                ),
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                            Text(
                                "${sliderVal.roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                color = colors.inkPrimary
                            )
                        }
                        if (hasAdjustedSlider) {
                            Text(
                                text = if (sliderVal.roundToInt() == item.progress) {
                                    "✓ 进度已实时保存为 ${item.progress}%，直接关闭或点底部「完成」即可"
                                } else {
                                    "松手或点击底部「保存进度」即可生效"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.calmStart
                            )
                        }
                    }
                }
            }

            if (item.aiRiskNote.isNotBlank()) {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    accentBorderColor = accentEnd
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("AI 风险评估", style = MaterialTheme.typography.labelSmall, color = accentStart)
                        Spacer(Modifier.height(4.dp))
                        Text(item.aiRiskNote, style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                    }
                }
            }

            // Subtasks Checklist
            if (subtasks.isNotEmpty()) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "子任务清单（${subtasks.count { it.isCompleted }}/${subtasks.size}）",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary
                        )
                        subtasks.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleSubtask(sub) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = sub.isCompleted, onCheckedChange = { onToggleSubtask(sub) })
                                Text(
                                    text = sub.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (sub.isCompleted) colors.inkMuted else colors.inkPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Notes & Clickable Links
            if (item.notes.isNotBlank()) {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("备注详情", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                        Text(item.notes, style = MaterialTheme.typography.bodyLarge, color = colors.inkSecondary)
                        extractedUrls.forEach { url ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.calmStart.copy(alpha = 0.12f))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = colors.calmStart, modifier = Modifier.size(16.dp))
                                Text(url, style = MaterialTheme.typography.labelSmall, color = colors.calmStart, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Action Grid: Share Poster / Sync System Calendar / Complete
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSharePoster,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("生成海报")
                }
                OutlinedButton(
                    onClick = onSyncCalendar,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("写系统日历")
                }
            }

            // Secondary actions: Mark 100% Complete / Reopen / Archive / Delete
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (item.modeEnum == DdlMode.DEADLINE) {
                    if (!item.isCompleted) {
                        OutlinedButton(
                            onClick = {
                                if (sliderVal.roundToInt() < 100) {
                                    showCompleteConfirm = true
                                } else {
                                    onComplete()
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.calmStart, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("直接标为 100% 完结", color = colors.calmStart)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                val target = sliderVal.roundToInt().let { if (it in 0..99) it else 50 }
                                onReopen(target)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null, tint = colors.cautionStart, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("取消完成 · 恢复进行中", color = colors.cautionStart)
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        onArchive()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Archive, contentDescription = "归档", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = colors.criticalStart, modifier = Modifier.size(18.dp))
                }
            }

            // Primary bottom CTA: save current slider progress & close (NEVER unexpectedly forces 100%)
            Button(
                onClick = { saveAndDismiss() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.inkPrimary)
            ) {
                val pendingPct = sliderVal.roundToInt()
                val label = when {
                    item.modeEnum == DdlMode.DEADLINE && pendingPct != item.progress -> "保存进度 ($pendingPct%) 并关闭"
                    item.modeEnum == DdlMode.DEADLINE && hasAdjustedSlider -> "完成关闭（已保存 ${item.progress}%）"
                    else -> "完成并关闭"
                }
                Text(
                    text = label,
                    color = if (colors.isDark) Color(0xFF090C12) else Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showCompleteConfirm) {
        val currentPct = sliderVal.roundToInt()
        AlertDialog(
            onDismissRequest = { showCompleteConfirm = false },
            title = { Text("确认直接完结此任务？") },
            text = {
                Text(
                    "当前手动进度为 $currentPct%。「直接标为 100% 完结」会把整个任务的进度直接置为 100% 并记为已完成。\n\n如果只想保留当前 $currentPct% 的进度，请点「仅保存 $currentPct%」。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCompleteConfirm = false
                        onComplete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.calmStart)
                ) {
                    Text("确认 100% 完结", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCompleteConfirm = false
                        if (currentPct != item.progress) {
                            onUpdateProgress(currentPct)
                        }
                        onDismiss()
                    }
                ) {
                    Text("仅保存 $currentPct%")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DdlEditorSheet(
    editingItem: DdlItem?,
    existingSubtasks: List<SubtaskItem>,
    categories: List<DdlCategory>,
    onDismiss: () -> Unit,
    onSave: (DdlItem, List<SubtaskItem>, Boolean) -> Unit,
    onCreateCategory: (String, Long) -> Unit
) {
    val colors = LocalDdlColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()

    var title by remember { mutableStateOf(editingItem?.title.orEmpty()) }
    var notes by remember { mutableStateOf(editingItem?.notes.orEmpty()) }
    var mode by remember { mutableStateOf(editingItem?.modeEnum ?: DdlMode.DEADLINE) }
    var categoryId by remember { mutableStateOf(editingItem?.categoryId ?: (categories.firstOrNull()?.id ?: "work")) }
    var startMillis by remember { mutableLongStateOf(editingItem?.startAtMillis ?: now) }
    var dueMillis by remember { mutableLongStateOf(editingItem?.dueAtMillis ?: (now + 24 * 3_600_000L)) }
    var isLunar by remember { mutableStateOf(editingItem?.isLunar ?: false) }
    var progress by remember { mutableFloatStateOf((editingItem?.progress ?: 0).toFloat()) }
    var syncSubtasks by remember { mutableStateOf(editingItem?.syncProgressWithSubtasks ?: true) }
    var importance by remember { mutableIntStateOf(editingItem?.importance ?: 3) }
    var recurrence by remember { mutableStateOf(editingItem?.recurrenceEnum ?: RecurrenceRule.NONE) }
    var recurrenceInterval by remember { mutableIntStateOf(editingItem?.recurrenceInterval ?: 1) }
    var estimatedMinutes by remember { mutableIntStateOf(editingItem?.estimatedMinutes ?: 60) }
    var isPinned by remember { mutableStateOf(editingItem?.isPinned ?: false) }

    val draftSubtasks = remember {
        mutableStateListOf<SubtaskItem>().apply { addAll(existingSubtasks) }
    }
    var newSubtaskTitle by remember { mutableStateOf("") }
    var showNewCatRow by remember { mutableStateOf(false) }
    var newCatName by remember { mutableStateOf("") }

    val dateTimeFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone) }

    fun pickDateTime(initialMillis: Long, onPicked: (Long) -> Unit) {
        val zdt = Instant.ofEpochMilli(initialMillis).atZone(zone)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                TimePickerDialog(
                    context,
                    { _, h, min ->
                        val picked = LocalDateTime.of(LocalDate.of(y, m + 1, d), LocalTime.of(h, min))
                            .atZone(zone).toInstant().toEpochMilli()
                        onPicked(picked)
                    },
                    zdt.hour,
                    zdt.minute,
                    true
                ).show()
            },
            zdt.year,
            zdt.monthValue - 1,
            zdt.dayOfMonth
        ).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (colors.isDark) Color(0xFF111622) else Color(0xFFF9F8F4)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingItem == null) "新建 DDL 事项" else "编辑 DDL 事项",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.inkPrimary
            )

            // Mode selector
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DdlMode.entries.forEach { m ->
                    val active = mode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) colors.inkPrimary else colors.trackSubtle)
                            .clickable { mode = m }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            m.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) (if (colors.isDark) Color(0xFF090C12) else Color.White) else colors.inkSecondary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("任务 / 纪念日 / 习惯标题") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Date & Lunar Picker Row
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickDateTime(dueMillis) { dueMillis = it } },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (mode == DdlMode.ANNIVERSARY) "目标 / 起始日期" else "截止日期与时间",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.inkSecondary
                        )
                        Text(
                            dateTimeFmt.format(Instant.ofEpochMilli(dueMillis)),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = colors.calmStart
                        )
                    }
                    if (mode == DdlMode.DEADLINE) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickDateTime(startMillis) { startMillis = it } },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("开始时间（用于计算时间流逝）", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            Text(
                                dateTimeFmt.format(Instant.ofEpochMilli(startMillis)),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                color = colors.inkPrimary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val lunarPreview = LunarCalendarEngine.solarToLunar(
                            Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
                        ).formatFull()
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("启用农历模式（支持农历周年/月度重复）", style = MaterialTheme.typography.labelLarge, color = colors.inkPrimary)
                            Text("对应：$lunarPreview", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                        Switch(checked = isLunar, onCheckedChange = { isLunar = it })
                    }
                }
            }

            // Category chips + quick add category
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("分类标签", style = MaterialTheme.typography.labelLarge, color = colors.inkSecondary)
                    Text(
                        text = "+ 新分类",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.calmStart,
                        modifier = Modifier.clickable { showNewCatRow = !showNewCatRow }
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val active = categoryId == cat.id
                        val c = Color(cat.colorHex)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) c.copy(alpha = 0.22f) else colors.trackSubtle)
                                .border(1.dp, if (active) c else Color.Transparent, RoundedCornerShape(50))
                                .clickable { categoryId = cat.id }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(cat.name, style = MaterialTheme.typography.labelLarge, color = if (active) c else colors.inkPrimary)
                        }
                    }
                }
                if (showNewCatRow) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newCatName,
                            onValueChange = { newCatName = it },
                            placeholder = { Text("输入自定义分类名") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (newCatName.isNotBlank()) {
                                val palette = listOf(0xFF0EA5A4, 0xFF6366F1, 0xFFF59E0B, 0xFFEC4899, 0xFF10B981)
                                onCreateCategory(newCatName, palette[categories.size % palette.size])
                                newCatName = ""
                                showNewCatRow = false
                            }
                        }) { Text("添加") }
                    }
                }
            }

            // Importance & Progress & Pin
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "重要程度（用于四象限与 AI 权重）",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inkSecondary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row {
                    (1..5).forEach { level ->
                        IconButton(onClick = { importance = level }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (level <= importance) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = null,
                                tint = if (level <= importance) colors.cautionStart else colors.inkMuted
                            )
                        }
                    }
                }
            }

            if (mode == DdlMode.DEADLINE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当前完成进度", style = MaterialTheme.typography.labelLarge, color = colors.inkSecondary)
                    Slider(
                        value = progress,
                        onValueChange = { progress = it },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                    Text("${progress.roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = colors.inkPrimary)
                }
            }

            // Recurrence Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("周期重复规则", style = MaterialTheme.typography.labelLarge, color = colors.inkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecurrenceRule.entries.forEach { r ->
                        val active = recurrence == r
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) colors.calmStart.copy(alpha = 0.2f) else colors.trackSubtle)
                                .clickable { recurrence = r }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(r.label, style = MaterialTheme.typography.labelSmall, color = if (active) colors.calmStart else colors.inkPrimary)
                        }
                    }
                }
                if (recurrence == RecurrenceRule.CUSTOM_DAYS) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("每隔", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        OutlinedTextField(
                            value = recurrenceInterval.toString(),
                            onValueChange = { recurrenceInterval = it.toIntOrNull()?.coerceIn(1, 365) ?: 1 },
                            singleLine = true,
                            modifier = Modifier.width(80.dp)
                        )
                        Text("天重复一次", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                    }
                }
            }

            // Subtasks Editor
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "子任务拆解（勾选自动联动进度）",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.inkPrimary,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        )
                        Switch(checked = syncSubtasks, onCheckedChange = { syncSubtasks = it })
                    }
                    draftSubtasks.forEachIndexed { idx, sub ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = sub.isCompleted,
                                onCheckedChange = { draftSubtasks[idx] = sub.copy(isCompleted = it) }
                            )
                            Text(sub.title, modifier = Modifier.weight(1f), color = colors.inkPrimary)
                            IconButton(onClick = { draftSubtasks.removeAt(idx) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newSubtaskTitle,
                            onValueChange = { newSubtaskTitle = it },
                            placeholder = { Text("添加子步骤…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            if (newSubtaskTitle.isNotBlank()) {
                                draftSubtasks += SubtaskItem(
                                    id = UUID.randomUUID().toString(),
                                    ddlId = editingItem?.id ?: "",
                                    title = newSubtaskTitle.trim(),
                                    sortOrder = draftSubtasks.size,
                                    createdAtMillis = now
                                )
                                newSubtaskTitle = ""
                            }
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = "新增子任务", tint = colors.calmStart)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注 / 文档链接 / 地点说明") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "设为焦点置顶（同步显示在首页头卡与 2×2 小组件）",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )
                Switch(checked = isPinned, onCheckedChange = { isPinned = it })
            }

            Button(
                onClick = {
                    if (title.isBlank()) return@Button
                    val dueLunar = LunarCalendarEngine.solarToLunar(
                        Instant.ofEpochMilli(dueMillis).atZone(zone).toLocalDate()
                    )
                    val id = editingItem?.id ?: UUID.randomUUID().toString()
                    val finalItem = (editingItem ?: DdlItem(
                        id = id,
                        title = title.trim(),
                        startAtMillis = minOf(startMillis, dueMillis - 3_600_000L),
                        dueAtMillis = dueMillis,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )).copy(
                        title = title.trim(),
                        notes = notes.trim(),
                        categoryId = categoryId,
                        mode = mode.name,
                        startAtMillis = minOf(startMillis, dueMillis - 60_000L),
                        dueAtMillis = dueMillis,
                        isLunar = isLunar,
                        lunarYear = dueLunar.year,
                        lunarMonth = dueLunar.month,
                        lunarDay = dueLunar.day,
                        isLunarLeap = dueLunar.isLeap,
                        progress = progress.roundToInt(),
                        syncProgressWithSubtasks = syncSubtasks,
                        importance = importance,
                        isPinned = isPinned,
                        recurrenceRule = recurrence.name,
                        recurrenceInterval = recurrenceInterval,
                        estimatedMinutes = estimatedMinutes,
                        updatedAtMillis = now
                    )
                    onSave(finalItem, draftSubtasks.toList(), editingItem == null)
                    onDismiss()
                },
                enabled = title.isNotBlank(),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.inkPrimary)
            ) {
                Text(
                    if (editingItem == null) "保存并同步 AI 态势评估" else "保存修改",
                    color = if (colors.isDark) Color(0xFF090C12) else Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
