package com.ddl.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddl.app.data.model.AiActionStep
import com.ddl.app.data.model.AiPersona
import com.ddl.app.data.model.AiTaskRisk
import com.ddl.app.data.model.AlertStatus
import com.ddl.app.data.model.AlertTier
import com.ddl.app.data.model.StressLevel
import com.ddl.app.ui.DdlViewModel
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.components.PressureGaugeArc
import com.ddl.app.ui.theme.LocalDdlColors
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AiInsightScreen(
    viewModel: DdlViewModel,
    onOpenQuickImport: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalDdlColors.current
    val snapshots by viewModel.aiSnapshots.collectAsState()
    val alerts by viewModel.scheduledAlerts.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()
    val lastError by viewModel.lastAiError.collectAsState()
    val activeItems by viewModel.activeItems.collectAsState()

    val latest = snapshots.firstOrNull()
    val json = remember { Json { ignoreUnknownKeys = true; isLenient = true } }
    val actionPlan = remember(latest) {
        latest?.actionPlanJson?.let {
            runCatching { json.decodeFromString<List<AiActionStep>>(it) }.getOrNull()
        } ?: emptyList()
    }
    val taskRisks = remember(latest) {
        latest?.taskRisksJson?.let {
            runCatching { json.decodeFromString<List<AiTaskRisk>>(it) }.getOrNull()
        } ?: emptyList()
    }
    val itemTitleMap = remember(activeItems) { activeItems.associate { it.id to it.title } }
    var showThinking by remember { mutableStateOf(false) }

    val timeFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "ai_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("AI 参谋中心", style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)
                    val activeModel = settings.activeAiProfile?.let {
                        "${it.label} · ${it.modelName} · ${it.thinkingLevel.label}"
                    } ?: "本地规则引擎（去设置配置 API Key 解锁满血版）"
                    Text(activeModel, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Tune, contentDescription = "模型配置", tint = colors.inkPrimary)
                }
            }
        }

        if (!lastError.isNullOrBlank()) {
            item(key = "ai_err") {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    accentBorderColor = colors.cautionStart
                ) {
                    Text(
                        text = lastError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.cautionStart,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Main Pressure Gauge & Briefing Card
        item(key = "ai_gauge") {
            val score = latest?.pressureScore ?: 12
            val stress = latest?.stressLevelEnum ?: StressLevel.CALM
            val (accentA, accentB) = colors.accentForStress(stress)

            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                elevated = true,
                accentBorderColor = accentB
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        PressureGaugeArc(score = score, stressLevel = stress, size = 144.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = latest?.headline ?: "准备就绪，等待首次态势研判",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.inkPrimary
                            )
                            Text(
                                text = latest?.workloadSummary ?: "点击下方按钮立即触发深度评估",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary
                            )
                            if (latest != null) {
                                Text(
                                    text = "更新于 ${timeFmt.format(Instant.ofEpochMilli(latest.createdAtMillis))} · ${latest.triggerReason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted
                                )
                            }
                        }
                    }

                    if (!latest?.briefing.isNullOrBlank()) {
                        Text(
                            text = latest?.briefing.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkPrimary
                        )
                    }

                    // Expandable Thinking Chain viewer (DeepSeek / Gemini / Anthropic thinking)
                    if (!latest?.rawThinking.isNullOrBlank()) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.trackSubtle)
                                    .clickable { showThinking = !showThinking }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = accentA, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (showThinking) "收起大模型思考链" else "展开大模型思考链 (${latest?.rawThinking?.length ?: 0} 字)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkSecondary
                                )
                            }
                            AnimatedVisibility(visible = showThinking) {
                                Text(
                                    text = latest?.rawThinking.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkMuted,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.triggerManualAiAnalysis() },
                            enabled = !isAnalyzing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.inkPrimary)
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = if (colors.isDark) Color(0xFF090C12) else Color.White
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "推理与排期中…",
                                    color = if (colors.isDark) Color(0xFF090C12) else Color.White
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = if (colors.isDark) Color(0xFF090C12) else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "立即深度分析",
                                    color = if (colors.isDark) Color(0xFF090C12) else Color.White
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenQuickImport,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("速记/识图")
                        }
                    }
                }
            }
        }

        // Persona Switcher Ribbon
        item(key = "ai_persona") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI 沟通与通知人设", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiPersona.entries.forEach { p ->
                        val active = settings.aiPersona == p
                        FrostedGlassCard(
                            modifier = Modifier.clickable { viewModel.setAiPersona(p) },
                            cornerRadius = 18.dp,
                            accentBorderColor = if (active) colors.calmEnd else null
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    p.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) colors.calmStart else colors.inkPrimary
                                )
                                Text(p.tagline, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            }
                        }
                    }
                }
            }
        }

        // Actionable Steps
        if (actionPlan.isNotEmpty()) {
            item(key = "ai_actions_title") {
                Text("今日建议行动方案", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            }
            items(actionPlan.indices.toList(), key = { "ai_act_$it" }) { idx ->
                val step = actionPlan[idx]
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.calmStart.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                color = colors.calmStart
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(step.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            Text(step.detail, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                            Text("建议投入约 ${step.estimatedMinutes} 分钟", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                    }
                }
            }
        }

        // Per-Task Risk Radar
        if (taskRisks.isNotEmpty()) {
            item(key = "ai_risks_title") {
                Text("逐项死线风险雷达", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            }
            items(taskRisks, key = { "ai_risk_${it.ddlId}" }) { risk ->
                val lvl = runCatching { StressLevel.valueOf(risk.riskLevel) }.getOrDefault(StressLevel.MODERATE)
                val (a, _) = colors.accentForStress(lvl)
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = itemTitleMap[risk.ddlId] ?: "任务 #${risk.ddlId.take(6)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(risk.comment, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(a.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(lvl.label, style = MaterialTheme.typography.labelSmall, color = a)
                        }
                    }
                }
            }
        }

        // AI Autonomous Notification Schedule Queue
        item(key = "ai_alerts_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.calmStart, modifier = Modifier.size(18.dp))
                    Text("AI 自主规划通知队列", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                }
                Text(
                    "共 ${alerts.count { it.statusEnum == AlertStatus.SCHEDULED }} 条待发",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted
                )
            }
        }

        if (alerts.isEmpty()) {
            item(key = "ai_alerts_empty") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Text(
                        text = "当前暂无 AI 排期通知。新增任务或更新完成进度后，大模型将自动研判并安排最佳提醒时机与强度。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(alerts.take(15), key = { "alert_${it.id}" }) { alert ->
                val tierColor = when (alert.tierEnum) {
                    AlertTier.URGENT_ALARM -> colors.criticalStart
                    AlertTier.STANDARD -> colors.cautionStart
                    AlertTier.PINNED_ONGOING -> colors.calmEnd
                    AlertTier.SILENT_NUDGE -> colors.calmStart
                }
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 20.dp,
                    accentBorderColor = if (alert.statusEnum == AlertStatus.SCHEDULED) tierColor.copy(alpha = 0.5f) else null
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(tierColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(alert.tierEnum.label, style = MaterialTheme.typography.labelSmall, color = tierColor)
                                }
                                Text(
                                    text = timeFmt.format(Instant.ofEpochMilli(alert.triggerAtMillis)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.inkPrimary
                                )
                            }
                            Text(
                                text = "${alert.sourceEnum.label} · ${alert.statusEnum.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted
                            )
                        }
                        Text(alert.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                        Text(alert.body, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        if (alert.reason.isNotBlank()) {
                            Text("调度依据：${alert.reason}", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                        }
                        if (alert.statusEnum == AlertStatus.SCHEDULED) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.testFireAlert(alert) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("立即试发", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.cancelAlert(alert.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("取消排期", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiQuickImportSheet(
    viewModel: DdlViewModel,
    onDismiss: () -> Unit
) {
    val colors = LocalDdlColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isParsing by viewModel.importParsing.collectAsState()
    val drafts by viewModel.importDrafts.collectAsState()

    var rawText by remember { mutableStateOf("") }
    val selectedUris = remember { mutableStateListOf<Uri>() }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        selectedUris.clear()
        selectedUris.addAll(uris.take(4))
    }

    ModalBottomSheet(
        onDismissRequest = {
            viewModel.clearImportDrafts()
            onDismiss()
        },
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
            Text("AI 速记与截图批量导入", style = MaterialTheme.typography.headlineMedium, color = colors.inkPrimary)
            Text(
                "输入一句话（如“后天下午五点交课程设计报告，非常重要”）、粘贴整段通知，或上传最多 4 张群聊/课表截图，AI 将自动提取批量 DDL 草稿。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("输入自然语言或粘贴通知正文") },
                minLines = 3,
                maxLines = 7,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (selectedUris.isEmpty()) "选择通知截图" else "已选 ${selectedUris.size} 张截图")
                }
                if (selectedUris.isNotEmpty()) {
                    Text(
                        "清空图片",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.criticalStart,
                        modifier = Modifier.clickable { selectedUris.clear() }
                    )
                }
            }

            Button(
                onClick = { viewModel.parseQuickImportInput(rawText, selectedUris.toList()) },
                enabled = !isParsing && (rawText.isNotBlank() || selectedUris.isNotEmpty()),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.inkPrimary)
            ) {
                if (isParsing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("大模型正在解析…", color = if (colors.isDark) Color(0xFF090C12) else Color.White)
                } else {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (colors.isDark) Color(0xFF090C12) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("开始提取 DDL 草稿", color = if (colors.isDark) Color(0xFF090C12) else Color.White)
                }
            }

            if (drafts.isNotEmpty()) {
                Text("核对并勾选要入库的草稿（${drafts.count { it.selected }}/${drafts.size}）", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                drafts.forEachIndexed { idx, draft ->
                    FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = draft.selected,
                                onCheckedChange = { viewModel.updateImportDraft(idx, draft.copy(selected = it)) }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(draft.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                Text(
                                    "截止：${draft.dueAtIso.replace('T', ' ').take(16)} · 重要度 ${draft.importance}/5",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.calmStart
                                )
                                if (draft.notes.isNotBlank()) {
                                    Text(draft.notes, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                                }
                                if (draft.subtasks.isNotEmpty()) {
                                    Text("含 ${draft.subtasks.size} 个子步骤：${draft.subtasks.joinToString(" / ")}", style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.commitImportDrafts(onDismiss) },
                    enabled = drafts.any { it.selected },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.calmStart)
                ) {
                    Text("确认批量入库 (${drafts.count { it.selected }} 项)", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
