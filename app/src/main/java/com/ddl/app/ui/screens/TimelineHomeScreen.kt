package com.ddl.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddl.app.data.model.AiAnalysisSnapshot
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.HabitCheckIn
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.SubtaskItem
import com.ddl.app.domain.CountdownEngine
import com.ddl.app.domain.EisenhowerQuadrant
import com.ddl.app.domain.LunarCalendarEngine
import com.ddl.app.domain.UrgencyTone
import com.ddl.app.ui.DdlViewModel
import com.ddl.app.ui.HomeViewMode
import com.ddl.app.ui.SortOrder
import com.ddl.app.ui.components.DualProgressRibbon
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.components.LiveSecondCountdownBlock
import com.ddl.app.ui.theme.LocalDdlColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineHomeScreen(
    viewModel: DdlViewModel,
    onOpenDetail: (DdlItem) -> Unit,
    onOpenAiTab: () -> Unit,
    onOpenQuickImport: () -> Unit
) {
    val colors = LocalDdlColors.current
    val items by viewModel.activeItems.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val subtasks by viewModel.allSubtasks.collectAsState()
    val habitCheckIns by viewModel.allHabitCheckIns.collectAsState()
    val snapshots by viewModel.aiSnapshots.collectAsState()
    val nowMillis by viewModel.nowMillis.collectAsState()
    val viewMode by viewModel.homeViewMode.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val modeFilter by viewModel.modeFilter.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()

    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val subtasksByDdl = remember(subtasks) { subtasks.groupBy { it.ddlId } }
    val checkInsByDdl = remember(habitCheckIns) { habitCheckIns.groupBy { it.ddlId } }
    val latestSnapshot = snapshots.firstOrNull()

    val filteredItems = remember(items, modeFilter, categoryFilter, searchQuery, sortOrder, nowMillis / 10000L) {
        val base = items.filter { item ->
            val matchMode = modeFilter == null || item.modeEnum == modeFilter
            val matchCat = categoryFilter == null || item.categoryId == categoryFilter
            val matchQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.notes.contains(searchQuery, ignoreCase = true)
            matchMode && matchCat && matchQuery
        }
        when (sortOrder) {
            SortOrder.URGENCY -> base.sortedWith(
                compareByDescending<DdlItem> { it.isPinned }
                    .thenBy { it.isCompleted }
                    .thenByDescending { CountdownEngine.compute(it, nowMillis).effectiveUrgencyScore }
            )
            SortOrder.DUE_ASC -> base.sortedWith(
                compareByDescending<DdlItem> { it.isPinned }
                    .thenBy { it.isCompleted }
                    .thenBy { it.dueAtMillis }
            )
            SortOrder.IMPORTANCE_DESC -> base.sortedWith(
                compareByDescending<DdlItem> { it.isPinned }
                    .thenByDescending { it.importance }
                    .thenBy { it.dueAtMillis }
            )
            SortOrder.PROGRESS_ASC -> base.sortedWith(
                compareByDescending<DdlItem> { it.isPinned }
                    .thenBy { it.progress }
                    .thenBy { it.dueAtMillis }
            )
        }
    }

    val heroItem = remember(filteredItems) {
        filteredItems.firstOrNull { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted && it.isPinned }
            ?: filteredItems.firstOrNull { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp)
    ) {
        // Editorial Masthead
        EditorialTopBar(
            snapshot = latestSnapshot,
            isAnalyzing = isAnalyzing,
            selectionCount = selectedIds.size,
            onClearSelection = { viewModel.clearSelection() },
            onBatchComplete = { viewModel.batchCompleteSelected() },
            onBatchArchive = { viewModel.batchArchiveSelected() },
            onBatchDelete = { viewModel.batchDeleteSelected() },
            onToggleSearch = { showSearch = !showSearch },
            onOpenSort = { showSortMenu = true },
            onOpenAiTab = onOpenAiTab,
            onOpenQuickImport = onOpenQuickImport,
            sortDropdown = {
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    SortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    order.label,
                                    fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                viewModel.setSortOrder(order)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
        )

        AnimatedVisibility(visible = showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("搜索 DDL 标题、备注或链接…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.glassElevated,
                    unfocusedContainerColor = colors.glassSurface
                ),
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        // 4-Way View Switcher Segmented Glass Pill
        ViewModeSegmentedBar(
            current = viewMode,
            onSelect = { viewModel.setHomeViewMode(it) },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )

        // Mode & Category Filter Chips Row
        FilterRibbon(
            modeFilter = modeFilter,
            categoryFilter = categoryFilter,
            categories = categories,
            onModeSelect = { viewModel.setModeFilter(it) },
            onCategorySelect = { viewModel.setCategoryFilter(it) }
        )

        Spacer(Modifier.height(6.dp))

        when (viewMode) {
            HomeViewMode.LIST -> {
                val listItems = if (heroItem != null && modeFilter != DdlMode.HABIT && modeFilter != DdlMode.ANNIVERSARY) {
                    filteredItems.filterNot { it.id == heroItem.id }
                } else {
                    filteredItems
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (heroItem != null && modeFilter != DdlMode.HABIT && modeFilter != DdlMode.ANNIVERSARY) {
                        item(key = "hero_${heroItem.id}") {
                            HeroFocusDdlCard(
                                item = heroItem,
                                category = categoryMap[heroItem.categoryId],
                                subtasks = subtasksByDdl[heroItem.id].orEmpty(),
                                nowMillis = nowMillis,
                                onClick = { onOpenDetail(heroItem) },
                                onProgressCommit = { pct -> viewModel.updateProgress(heroItem.id, pct) }
                            )
                        }
                    }

                    if (listItems.isEmpty() && heroItem == null) {
                        item(key = "empty_list") {
                            EmptyEditorialState(onOpenQuickImport = onOpenQuickImport)
                        }
                    } else {
                        items(items = listItems, key = { "list_${it.id}" }) { item ->
                            val isSelected = selectedIds.contains(item.id)
                            SwipeableDdlCard(
                                item = item,
                                category = categoryMap[item.categoryId],
                                subtasks = subtasksByDdl[item.id].orEmpty(),
                                habitCheckIns = checkInsByDdl[item.id].orEmpty(),
                                nowMillis = nowMillis,
                                isSelected = isSelected,
                                inBatchMode = selectedIds.isNotEmpty(),
                                onClick = {
                                    if (selectedIds.isNotEmpty()) viewModel.toggleSelect(item.id)
                                    else onOpenDetail(item)
                                },
                                onLongClick = { viewModel.toggleSelect(item.id) },
                                onSwipeComplete = { viewModel.completeItem(item.id) },
                                onSwipeDelete = { viewModel.softDeleteItem(item.id) },
                                onHabitToggleToday = { viewModel.toggleHabitToday(item.id) }
                            )
                        }
                    }
                }
            }

            HomeViewMode.CALENDAR -> {
                CalendarAgendaView(
                    items = filteredItems,
                    categoryMap = categoryMap,
                    nowMillis = nowMillis,
                    onOpenDetail = onOpenDetail
                )
            }

            HomeViewMode.MATRIX -> {
                EisenhowerMatrixView(
                    items = filteredItems.filter { !it.isCompleted },
                    nowMillis = nowMillis,
                    onOpenDetail = onOpenDetail
                )
            }

            HomeViewMode.TIMELINE -> {
                UrgencyHeatTimelineView(
                    items = filteredItems.filter { !it.isCompleted }.sortedBy { it.dueAtMillis },
                    categoryMap = categoryMap,
                    nowMillis = nowMillis,
                    onOpenDetail = onOpenDetail
                )
            }
        }
    }
}

@Composable
private fun EditorialTopBar(
    snapshot: AiAnalysisSnapshot?,
    isAnalyzing: Boolean,
    selectionCount: Int,
    onClearSelection: () -> Unit,
    onBatchComplete: () -> Unit,
    onBatchArchive: () -> Unit,
    onBatchDelete: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenAiTab: () -> Unit,
    onOpenQuickImport: () -> Unit,
    sortDropdown: @Composable () -> Unit
) {
    val colors = LocalDdlColors.current
    val today = remember { LocalDate.now() }
    val lunarToday = remember(today) { LunarCalendarEngine.solarToLunar(today).formatChinese() }
    val dateLabel = remember(today) {
        "${today.monthValue}月${today.dayOfMonth}日 · $lunarToday"
    }

    if (selectionCount > 0) {
        FrostedGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            cornerRadius = 20.dp,
            elevated = true
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Rounded.Close, contentDescription = "取消多选", tint = colors.inkPrimary)
                    }
                    Text(
                        text = "已选 $selectionCount 项",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary
                    )
                }
                Row {
                    IconButton(onClick = onBatchComplete) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = "批量完成", tint = colors.calmStart)
                    }
                    IconButton(onClick = onBatchArchive) {
                        Icon(Icons.Rounded.Archive, contentDescription = "批量归档", tint = colors.inkSecondary)
                    }
                    IconButton(onClick = onBatchDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "批量删除", tint = colors.criticalStart)
                    }
                }
            }
        }
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "DDL",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 30.sp,
                    letterSpacing = 2.sp
                ),
                color = colors.inkPrimary
            )
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            // AI Pressure Pill
            val score = snapshot?.pressureScore ?: 0
            val stress = snapshot?.stressLevelEnum ?: StressLevel.CALM
            val (accentA, accentB) = colors.accentForStress(stress)

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accentA.copy(alpha = if (colors.isDark) 0.22f else 0.13f))
                    .border(1.dp, accentB.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .clickable(onClick = onOpenAiTab)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI 压力指数",
                    tint = if (colors.isDark) accentB else accentA,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isAnalyzing) "AI分析中" else "压力 $score",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (colors.isDark) accentB else accentA
                )
            }

            IconButton(onClick = onOpenQuickImport, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI 速记导入",
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onToggleSearch, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索",
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Box {
                IconButton(onClick = onOpenSort, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Sort,
                        contentDescription = "排序",
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                sortDropdown()
            }
        }
    }
}

