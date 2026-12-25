package com.ddl.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.ddl.app.DdlApplication
import com.ddl.app.MainActivity
import com.ddl.app.R
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.WidgetStyleConfig
import com.ddl.app.domain.CountdownEngine
import com.ddl.app.domain.UrgencyTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private fun openAppPendingIntent(
    context: Context,
    requestCode: Int,
    ddlId: String? = null,
    openQuickAdd: Boolean = false,
    openAiTab: Boolean = false
): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        ddlId?.let { putExtra(MainActivity.EXTRA_DDL_ID, it) }
        if (openQuickAdd) putExtra(MainActivity.EXTRA_OPEN_QUICK_ADD, true)
        if (openAiTab) putExtra(MainActivity.EXTRA_OPEN_AI_TAB, true)
    }
    return PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/**
 * Widget 1: 2x2 Focus Hero Magazine Card with live native second-accurate Chronometer.
 */
class FocusHeroWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                val settings = app.preferences.getSettingsOnce()
                val items = app.database.ddlDao().getActiveItemsOnce()
                    .filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
                val cats = app.database.ddlDao().getCategoriesOnce().associateBy { it.id }
                val now = System.currentTimeMillis()

                appWidgetIds.forEach { widgetId ->
                    val style = settings.widgetStyles[widgetId] ?: WidgetStyleConfig(widgetId)
                    val isDark = WidgetVisuals.resolveDark(context, style.themePreference)
                    val pal = WidgetVisuals.palette(isDark)

                    val target = style.pinnedDdlId?.let { pid -> items.firstOrNull { it.id == pid } }
                        ?: items.firstOrNull { it.isPinned }
                        ?: items.minByOrNull { it.dueAtMillis }

                    val views = RemoteViews(context.packageName, R.layout.widget_focus_hero)
                    if (target == null) {
                        val bg = WidgetVisuals.renderFrostedBackdrop(isDark, style.frostedAlpha, pal.accentTeal, 360, 360)
                        views.setImageViewBitmap(R.id.widget_bg, bg)
                        views.setTextViewText(R.id.hero_tag, "DDL · 从容")
                        views.setTextViewText(R.id.hero_progress_label, "100%")
                        views.setTextViewText(R.id.hero_title, "暂无活跃死线")
                        views.setTextViewText(R.id.hero_days, "0")
                        views.setViewVisibility(R.id.hero_chronometer, View.GONE)
                        views.setViewVisibility(R.id.hero_fallback_clock, View.VISIBLE)
                        views.setTextViewText(R.id.hero_fallback_clock, "点击添加")
                        views.setTextColor(R.id.hero_tag, pal.accentTeal)
                        views.setTextColor(R.id.hero_progress_label, pal.secondaryText)
                        views.setTextColor(R.id.hero_title, pal.primaryText)
                        views.setTextColor(R.id.hero_days, pal.primaryText)
                        views.setTextColor(R.id.hero_days_unit, pal.secondaryText)
                        views.setTextColor(R.id.hero_fallback_clock, pal.accentTeal)
                        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, widgetId, openQuickAdd = true))
                    } else {
                        val b = CountdownEngine.compute(target, now)
                        val accent = pal.colorForTone(b.tone)
                        val bg = WidgetVisuals.renderFrostedBackdrop(isDark, style.frostedAlpha, accent, 360, 360)
                        val bar = WidgetVisuals.renderDualProgressBar(target.progress / 100f, b.timeElapsedRatio, accent, isDark)
                        val catName = cats[target.categoryId]?.name ?: "死线"

                        views.setImageViewBitmap(R.id.widget_bg, bg)
                        views.setImageViewBitmap(R.id.hero_progress_bar, bar)
                        views.setTextViewText(R.id.hero_tag, "DDL · $catName")
                        views.setTextViewText(R.id.hero_progress_label, "${target.progress}%")
                        views.setTextViewText(R.id.hero_title, target.title)
                        views.setTextViewText(R.id.hero_days, b.days.toString())
                        views.setTextViewText(R.id.hero_days_unit, if (b.isOverdue) "天 (逾期)" else "天")

                        views.setTextColor(R.id.hero_tag, accent)
                        views.setTextColor(R.id.hero_progress_label, pal.secondaryText)
                        views.setTextColor(R.id.hero_title, pal.primaryText)
                        views.setTextColor(R.id.hero_days, if (b.isOverdue) pal.accentCrimson else pal.primaryText)
                        views.setTextColor(R.id.hero_days_unit, pal.secondaryText)

                        val remainingMs = target.dueAtMillis - now
                        if (remainingMs > 0L) {
                            // Live real-time ticking HH:MM:SS for the remainder within the day!
                            val remainderWithinDayMs = remainingMs % 86_400_000L
                            val base = SystemClock.elapsedRealtime() + remainderWithinDayMs
                            views.setViewVisibility(R.id.hero_chronometer, View.VISIBLE)
                            views.setViewVisibility(R.id.hero_fallback_clock, View.GONE)
                            views.setChronometer(R.id.hero_chronometer, base, "%s", true)
                            views.setChronometerCountDown(R.id.hero_chronometer, true)
                            views.setTextColor(R.id.hero_chronometer, accent)
                        } else {
                            views.setViewVisibility(R.id.hero_chronometer, View.GONE)
                            views.setViewVisibility(R.id.hero_fallback_clock, View.VISIBLE)
                            views.setTextViewText(R.id.hero_fallback_clock, "已逾期 ${b.formatClockOnly()}")
                            views.setTextColor(R.id.hero_fallback_clock, pal.accentCrimson)
                        }

                        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, widgetId, ddlId = target.id))
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext as DdlApplication
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { app.preferences.removeWidgetStyle(it) }
        }
    }
}

