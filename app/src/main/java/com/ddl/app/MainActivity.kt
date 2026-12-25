package com.ddl.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.StressLevel
import com.ddl.app.ui.DdlViewModel
import com.ddl.app.ui.components.ConfettiBurstOverlay
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.components.LuminousEditorialBackdrop
import com.ddl.app.ui.screens.AiInsightScreen
import com.ddl.app.ui.screens.AiQuickImportSheet
import com.ddl.app.ui.screens.AnalyticsScreen
import com.ddl.app.ui.screens.DdlDetailSheet
import com.ddl.app.ui.screens.DdlEditorSheet
import com.ddl.app.ui.screens.SettingsScreen
import com.ddl.app.ui.screens.TimelineHomeScreen
import com.ddl.app.ui.theme.DdlTheme
import com.ddl.app.ui.theme.LocalDdlColors

class MainActivity : FragmentActivity() {

    private val viewModel: DdlViewModel by viewModels()

    private val pendingOpenDdlId = mutableStateOf<String?>(null)
    private val pendingOpenQuickAdd = mutableStateOf(false)
    private val pendingOpenAiTab = mutableStateOf(false)
    private val isUnlocked = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val snapshots by viewModel.aiSnapshots.collectAsState()
            val items by viewModel.activeItems.collectAsState()
            val categories by viewModel.categories.collectAsState()
            val subtasks by viewModel.allSubtasks.collectAsState()
            val nowMillis by viewModel.nowMillis.collectAsState()
            val confettiKey by viewModel.confettiCounter.collectAsState()

            val context = LocalContext.current
            val snackbarHostState = remember { SnackbarHostState() }

            var selectedTab by remember { mutableIntStateOf(0) }
            var detailItemId by remember { mutableStateOf<String?>(null) }
            var showEditor by remember { mutableStateOf(false) }
            var editingItem by remember { mutableStateOf<DdlItem?>(null) }
            var showQuickImport by remember { mutableStateOf(false) }
            var pendingCalendarItem by remember { mutableStateOf<DdlItem?>(null) }

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            val calendarPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val granted = grants[Manifest.permission.WRITE_CALENDAR] == true
                val target = pendingCalendarItem
                pendingCalendarItem = null
                if (granted && target != null) {
                    viewModel.syncItemToSystemCalendar(target)
                } else {
                    viewModel.emitMessage("需要系统日历权限才能写入日程")
                }
            }

            // Biometric lock trigger on cold launch if enabled
            LaunchedEffect(settings.biometricLockEnabled) {
                if (settings.biometricLockEnabled && isUnlocked.value) {
                    val bm = BiometricManager.from(this@MainActivity)
                    val canAuth = bm.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    ) == BiometricManager.BIOMETRIC_SUCCESS
                    if (canAuth) {
                        isUnlocked.value = false
                        promptBiometricUnlock()
                    }
                }
            }

            // Request Android 13+ notification permission once
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            // Handle deep-links from widgets, notifications, and Quick Settings Tile
            LaunchedEffect(pendingOpenDdlId.value, pendingOpenQuickAdd.value, pendingOpenAiTab.value) {
                pendingOpenDdlId.value?.let { id ->
                    detailItemId = id
                    pendingOpenDdlId.value = null
                }
                if (pendingOpenQuickAdd.value) {
                    editingItem = null
                    showEditor = true
                    pendingOpenQuickAdd.value = false
                }
                if (pendingOpenAiTab.value) {
                    selectedTab = 1
                    pendingOpenAiTab.value = false
                }
            }

            // Collect toast/snackbar feedback (with optional Undo action)
            LaunchedEffect(Unit) {
                viewModel.snackbarNotice.collect { notice ->
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = notice.message,
                        actionLabel = notice.actionLabel,
                        withDismissAction = notice.actionLabel != null,
                        duration = if (notice.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        notice.onAction?.invoke()
                    }
                }
            }

            DdlTheme(themePreference = settings.themePreference) {
                val stressLevel = snapshots.firstOrNull()?.stressLevelEnum ?: StressLevel.CALM

                Box(modifier = Modifier.fillMaxSize()) {
                    LuminousEditorialBackdrop(stressLevel = stressLevel)

                    if (!isUnlocked.value) {
                        BiometricLockGate(onUnlock = { promptBiometricUnlock() })
                    } else {
                        Scaffold(
                            containerColor = Color.Transparent,
                            snackbarHost = {
                                SnackbarHost(
                                    hostState = snackbarHostState,
                                    modifier = Modifier.padding(bottom = 86.dp)
                                )
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .padding(top = innerPadding.calculateTopPadding() * 0f)
                            ) {
                                when (selectedTab) {
                                    0 -> TimelineHomeScreen(
                                        viewModel = viewModel,
                                        onOpenDetail = { detailItemId = it.id },
                                        onOpenAiTab = { selectedTab = 1 },
                                        onOpenQuickImport = { showQuickImport = true }
                                    )
                                    1 -> AiInsightScreen(
                                        viewModel = viewModel,
                                        onOpenQuickImport = { showQuickImport = true },
                                        onOpenSettings = { selectedTab = 3 }
                                    )
                                    2 -> AnalyticsScreen(viewModel = viewModel)
                                    else -> SettingsScreen(viewModel = viewModel)
                                }

                                // Floating Frosted Glass Navigation Dock + Luminous Add FAB
                                FloatingGlassNavDock(
                                    selectedTab = selectedTab,
                                    onSelectTab = { selectedTab = it },
                                    onQuickAdd = {
                                        editingItem = null
                                        showEditor = true
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 20.dp, vertical = 14.dp)
                                )
                            }
                        }

                        ConfettiBurstOverlay(triggerKey = confettiKey)

                        // Detail Bottom Sheet
                        val activeDetail = items.firstOrNull { it.id == detailItemId }
                        if (activeDetail != null) {
                            DdlDetailSheet(
                                item = activeDetail,
                                category = categories.firstOrNull { it.id == activeDetail.categoryId },
                                subtasks = subtasks.filter { it.ddlId == activeDetail.id },
                                nowMillis = nowMillis,
                                onDismiss = { detailItemId = null },
                                onEdit = {
                                    editingItem = activeDetail
                                    detailItemId = null
                                    showEditor = true
                                },
                                onUpdateProgress = { viewModel.updateProgress(activeDetail.id, it, showFeedback = true) },
                                onToggleSubtask = { viewModel.toggleSubtask(it) },
                                onComplete = { viewModel.completeItem(activeDetail.id) },
                                onReopen = { pct -> viewModel.reopenItem(activeDetail.id, pct) },
                                onTogglePin = { viewModel.togglePin(activeDetail.id) },
                                onToggleStar = { viewModel.toggleStar(activeDetail.id) },
                                onArchive = { viewModel.archiveItem(activeDetail.id, true) },
                                onDelete = { viewModel.softDeleteItem(activeDetail.id) },
                                onSyncCalendar = {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.WRITE_CALENDAR
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        viewModel.syncItemToSystemCalendar(activeDetail)
                                    } else {
                                        pendingCalendarItem = activeDetail
                                        calendarPermissionLauncher.launch(
                                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                        )
                                    }
                                },
                                onSharePoster = { viewModel.sharePosterForItem(activeDetail) }
                            )
                        }

                        // Create / Edit Modal Sheet
                        if (showEditor) {
                            DdlEditorSheet(
                                editingItem = editingItem,
                                existingSubtasks = editingItem?.let { e -> subtasks.filter { it.ddlId == e.id } }.orEmpty(),
                                categories = categories,
                                onDismiss = {
                                    showEditor = false
                                    editingItem = null
                                },
                                onSave = { item, subs, isNew ->
                                    viewModel.saveItem(item, subs, isNew)
                                },
                                onCreateCategory = { name, color ->
                                    viewModel.addCategory(name, color)
                                }
                            )
                        }

                        // AI Quick-Import Modal Sheet
                        if (showQuickImport) {
                            AiQuickImportSheet(
                                viewModel = viewModel,
                                onDismiss = { showQuickImport = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_DDL_ID)?.takeIf { it.isNotBlank() }?.let {
            pendingOpenDdlId.value = it
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_QUICK_ADD, false)) {
            pendingOpenQuickAdd.value = true
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_AI_TAB, false)) {
            pendingOpenAiTab.value = true
        }
    }

    private fun promptBiometricUnlock() {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    isUnlocked.value = true
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("解锁 DDL")
            .setSubtitle("验证身份以查看你的死线与日程")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        runCatching { prompt.authenticate(info) }.onFailure { isUnlocked.value = true }
    }

    companion object {
        const val EXTRA_DDL_ID = "extra_ddl_id"
        const val EXTRA_OPEN_QUICK_ADD = "extra_open_quick_add"
        const val EXTRA_OPEN_AI_TAB = "extra_open_ai_tab"
    }
}