@Composable
private fun ViewModeSegmentedBar(
    current: HomeViewMode,
    onSelect: (HomeViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    FrostedGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 18.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HomeViewMode.entries.forEach { mode ->
                val active = mode == current
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (active) colors.inkPrimary else Color.Transparent
                        )
                        .clickable { onSelect(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) {
                            if (colors.isDark) Color(0xFF090C12) else Color.White
                        } else {
                            colors.inkSecondary
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRibbon(
    modeFilter: DdlMode?,
    categoryFilter: String?,
    categories: List<DdlCategory>,
    onModeSelect: (DdlMode?) -> Unit,
    onCategorySelect: (String?) -> Unit
) {
    val colors = LocalDdlColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassChip(
            label = "全部",
            selected = modeFilter == null && categoryFilter == null,
            accent = colors.inkPrimary,
            onClick = {
                onModeSelect(null)
                onCategorySelect(null)
            }
        )
        DdlMode.entries.forEach { m ->
            GlassChip(
                label = m.label,
                selected = modeFilter == m,
                accent = colors.calmStart,
                onClick = { onModeSelect(if (modeFilter == m) null else m) }
            )
        }
        categories.forEach { cat ->
            GlassChip(
                label = cat.name,
                selected = categoryFilter == cat.id,
                accent = Color(cat.colorHex),
                onClick = { onCategorySelect(if (categoryFilter == cat.id) null else cat.id) }
            )
        }
    }
}

@Composable
private fun GlassChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val colors = LocalDdlColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) accent.copy(alpha = if (colors.isDark) 0.28f else 0.16f)
                else colors.glassSurface
            )
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.7f) else colors.glassBorderBottom,
                shape = RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                if (colors.isDark) Color.White else accent
            } else {
                colors.inkSecondary
            }
        )
    }
}

