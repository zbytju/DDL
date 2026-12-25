package com.ddl.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ddl.app.DdlApplication
import com.ddl.app.data.model.DdlItem
import com.ddl.app.data.model.DdlMode
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.data.model.WidgetStyleConfig
import com.ddl.app.ui.components.FrostedGlassCard
import com.ddl.app.ui.components.LuminousEditorialBackdrop
import com.ddl.app.ui.theme.DdlTheme
import com.ddl.app.ui.theme.LocalDdlColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class WidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = applicationContext as DdlApplication

        setContent {
            val scope = rememberCoroutineScope()
            var themePref by remember { mutableStateOf(ThemePreference.SYSTEM) }
            var frostedAlpha by remember { mutableFloatStateOf(0.84f) }
            var pinnedDdlId by remember { mutableStateOf<String?>(null) }
            var candidateItems by remember { mutableStateOf<List<DdlItem>>(emptyList()) }

            LaunchedEffect(Unit) {
                val settings = app.preferences.getSettingsOnce()
                settings.widgetStyles[appWidgetId]?.let { existing ->
                    themePref = existing.themePreference
                    frostedAlpha = existing.frostedAlpha
                    pinnedDdlId = existing.pinnedDdlId
                }
                candidateItems = app.database.ddlDao().getActiveItemsOnce()
                    .filter { it.modeEnum == DdlMode.DEADLINE && !it.isCompleted }
            }

            DdlTheme(themePreference = themePref) {
                val colors = LocalDdlColors.current
                Box(modifier = Modifier.fillMaxSize()) {
                    LuminousEditorialBackdrop(stressLevel = StressLevel.CALM)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("定制 DDL 桌面小组件", style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)
                        Text("配置液态磨砂不透明度、深浅主题以及焦点绑定任务", style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)

                        FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp, elevated = true) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("小组件主题", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ThemePreference.entries.forEach { tp ->
                                        val active = themePref == tp
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (active) colors.inkPrimary else colors.trackSubtle)
                                                .clickable { themePref = tp }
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

                                Text(
                                    "液态磨砂不透明度：${(frostedAlpha * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.inkPrimary
                                )
                                Slider(
                                    value = frostedAlpha,
                                    onValueChange = { frostedAlpha = it },
                                    valueRange = 0.35f..0.96f
                                )
                            }
                        }

                        if (candidateItems.isNotEmpty()) {
                            FrostedGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("2×2 焦点卡绑定任务（可选）", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (pinnedDdlId == null) colors.calmStart.copy(alpha = 0.2f) else colors.trackSubtle)
                                            .clickable { pinnedDdlId = null }
                                            .padding(12.dp)
                                    ) {
                                        Text("自动追踪最紧迫 / 置顶 DDL", style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                                    }
                                    candidateItems.take(6).forEach { item ->
                                        val active = pinnedDdlId == item.id
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (active) colors.calmStart.copy(alpha = 0.2f) else colors.trackSubtle)
                                                .clickable { pinnedDdlId = item.id }
                                                .padding(12.dp)
                                        ) {
                                            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = colors.inkPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    app.preferences.saveWidgetStyle(
                                        WidgetStyleConfig(
                                            widgetId = appWidgetId,
                                            themePreference = themePref,
                                            frostedAlpha = frostedAlpha,
                                            pinnedDdlId = pinnedDdlId
                                        )
                                    )
                                    WidgetRefresher.refreshAll(this@WidgetConfigureActivity)
                                    val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                    setResult(RESULT_OK, resultValue)
                                    finish()
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text("应用并添加到桌面")
                        }
                    }
                }
            }
        }
    }
}
