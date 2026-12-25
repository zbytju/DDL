package com.ddl.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.ddl.app.R
import com.ddl.app.data.model.StressLevel
import com.ddl.app.data.model.ThemePreference
import com.ddl.app.data.model.WidgetStyleConfig
import com.ddl.app.domain.UrgencyTone

data class WidgetPalette(
    val isDark: Boolean,
    val primaryText: Int,
    val secondaryText: Int,
    val mutedText: Int,
    val accentTeal: Int,
    val accentAmber: Int,
    val accentCrimson: Int
) {
    fun colorForTone(tone: UrgencyTone): Int = when (tone) {
        UrgencyTone.CRITICAL -> accentCrimson
        UrgencyTone.CAUTION -> accentAmber
        UrgencyTone.CALM -> accentTeal
    }

    fun colorForStress(stress: StressLevel): Int = when (stress) {
        StressLevel.CRITICAL -> accentCrimson
        StressLevel.HIGH -> accentAmber
        StressLevel.MODERATE -> Color.parseColor("#38BDF8")
        StressLevel.CALM -> accentTeal
    }
}

object WidgetVisuals {

    fun resolveDark(context: Context, themePreference: ThemePreference): Boolean {
        return when (themePreference) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.SYSTEM -> {
                val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun palette(isDark: Boolean): WidgetPalette {
        return if (isDark) {
            WidgetPalette(
                isDark = true,
                primaryText = Color.parseColor("#F4F6FA"),
                secondaryText = Color.parseColor("#A0AEC0"),
                mutedText = Color.parseColor("#64748B"),
                accentTeal = Color.parseColor("#2DD4BF"),
                accentAmber = Color.parseColor("#FBBF24"),
                accentCrimson = Color.parseColor("#FB7185")
            )
        } else {
            WidgetPalette(
                isDark = false,
                primaryText = Color.parseColor("#10131A"),
                secondaryText = Color.parseColor("#475569"),
                mutedText = Color.parseColor("#64748B"),
                accentTeal = Color.parseColor("#0D9488"),
                accentAmber = Color.parseColor("#D97706"),
                accentCrimson = Color.parseColor("#DC2626")
            )
        }
    }

    /**
     * Renders an Editorial Luxury frosted-glass rounded backdrop with customizable opacity & specular border.
     */
    fun renderFrostedBackdrop(
        isDark: Boolean,
        frostedAlpha: Float,
        accentColor: Int,
        widthPx: Int = 520,
        heightPx: Int = 280
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val alphaByte = (frostedAlpha.coerceIn(0.30f, 0.98f) * 255).toInt()
        val rect = RectF(2f, 2f, widthPx - 2f, heightPx - 2f)
        val radius = 44f

        val baseTop = if (isDark) Color.argb(alphaByte, 18, 23, 34) else Color.argb(alphaByte, 250, 249, 246)
        val baseBottom = if (isDark) Color.argb(alphaByte, 12, 16, 25) else Color.argb(alphaByte, 239, 243, 248)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), baseTop, baseBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        // Subtle luminous corner tint
        val tintAlpha = if (isDark) 42 else 28
        val tintColor = Color.argb(tintAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, widthPx * 0.65f, heightPx * 0.65f, tintColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(rect, radius, radius, tintPaint)

        // Specular hairline rim
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                0f, 0f, widthPx.toFloat(), heightPx.toFloat(),
                if (isDark) Color.argb(80, 255, 255, 255) else Color.argb(230, 255, 255, 255),
                if (isDark) Color.argb(24, 255, 255, 255) else Color.argb(36, 15, 23, 42),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
        return bmp
    }

    /**
     * Renders a crisp dual progress ribbon (user progress bar + elapsed time hairline).
     */
    fun renderDualProgressBar(
        workRatio: Float,
        timeRatio: Float,
        accentColor: Int,
        isDark: Boolean
    ): Bitmap {
        val w = 420
        val h = 28
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val trackColor = if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(28, 15, 23, 42)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }

        // Top bar: User completion progress
        canvas.drawRoundRect(RectF(0f, 2f, w.toFloat(), 14f), 6f, 6f, trackPaint)
        val workW = (w * workRatio.coerceIn(0f, 1f)).coerceAtLeast(if (workRatio > 0f) 12f else 0f)
        if (workW > 0f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            canvas.drawRoundRect(RectF(0f, 2f, workW, 14f), 6f, 6f, fillPaint)
        }

        // Bottom hairline: Elapsed time
        canvas.drawRoundRect(RectF(0f, 20f, w.toFloat(), 26f), 3f, 3f, trackPaint)
        val timeW = (w * timeRatio.coerceIn(0f, 1f)).coerceAtLeast(if (timeRatio > 0f) 8f else 0f)
        if (timeW > 0f) {
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.argb(140, 203, 213, 225) else Color.argb(130, 71, 85, 105)
            }
            canvas.drawRoundRect(RectF(0f, 20f, timeW, 26f), 3f, 3f, timePaint)
        }
        return bmp
    }

    /**
     * Renders a high-DPI circular AI Pressure Gauge bitmap for the 4x2 AI Pressure Widget.
     */
    fun renderPressureGauge(
        score: Int,
        stressLevel: StressLevel,
        isDark: Boolean
    ): Bitmap {
        val size = 240
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pal = palette(isDark)
        val accent = pal.colorForStress(stressLevel)
        val stroke = 20f
        val rect = RectF(stroke, stroke, size - stroke, size - stroke)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(30, 15, 23, 42)
        }
        canvas.drawArc(rect, 150f, 240f, false, trackPaint)

        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = accent
        }
        canvas.drawArc(rect, 150f, 240f * (score.coerceIn(0, 100) / 100f), false, activePaint)

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.primaryText
            textSize = 68f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(score.toString(), size / 2f, size * 0.56f, numPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(stressLevel.label, size / 2f, size * 0.75f, labelPaint)
        return bmp
    }
}

object WidgetRefresher {
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val providers = listOf(
            FocusHeroWidgetProvider::class.java,
            UrgentListWidgetProvider::class.java,
            AiPressureWidgetProvider::class.java,
            PanoramicWallWidgetProvider::class.java
        )
        providers.forEach { cls ->
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, cls).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
                if (cls == PanoramicWallWidgetProvider::class.java) {
                    manager.notifyAppWidgetViewDataChanged(ids, R.id.pano_list_view)
                }
            }
        }
    }
}