/**
 * Widget 2: 4x2 Urgent List Stream with interactive +20% progress & Complete action buttons.
 */
class UrgentListWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_INCREMENT_PROGRESS -> {
                val ddlId = intent.getStringExtra(EXTRA_DDL_ID) ?: return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val app = context.applicationContext as DdlApplication
                        val item = app.database.ddlDao().getItemById(ddlId) ?: return@launch
                        app.repository.updateProgress(ddlId, (item.progress + 20).coerceAtMost(100))
                    } finally {
                        pending.finish()
                    }
                }
                return
            }
            ACTION_COMPLETE_DDL -> {
                val ddlId = intent.getStringExtra(EXTRA_DDL_ID) ?: return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val app = context.applicationContext as DdlApplication
                        app.repository.completeItem(ddlId)
                    } finally {
                        pending.finish()
                    }
                }
                return
            }
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                val settings = app.preferences.getSettingsOnce()
                val now = System.currentTimeMillis()
                val topItems = app.database.ddlDao().getActiveItemsOnce()
                    .filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
                    .sortedByDescending { CountdownEngine.compute(it, now).effectiveUrgencyScore }
                    .take(3)

                val rowIds = listOf(
                    RowBinding(R.id.row_1, R.id.row_1_title, R.id.row_1_meta, R.id.row_1_plus, R.id.row_1_done),
                    RowBinding(R.id.row_2, R.id.row_2_title, R.id.row_2_meta, R.id.row_2_plus, R.id.row_2_done),
                    RowBinding(R.id.row_3, R.id.row_3_title, R.id.row_3_meta, R.id.row_3_plus, R.id.row_3_done)
                )

                appWidgetIds.forEach { widgetId ->
                    val style = settings.widgetStyles[widgetId] ?: WidgetStyleConfig(widgetId)
                    val isDark = WidgetVisuals.resolveDark(context, style.themePreference)
                    val pal = WidgetVisuals.palette(isDark)
                    val topTone = topItems.firstOrNull()?.let { CountdownEngine.compute(it, now).tone } ?: UrgencyTone.CALM

                    val views = RemoteViews(context.packageName, R.layout.widget_urgent_list)
                    views.setImageViewBitmap(
                        R.id.widget_bg,
                        WidgetVisuals.renderFrostedBackdrop(isDark, style.frostedAlpha, pal.colorForTone(topTone), 640, 320)
                    )
                    views.setTextColor(R.id.urgent_header, pal.secondaryText)
                    views.setTextColor(R.id.urgent_add_btn, pal.accentTeal)
                    views.setTextColor(R.id.urgent_empty, pal.mutedText)
                    views.setOnClickPendingIntent(R.id.urgent_add_btn, openAppPendingIntent(context, widgetId + 9000, openQuickAdd = true))
                    views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, widgetId + 8000))

                    if (topItems.isEmpty()) {
                        views.setViewVisibility(R.id.urgent_empty, View.VISIBLE)
                        rowIds.forEach { views.setViewVisibility(it.container, View.GONE) }
                    } else {
                        views.setViewVisibility(R.id.urgent_empty, View.GONE)
                        rowIds.forEachIndexed { idx, rb ->
                            val item = topItems.getOrNull(idx)
                            if (item == null) {
                                views.setViewVisibility(rb.container, View.GONE)
                            } else {
                                val b = CountdownEngine.compute(item, now)
                                val accent = pal.colorForTone(b.tone)
                                views.setViewVisibility(rb.container, View.VISIBLE)
                                views.setTextViewText(rb.title, item.title)
                                val prefix = if (b.isOverdue) "逾期 " else "剩 "
                                views.setTextViewText(rb.meta, "$prefix${b.formatPrimaryCompact()} · 进度 ${item.progress}%")
                                views.setTextColor(rb.title, pal.primaryText)
                                views.setTextColor(rb.meta, accent)
                                views.setTextColor(rb.plusBtn, pal.accentTeal)
                                views.setTextColor(rb.doneBtn, pal.accentTeal)

                                views.setOnClickPendingIntent(
                                    rb.container,
                                    openAppPendingIntent(context, widgetId * 10 + idx + 1, ddlId = item.id)
                                )
                                views.setOnClickPendingIntent(
                                    rb.plusBtn,
                                    actionBroadcastIntent(context, ACTION_INCREMENT_PROGRESS, item.id, widgetId * 100 + idx)
                                )
                                views.setOnClickPendingIntent(
                                    rb.doneBtn,
                                    actionBroadcastIntent(context, ACTION_COMPLETE_DDL, item.id, widgetId * 100 + idx + 50)
                                )
                            }
                        }
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun actionBroadcastIntent(context: Context, action: String, ddlId: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, UrgentListWidgetProvider::class.java).apply {
            this.action = action
            putExtra(EXTRA_DDL_ID, ddlId)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private data class RowBinding(
        val container: Int,
        val title: Int,
        val meta: Int,
        val plusBtn: Int,
        val doneBtn: Int
    )

    companion object {
        const val ACTION_INCREMENT_PROGRESS = "com.ddl.app.widget.ACTION_INCREMENT_PROGRESS"
        const val ACTION_COMPLETE_DDL = "com.ddl.app.widget.ACTION_COMPLETE_DDL"
        const val EXTRA_DDL_ID = "extra_widget_ddl_id"
    }
}

/**
 * Widget 3: 4x2 AI Pressure Dashboard with custom high-DPI Gauge Ring + Daily Headline + Live Top Countdown.
 */
class AiPressureWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TRIGGER_AI_REFRESH) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val app = context.applicationContext as DdlApplication
                    app.repository.runAiAnalysis("桌面小组件一键刷新")
                } finally {
                    pending.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                val settings = app.preferences.getSettingsOnce()
                val snapshot = app.database.ddlDao().getLatestAiSnapshot()
                val now = System.currentTimeMillis()
                val topDdl = app.database.ddlDao().getActiveItemsOnce()
                    .filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
                    .minByOrNull { it.dueAtMillis }

                val score = snapshot?.pressureScore ?: 12
                val stress = snapshot?.stressLevelEnum ?: StressLevel.CALM

                appWidgetIds.forEach { widgetId ->
                    val style = settings.widgetStyles[widgetId] ?: WidgetStyleConfig(widgetId)
                    val isDark = WidgetVisuals.resolveDark(context, style.themePreference)
                    val pal = WidgetVisuals.palette(isDark)
                    val accent = pal.colorForStress(stress)

                    val views = RemoteViews(context.packageName, R.layout.widget_ai_pressure)
                    views.setImageViewBitmap(
                        R.id.widget_bg,
                        WidgetVisuals.renderFrostedBackdrop(isDark, style.frostedAlpha, accent, 640, 320)
                    )
                    views.setImageViewBitmap(
                        R.id.ai_gauge_image,
                        WidgetVisuals.renderPressureGauge(score, stress, isDark)
                    )

                    views.setTextViewText(R.id.ai_widget_badge, "DDL · ${snapshot?.providerLabel ?: "AI 参谋"}")
                    views.setTextViewText(R.id.ai_headline, snapshot?.headline ?: "点击打开 AI 态势研判")
                    views.setTextColor(R.id.ai_widget_badge, accent)
                    views.setTextColor(R.id.ai_refresh_btn, pal.accentTeal)
                    views.setTextColor(R.id.ai_headline, pal.primaryText)
                    views.setTextColor(R.id.ai_top_task, pal.secondaryText)
                    views.setTextColor(R.id.ai_top_chrono, accent)

                    if (topDdl != null) {
                        val remaining = topDdl.dueAtMillis - now
                        views.setTextViewText(R.id.ai_top_task, "焦点：${topDdl.title} (${topDdl.progress}%)")
                        if (remaining > 0L) {
                            val days = remaining / 86_400_000L
                            val remDay = remaining % 86_400_000L
                            views.setViewVisibility(R.id.ai_top_chrono, View.VISIBLE)
                            views.setChronometer(
                                R.id.ai_top_chrono,
                                SystemClock.elapsedRealtime() + remDay,
                                if (days > 0) "${days}天 %s" else "%s",
                                true
                            )
                            views.setChronometerCountDown(R.id.ai_top_chrono, true)
                        } else {
                            views.setViewVisibility(R.id.ai_top_chrono, View.GONE)
                        }
                    } else {
                        views.setTextViewText(R.id.ai_top_task, "当前无未完成死线")
                        views.setViewVisibility(R.id.ai_top_chrono, View.GONE)
                    }

                    views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context, widgetId + 3000, openAiTab = true))
                    val refreshIntent = Intent(context, AiPressureWidgetProvider::class.java).apply {
                        action = ACTION_TRIGGER_AI_REFRESH
                    }
                    views.setOnClickPendingIntent(
                        R.id.ai_refresh_btn,
                        PendingIntent.getBroadcast(
                            context,
                            widgetId + 3500,
                            refreshIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER_AI_REFRESH = "com.ddl.app.widget.ACTION_TRIGGER_AI_REFRESH"
    }
}

