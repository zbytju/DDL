package com.ddl.app.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.ddl.app.data.model.DdlCategory
import com.ddl.app.data.model.DdlItem
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Generates high-resolution Editorial Luxury frosted-glass countdown share cards (1080x1350).
 */
object PosterGenerator {

    fun generateSharePoster(
        context: Context,
        item: DdlItem,
        category: DdlCategory?,
        nowMillis: Long,
        aiQuote: String?
    ): File {
        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val breakdown = CountdownEngine.compute(item, nowMillis)

        val (accentStart, accentEnd) = when (breakdown.tone) {
            UrgencyTone.CRITICAL -> Color.parseColor("#DC2626") to Color.parseColor("#FB7185")
            UrgencyTone.CAUTION -> Color.parseColor("#D97706") to Color.parseColor("#F59E0B")
            UrgencyTone.CALM -> Color.parseColor("#0EA5A4") to Color.parseColor("#38BDF8")
        }

        // 1. Deep Obsidian Editorial Background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#0A0D14"),
                    Color.parseColor("#111725"),
                    Color.parseColor("#0D1018")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Ambient luminous radial halos
        val topGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.22f, height * 0.18f, 520f,
                intArrayOf((accentStart and 0x00FFFFFF) or 0x45000000, Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(width * 0.22f, height * 0.18f, 520f, topGlow)

        val bottomGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.84f, height * 0.80f, 460f,
                intArrayOf((accentEnd and 0x00FFFFFF) or 0x35000000, Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(width * 0.84f, height * 0.80f, 460f, bottomGlow)

        // 3. Main Frosted Glass Card
        val cardRect = RectF(76f, 110f, width - 76f, height - 130f)
        val glassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1CFFFFFF")
        }
        canvas.drawRoundRect(cardRect, 52f, 52f, glassFill)

        val glassBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                Color.parseColor("#55FFFFFF"), Color.parseColor("#18FFFFFF"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, 52f, 52f, glassBorder)

        // 4. Editorial Masthead & Category Pill
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 30f
            letterSpacing = 0.28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("DDL · EDITION", 136f, 200f, brandPaint)

        val catText = category?.name ?: "死线倒数"
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (accentStart and 0x00FFFFFF) or 0x30000000
        }
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentEnd
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val pillW = pillTextPaint.measureText(catText) + 56f
        val pillRect = RectF(width - 136f - pillW, 162f, width - 136f, 214f)
        canvas.drawRoundRect(pillRect, 26f, 26f, pillPaint)
        canvas.drawText(catText, pillRect.left + 28f, 198f, pillTextPaint)

        // 5. Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 62f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val titleLines = wrapText(item.title, titlePaint, width - 272f).take(2)
        var cursorY = 330f
        titleLines.forEach { line ->
            canvas.drawText(line, 136f, cursorY, titlePaint)
            cursorY += 78f
        }

        // Due date subtitle
        val dueFmt = DateTimeFormatter.ofPattern("yyyy.MM.dd · HH:mm")
            .withZone(ZoneId.systemDefault())
        val dueSubtitle = buildString {
            append(if (breakdown.isCountUp) "起始于 " else "截止于 ")
            append(dueFmt.format(Instant.ofEpochMilli(item.dueAtMillis)))
            if (item.isLunar) {
                val ld = LunarCalendarEngine.solarToLunar(
                    Instant.ofEpochMilli(item.dueAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                )
                append(" · ${ld.formatChinese()}")
            }
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 30f
        }
        canvas.drawText(dueSubtitle, 136f, cursorY + 12f, subPaint)

        // 6. Oversized Hero Countdown Numerals
        val numColorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 186f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            shader = LinearGradient(
                136f, 520f, width - 136f, 760f,
                accentEnd, Color.WHITE, Shader.TileMode.CLAMP
            )
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val statusLabel = when {
            breakdown.isCountUp -> "已走过"
            breakdown.isOverdue -> "已逾期"
            else -> "剩余倒计时"
        }
        val statusLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentEnd
            textSize = 30f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(statusLabel, 136f, 575f, statusLabelPaint)

        val daysNum = breakdown.days.toString()
        canvas.drawText(daysNum, 132f, 755f, numColorPaint)
        val daysWidth = numColorPaint.measureText(daysNum)
        canvas.drawText("DAYS", 150f + daysWidth, 745f, unitPaint)

        val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 64f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(breakdown.formatClockOnly(), 136f, 845f, clockPaint)

        // 7. Dual Progress Bars (Time Elapsed vs Completion Progress)
        val barLeft = 136f
        val barRight = width - 136f
        val barWidth = barRight - barLeft

        drawDualBar(
            canvas, barLeft, 940f, barWidth,
            "完成进度", "${item.progress}%",
            item.progress / 100f, accentStart, accentEnd
        )
        drawDualBar(
            canvas, barLeft, 1025f, barWidth,
            "时间流逝", "${(breakdown.timeElapsedRatio * 100).roundToInt()}%",
            breakdown.timeElapsedRatio, Color.parseColor("#475569"), Color.parseColor("#94A3B8")
        )

        // 8. AI Insight Footer Quote
        val quote = aiQuote?.takeIf { it.isNotBlank() }
            ?: "把时间可视化，把压力转化为清晰的下一步行动。"
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 28f
        }
        val quoteLines = wrapText("“$quote”", quotePaint, barWidth).take(2)
        var qy = 1135f
        quoteLines.forEach { l ->
            canvas.drawText(l, barLeft, qy, quotePaint)
            qy += 40f
        }

        val dir = File(context.cacheDir, "posters").apply { mkdirs() }
        val file = File(dir, "ddl_poster_${item.id.take(8)}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
        }
        bitmap.recycle()
        return file
    }

    private fun drawDualBar(
        canvas: Canvas,
        left: Float,
        y: Float,
        width: Float,
        label: String,
        valueText: String,
        ratio: Float,
        startColor: Int,
        endColor: Int
    ) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 26f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(label, left, y - 16f, labelPaint)
        canvas.drawText(valueText, left + width, y - 16f, valPaint)

        val track = RectF(left, y, left + width, y + 14f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#24FFFFFF")
        }
        canvas.drawRoundRect(track, 7f, 7f, trackPaint)

        val clamped = ratio.coerceIn(0.02f, 1f)
        val fill = RectF(left, y, left + width * clamped, y + 14f)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(left, y, left + width, y, startColor, endColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(fill, 7f, 7f, fillPaint)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (ch in text) {
            if (ch == '\n') {
                lines += current.toString()
                current = StringBuilder()
                continue
            }
            val candidate = current.toString() + ch
            if (paint.measureText(candidate) > maxWidth && current.isNotEmpty()) {
                lines += current.toString()
                current = StringBuilder(ch.toString())
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }
}