@Composable
private fun HeroFocusDdlCard(
    item: DdlItem,
    category: DdlCategory?,
    subtasks: List<SubtaskItem>,
    nowMillis: Long,
    onClick: () -> Unit,
    onProgressCommit: (Int) -> Unit
) {
    val colors = LocalDdlColors.current
    val breakdown = CountdownEngine.compute(item, nowMillis)
    val (accentStart, accentEnd) = colors.accentPair(breakdown.tone)
    var sliderVal by remember(item.id, item.progress) { mutableFloatStateOf(item.progress.toFloat()) }

    val dueFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault()) }

    FrostedGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        cornerRadius = 28.dp,
        elevated = true,
        accentBorderColor = accentEnd
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accentStart.copy(alpha = if (colors.isDark) 0.16f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accentStart.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (item.isPinned) "焦点置顶 · ${category?.name ?: "死线"}" else "最紧迫 · ${category?.name ?: "死线"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (colors.isDark) accentEnd else accentStart
                            )
                        }
                        if (item.isLunar) {
                            Text(
                                text = "农历",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted
                            )
                        }
                    }
                    Text(
                        text = "截止 ${dueFmt.format(Instant.ofEpochMilli(item.dueAtMillis))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary
                    )
                }

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                LiveSecondCountdownBlock(breakdown = breakdown, isHero = true)

                DualProgressRibbon(
                    timeElapsedRatio = breakdown.timeElapsedRatio,
                    workProgressPercent = sliderVal.roundToInt(),
                    accentStart = accentStart,
                    accentEnd = accentEnd
                )

                // Direct tactile progress slider (updates DB & triggers debounced AI re-analysis!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "拖动更新进度",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted
                    )
                    Slider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        onValueChangeFinished = { onProgressCommit(sliderVal.roundToInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = accentStart,
                            activeTrackColor = accentStart,
                            inactiveTrackColor = colors.trackSubtle
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${sliderVal.roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        color = colors.inkPrimary
                    )
                }

                if (item.aiRiskNote.isNotBlank() || subtasks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.aiRiskNote.isNotBlank()) {
                            Text(
                                text = "AI 点评：${item.aiRiskNote}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (subtasks.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "子任务 ${subtasks.count { it.isCompleted }}/${subtasks.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SwipeableDdlCard(
    item: DdlItem,
    category: DdlCategory?,
    subtasks: List<SubtaskItem>,
    habitCheckIns: List<HabitCheckIn>,
    nowMillis: Long,
    isSelected: Boolean,
    inBatchMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeComplete: () -> Unit,
    onSwipeDelete: () -> Unit,
    onHabitToggleToday: () -> Unit
) {
    val colors = LocalDdlColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (item.modeEnum == DdlMode.HABIT) onHabitToggleToday() else onSwipeComplete()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeDelete()
                    true
                }
                else -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !inBatchMode,
        enableDismissFromEndToStart = !inBatchMode,
        backgroundContent = {
            val isStart = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd
            val bgColor = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> colors.calmStart.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.EndToStart -> colors.criticalStart.copy(alpha = 0.22f)
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bgColor)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        imageVector = if (isStart) Icons.Rounded.CheckCircle else Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = if (isStart) colors.calmStart else colors.criticalStart
                    )
                }
            }
        }
    ) {
        val breakdown = CountdownEngine.compute(item, nowMillis)
        val (accentStart, accentEnd) = colors.accentPair(breakdown.tone)
        val catColor = category?.let { Color(it.colorHex) } ?: accentStart
        val todayEpoch = remember { LocalDate.now().toEpochDay() }
        val habitDoneToday = habitCheckIns.any { it.dateEpochDay == todayEpoch }

        FrostedGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            cornerRadius = 22.dp,
            accentBorderColor = if (isSelected) colors.calmEnd else null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(catColor)
                        )
                        Text(
                            text = category?.name ?: item.modeEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkSecondary
                        )
                        if (item.isPinned) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = accentStart, modifier = Modifier.size(13.dp))
                        }
                        if (item.isStarred) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = colors.cautionStart, modifier = Modifier.size(14.dp))
                        }
                        if (item.isCompleted && item.modeEnum == DdlMode.DEADLINE) {
                            Text("已完成", style = MaterialTheme.typography.labelSmall, color = colors.calmStart)
                        }
                    }

                    if (item.modeEnum == DdlMode.HABIT) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (habitDoneToday) colors.calmStart.copy(alpha = 0.2f)
                                    else colors.trackSubtle
                                )
                                .clickable(onClick = onHabitToggleToday)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = if (habitDoneToday) colors.calmStart else colors.cautionStart,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (habitDoneToday) "今日已打卡 · 连击 ${item.habitStreak}天" else "打卡 · 连击 ${item.habitStreak}天",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (habitDoneToday) colors.calmStart else colors.inkPrimary
                            )
                        }
                    } else {
                        Text(
                            text = "★".repeat(item.importance.coerceIn(1, 5)),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted
                        )
                    }
                }

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                LiveSecondCountdownBlock(breakdown = breakdown, isHero = false)

                if (item.modeEnum == DdlMode.DEADLINE) {
                    DualProgressRibbon(
                        timeElapsedRatio = breakdown.timeElapsedRatio,
                        workProgressPercent = item.progress,
                        accentStart = accentStart,
                        accentEnd = accentEnd
                    )
                }

                if (subtasks.isNotEmpty() || item.aiRiskNote.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.aiRiskNote.ifBlank { "子任务 ${subtasks.count { it.isCompleted }}/${subtasks.size}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarAgendaView(
    items: List<DdlItem>,
    categoryMap: Map<String, DdlCategory>,
    nowMillis: Long,
    onOpenDetail: (DdlItem) -> Unit
) {
    val colors = LocalDdlColors.current
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var weekMode by remember { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val itemsByDate = remember(items) {
        items.groupBy { Instant.ofEpochMilli(it.dueAtMillis).atZone(zone).toLocalDate() }
    }

    val daysToShow = remember(currentMonth, selectedDate, weekMode) {
        if (weekMode) {
            val startOfWeek = selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
            (0L..6L).map { startOfWeek.plusDays(it) }
        } else {
            val firstDay = currentMonth.atDay(1)
            val leadingBlanks = firstDay.dayOfWeek.value - 1
            val totalDays = currentMonth.lengthOfMonth()
            val cells = mutableListOf<LocalDate?>()
            repeat(leadingBlanks) { cells += null }
            for (d in 1..totalDays) cells += currentMonth.atDay(d)
            while (cells.size % 7 != 0) cells += null
            cells
        }
    }

    val selectedDayItems = itemsByDate[selectedDate].orEmpty()
    val selectedLunar = remember(selectedDate) { LunarCalendarEngine.solarToLunar(selectedDate).formatFull() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "cal_card") {
            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp, elevated = true) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                if (weekMode) selectedDate = selectedDate.minusWeeks(1)
                                else currentMonth = currentMonth.minusMonths(1)
                            }) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一页", tint = colors.inkPrimary)
                            }
                            Text(
                                text = "${currentMonth.year}年 ${currentMonth.monthValue}月",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.inkPrimary
                            )
                            IconButton(onClick = {
                                if (weekMode) selectedDate = selectedDate.plusWeeks(1)
                                else currentMonth = currentMonth.plusMonths(1)
                            }) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "下一页", tint = colors.inkPrimary)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colors.trackSubtle)
                                .clickable { weekMode = !weekMode }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (weekMode) "切换月历" else "切换周历",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkPrimary
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                            Text(
                                text = w,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    val rows = daysToShow.chunked(7)
                    rows.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            week.forEach { day ->
                                if (day == null) {
                                    Spacer(Modifier.weight(1f).height(44.dp))
                                } else {
                                    val isSel = day == selectedDate
                                    val isToday = day == LocalDate.now()
                                    val dayTasks = itemsByDate[day].orEmpty()
                                    val dotColor = when {
                                        dayTasks.any { CountdownEngine.compute(it, nowMillis).tone == UrgencyTone.CRITICAL } -> colors.criticalStart
                                        dayTasks.any { CountdownEngine.compute(it, nowMillis).tone == UrgencyTone.CAUTION } -> colors.cautionStart
                                        dayTasks.isNotEmpty() -> colors.calmStart
                                        else -> Color.Transparent
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                when {
                                                    isSel -> colors.inkPrimary
                                                    isToday -> colors.calmStart.copy(alpha = 0.14f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable {
                                                selectedDate = day
                                                currentMonth = YearMonth.from(day)
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = day.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isSel) {
                                                if (colors.isDark) Color(0xFF090C12) else Color.White
                                            } else {
                                                colors.inkPrimary
                                            }
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (isSel && dotColor != Color.Transparent) Color.White else dotColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "cal_day_header") {
            Text(
                text = "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 · $selectedLunar · 共 ${selectedDayItems.size} 项",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
        }

        if (selectedDayItems.isEmpty()) {
            item(key = "cal_empty") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Text(
                        text = "这一天暂无截止事项，从容留白。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(selectedDayItems, key = { "cal_item_${it.id}" }) { item ->
                val b = CountdownEngine.compute(item, nowMillis)
                val (a, _) = colors.accentPair(b.tone)
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDetail(item) },
                    cornerRadius = 20.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${categoryMap[item.categoryId]?.name ?: "事项"} · 进度 ${item.progress}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary
                            )
                        }
                        Text(
                            text = b.formatPrimaryCompact(),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = a
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EisenhowerMatrixView(
    items: List<DdlItem>,
    nowMillis: Long,
    onOpenDetail: (DdlItem) -> Unit
) {
    val colors = LocalDdlColors.current
    val grouped = remember(items, nowMillis / 10000L) {
        items.groupBy { CountdownEngine.classifyQuadrant(it, nowMillis) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val pairs = listOf(
            EisenhowerQuadrant.Q1_DO_FIRST to EisenhowerQuadrant.Q2_SCHEDULE,
            EisenhowerQuadrant.Q3_DELEGATE to EisenhowerQuadrant.Q4_ELIMINATE
        )
        items(pairs.size, key = { "matrix_row_$it" }) { rowIndex ->
            val (leftQ, rightQ) = pairs[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuadrantCard(
                    quadrant = leftQ,
                    tasks = grouped[leftQ].orEmpty(),
                    accent = if (leftQ == EisenhowerQuadrant.Q1_DO_FIRST) colors.criticalStart else colors.cautionStart,
                    nowMillis = nowMillis,
                    onOpenDetail = onOpenDetail,
                    modifier = Modifier.weight(1f)
                )
                QuadrantCard(
                    quadrant = rightQ,
                    tasks = grouped[rightQ].orEmpty(),
                    accent = if (rightQ == EisenhowerQuadrant.Q2_SCHEDULE) colors.calmStart else colors.inkMuted,
                    nowMillis = nowMillis,
                    onOpenDetail = onOpenDetail,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun QuadrantCard(
    quadrant: EisenhowerQuadrant,
    tasks: List<DdlItem>,
    accent: Color,
    nowMillis: Long,
    onOpenDetail: (DdlItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    FrostedGlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        accentBorderColor = accent.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(quadrant.title, style = MaterialTheme.typography.titleMedium, color = accent)
                    Text(quadrant.subtitle, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                }
                Text(
                    text = tasks.size.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                    color = colors.inkPrimary
                )
            }
            if (tasks.isEmpty()) {
                Text("暂无任务", style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)
            } else {
                tasks.take(5).forEach { task ->
                    val b = CountdownEngine.compute(task, nowMillis)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.trackSubtle)
                            .clickable { onOpenDetail(task) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${b.formatPrimaryCompact()} · ${task.progress}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UrgencyHeatTimelineView(
    items: List<DdlItem>,
    categoryMap: Map<String, DdlCategory>,
    nowMillis: Long,
    onOpenDetail: (DdlItem) -> Unit
) {
    val colors = LocalDdlColors.current
    val dateFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.systemDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (items.isEmpty()) {
            item(key = "heat_empty") {
                FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                    Text(
                        "时间轴风平浪静，暂无活跃死线。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(items, key = { "heat_${it.id}" }) { item ->
                val b = CountdownEngine.compute(item, nowMillis)
                val (accentStart, accentEnd) = colors.accentPair(b.tone)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left thermal node & spine
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(18.dp).padding(top = 18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(accentEnd, accentStart)))
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(68.dp)
                                .background(accentStart.copy(alpha = 0.28f))
                        )
                    }

                    FrostedGlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenDetail(item) },
                        cornerRadius = 20.dp,
                        accentBorderColor = accentStart.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = dateFmt.format(Instant.ofEpochMilli(item.dueAtMillis)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = accentStart
                                )
                                Text(
                                    text = "热力 ${b.effectiveUrgencyScore.roundToInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted
                                )
                            }
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            LiveSecondCountdownBlock(breakdown = b, isHero = false)
                            Text(
                                text = "${categoryMap[item.categoryId]?.name ?: "任务"} · 进度 ${item.progress}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyEditorialState(onOpenQuickImport: () -> Unit) {
    val colors = LocalDdlColors.current
    FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 26.dp, elevated = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("此刻从容", style = MaterialTheme.typography.headlineMedium, color = colors.inkPrimary)
            Text(
                "点击右下角 + 创建精确到秒的 DDL，或使用 AI 速记直接粘贴通知/截图批量导入。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.calmStart.copy(alpha = 0.16f))
                    .clickable(onClick = onOpenQuickImport)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text("试试 AI 一键速记导入", style = MaterialTheme.typography.labelLarge, color = colors.calmStart)
            }
        }
    }
}