/**
 * Widget 4: 4x4 Panoramic Scrollable Wall with AI Status Strip + Quick-Add + ListView.
 */
class PanoramicWallWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DdlApplication
                val settings = app.preferences.getSettingsOnce()
                val snapshot = app.database.ddlDao().getLatestAiSnapshot()
                val stress = snapshot?.stressLevelEnum ?: StressLevel.CALM

                appWidgetIds.forEach { widgetId ->
                    val style = settings.widgetStyles[widgetId] ?: WidgetStyleConfig(widgetId)
                    val isDark = WidgetVisuals.resolveDark(context, style.themePreference)
                    val pal = WidgetVisuals.palette(isDark)
                    val accent = pal.colorForStress(stress)

                    val views = RemoteViews(context.packageName, R.layout.widget_panoramic_wall)
                    views.setImageViewBitmap(
                        R.id.widget_bg,
                        WidgetVisuals.renderFrostedBackdrop(isDark, style.frostedAlpha, accent, 640, 640)
                    )
                    views.setTextColor(R.id.pano_title, pal.primaryText)
                    views.setTextColor(R.id.pano_ai_bar, accent)
                    views.setTextColor(R.id.pano_add_btn, pal.accentTeal)
                    views.setTextColor(R.id.pano_empty_view, pal.mutedText)

                    val aiLine = snapshot?.let { "AI 压力 ${it.pressureScore} (${it.stressLevelEnum.label}) · ${it.headline}" }
                        ?: "AI 参谋就绪 · 点击查看全貌"
                    views.setTextViewText(R.id.pano_ai_bar, aiLine)

                    val serviceIntent = Intent(context, PanoramicListRemoteViewsService::class.java).apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        putExtra("is_dark", isDark)
                        data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                    }
                    views.setRemoteAdapter(R.id.pano_list_view, serviceIntent)
                    views.setEmptyView(R.id.pano_list_view, R.id.pano_empty_view)

                    val itemClickTemplate = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val templatePi = PendingIntent.getActivity(
                        context,
                        widgetId + 6000,
                        itemClickTemplate,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    views.setPendingIntentTemplate(R.id.pano_list_view, templatePi)
                    views.setOnClickPendingIntent(R.id.pano_add_btn, openAppPendingIntent(context, widgetId + 6500, openQuickAdd = true))
                    views.setOnClickPendingIntent(R.id.pano_ai_bar, openAppPendingIntent(context, widgetId + 6600, openAiTab = true))

                    appWidgetManager.updateAppWidget(widgetId, views)
                    appWidgetManager.notifyAppWidgetViewDataChanged(widgetId, R.id.pano_list_view)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class PanoramicListRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val isDark = intent.getBooleanExtra("is_dark", true)
        return PanoramicListFactory(applicationContext, isDark)
    }
}

