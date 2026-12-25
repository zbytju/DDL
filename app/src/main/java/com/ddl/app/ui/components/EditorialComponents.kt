package com.ddl.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddl.app.data.model.StressLevel
import com.ddl.app.domain.CountdownBreakdown
import com.ddl.app.ui.theme.LocalDdlColors
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ambient luminous editorial backdrop that subtly shifts color temperature with user stress level.
 */
@Composable
fun LuminousEditorialBackdrop(
    stressLevel: StressLevel,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    val (accentA, accentB) = colors.accentForStress(stressLevel)
    val glowAlpha = if (colors.isDark) 0.17f else 0.14f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.canvasStart, colors.canvasEnd)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentA.copy(alpha = glowAlpha), Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.08f),
                radius = size.width * 0.78f
            ),
            radius = size.width * 0.78f,
            center = Offset(size.width * 0.12f, size.height * 0.08f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentB.copy(alpha = glowAlpha * 0.85f), Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.42f),
                radius = size.width * 0.68f
            ),
            radius = size.width * 0.68f,
            center = Offset(size.width * 0.90f, size.height * 0.42f)
        )
    }
}

/**
 * Signature frosted glass card with specular linear hairline border.
 */
@Composable
fun FrostedGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    elevated: Boolean = false,
    accentBorderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDdlColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val surfaceColor = if (elevated) colors.glassElevated else colors.glassSurface
    val borderBrush = if (accentBorderColor != null) {
        Brush.linearGradient(
            listOf(accentBorderColor.copy(alpha = 0.55f), colors.glassBorderBottom)
        )
    } else {
        Brush.linearGradient(
            listOf(colors.glassBorderTop, colors.glassBorderBottom)
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(surfaceColor)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content
    )
}

/**
 * Editorial tabular countdown block accurate to the second.
 */
@Composable
fun LiveSecondCountdownBlock(
    breakdown: CountdownBreakdown,
    isHero: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    val (accentStart, accentEnd) = colors.accentPair(breakdown.tone)

    val statusPrefix = when {
        breakdown.isCountUp -> "已走过"
        breakdown.isOverdue -> "已逾期"
        else -> "剩余"
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (breakdown.days > 0 || isHero) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = breakdown.days.toString(),
                    style = if (isHero) {
                        MaterialTheme.typography.displayLarge.copy(
                            fontSize = 48.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        MaterialTheme.typography.displayMedium.copy(fontSize = 26.sp)
                    },
                    color = if (breakdown.isOverdue) accentStart else colors.inkPrimary
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "天",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(bottom = if (isHero) 8.dp else 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accentStart.copy(alpha = if (colors.isDark) 0.18f else 0.11f))
                .padding(horizontal = if (isHero) 10.dp else 8.dp, vertical = if (isHero) 5.dp else 3.dp)
        ) {
            Text(
                text = breakdown.formatClockOnly(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isHero) 17.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (colors.isDark) accentEnd else accentStart
            )
        }

        if (!isHero) {
            Text(
                text = statusPrefix,
                style = MaterialTheme.typography.labelSmall,
                color = if (breakdown.isOverdue) accentStart else colors.inkMuted,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
    }
}

/**
 * Dual Progress Ribbon comparing Time Elapsed vs User Completion Progress.
 */
@Composable
fun DualProgressRibbon(
    timeElapsedRatio: Float,
    workProgressPercent: Int,
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    val workRatio = (workProgressPercent.coerceIn(0, 100)) / 100f
    val elapsedPct = (timeElapsedRatio * 100f).roundToInt().coerceIn(0, 100)
    val lagging = (timeElapsedRatio - workRatio) > 0.18f && workProgressPercent < 100

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentStart)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "完成进度 $workProgressPercent%",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkPrimary
                )
                if (lagging) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "· 落后时间线",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.criticalStart
                    )
                }
            }
            Text(
                text = "时间已过 $elapsedPct%",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted
            )
        }
        Spacer(Modifier.height(6.dp))
        // Work progress bar (bold gradient)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.trackSubtle)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(workRatio.coerceIn(0f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.horizontalGradient(listOf(accentStart, accentEnd)))
            )
        }
        Spacer(Modifier.height(4.dp))
        // Time elapsed hairline bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.trackSubtle)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(timeElapsedRatio.coerceIn(0f, 1f))
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.inkMuted.copy(alpha = 0.6f))
            )
        }
    }
}

/**
 * Animated Luxury Pressure Chronometer Gauge (0..100).
 */
@Composable
fun PressureGaugeArc(
    score: Int,
    stressLevel: StressLevel,
    size: Dp = 156.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalDdlColors.current
    val (accentStart, accentEnd) = colors.accentForStress(stressLevel)
    val animProgress = remember { Animatable(0f) }

    LaunchedEffect(score) {
        animProgress.animateTo(
            targetValue = (score.coerceIn(0, 100)) / 100f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
        )
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 12.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Background track (240 degree arc)
            drawArc(
                color = colors.trackSubtle,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Luminous active arc
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to accentStart,
                    0.5f to accentEnd,
                    1.0f to accentStart
                ),
                startAngle = 150f,
                sweepAngle = 240f * animProgress.value,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 40.sp
                ),
                color = colors.inkPrimary
            )
            Text(
                text = stressLevel.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (colors.isDark) accentEnd else accentStart
            )
        }
    }
}

private data class ConfettiParticle(
    val angleRad: Double,
    val speed: Float,
    val size: Float,
    val color: Color,
    val spin: Float
)

/**
 * Lightweight 60fps/120fps Canvas confetti celebration triggered when completing a DDL.
 */
@Composable
fun ConfettiBurstOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier
) {
    if (triggerKey <= 0) return
    val progress = remember(triggerKey) { Animatable(0f) }
    val particles = remember(triggerKey) {
        val palette = listOf(
            Color(0xFF0EA5A4),
            Color(0xFF38BDF8),
            Color(0xFFF59E0B),
            Color(0xFFFB7185),
            Color(0xFFA78BFA),
            Color(0xFF34D399)
        )
        List(44) {
            ConfettiParticle(
                angleRad = Random.nextDouble(-Math.PI, 0.0),
                speed = Random.nextFloat() * 680f + 260f,
                size = Random.nextFloat() * 10f + 6f,
                color = palette[it % palette.size],
                spin = Random.nextFloat() * 8f - 4f
            )
        }
    }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 1250, easing = LinearEasing))
    }

    if (progress.value < 1f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val t = progress.value
            val originX = size.width * 0.5f
            val originY = size.height * 0.42f
            val gravity = 1150f
            val alpha = (1f - t).coerceIn(0f, 1f)

            particles.forEach { p ->
                val dx = (cos(p.angleRad) * p.speed * t).toFloat()
                val dy = (sin(p.angleRad) * p.speed * t + 0.5f * gravity * t * t).toFloat()
                drawCircle(
                    color = p.color.copy(alpha = alpha),
                    radius = p.size * (1f - t * 0.35f),
                    center = Offset(originX + dx, originY + dy)
                )
            }
        }
    }
}