private data class NavTabItem(val label: String, val icon: ImageVector)

@Composable
private fun FloatingGlassNavDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    val tabs = listOf(
        NavTabItem("死线", Icons.Rounded.Home),
        NavTabItem("AI 参谋", Icons.Rounded.AutoAwesome),
        NavTabItem("洞察", Icons.Rounded.BarChart),
        NavTabItem("设置", Icons.Rounded.Tune)
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FrostedGlassCard(
            modifier = Modifier.weight(1f),
            cornerRadius = 28.dp,
            elevated = true
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val active = idx == selectedTab
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (active) colors.calmStart.copy(alpha = if (colors.isDark) 0.22f else 0.13f)
                                else Color.Transparent
                            )
                            .clickable { onSelectTab(idx) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (active) colors.calmStart else colors.inkMuted,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) colors.calmStart else colors.inkMuted
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onQuickAdd,
            shape = CircleShape,
            containerColor = colors.inkPrimary,
            contentColor = if (colors.isDark) Color(0xFF090C12) else Color.White,
            modifier = Modifier.size(58.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "新增 DDL", modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun BiometricLockGate(onUnlock: () -> Unit) {
    val colors = LocalDdlColors.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FrostedGlassCard(
            modifier = Modifier.padding(32.dp),
            cornerRadius = 28.dp,
            elevated = true
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(colors.calmStart, colors.calmEnd))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Text("DDL 已锁定", style = MaterialTheme.typography.headlineMedium, color = colors.inkPrimary)
                Text("通过生物识别或锁屏密码解锁访问", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                Spacer(Modifier.height(4.dp))
                Button(onClick = onUnlock, shape = RoundedCornerShape(16.dp)) {
                    Text("立即解锁")
                }
            }
        }
    }
}