private class PanoramicListFactory(
    private val context: Context,
    private val isDark: Boolean
) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<DdlItem> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        runBlocking {
            val app = context.applicationContext as DdlApplication
            val now = System.currentTimeMillis()
            items = app.database.ddlDao().getActiveItemsOnce()
                .filter { !it.isCompleted }
                .sortedByDescending { CountdownEngine.compute(it, now).effectiveUrgencyScore }
        }
    }

    override fun onDestroy() { items = emptyList() }
    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_panoramic_row)
        val item = items.getOrNull(position) ?: return views
        val pal = WidgetVisuals.palette(isDark)
        val b = CountdownEngine.compute(item, System.currentTimeMillis())
        val accent = pal.colorForTone(b.tone)

        views.setTextViewText(R.id.pano_row_title, item.title)
        val countdownStr = when {
            b.isCountUp -> "已 ${b.days}天"
            b.isOverdue -> "逾期 ${b.days}天"
            b.days > 0 -> "${b.days}天 ${b.hours}时"
            else -> "${b.hours}时 ${b.minutes}分"
        }
        views.setTextViewText(R.id.pano_row_countdown, countdownStr)
        views.setTextViewText(R.id.pano_row_sub, "进度 ${item.progress}% · ${item.aiRiskNote.ifBlank { item.modeEnum.label }}")

        views.setTextColor(R.id.pano_row_title, pal.primaryText)
        views.setTextColor(R.id.pano_row_countdown, accent)
        views.setTextColor(R.id.pano_row_sub, pal.secondaryText)

        val fillIn = Intent().apply {
            putExtra(MainActivity.EXTRA_DDL_ID, item.id)
        }
        views.setOnClickFillInIntent(R.id.pano_row_root, fillIn)
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id.hashCode().toLong()
    override fun hasStableIds(): Boolean = true
}
