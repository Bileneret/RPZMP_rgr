package ua.kpi.iot_lighting.rgr.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ua.kpi.iot_lighting.rgr.ui.theme.OutlineSubtle
import ua.kpi.iot_lighting.rgr.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.ln
import kotlin.math.min

/**
 * Користувацькі Canvas-компоненти для даних сенсорів (ПЗ20).
 *
 * Усі вони приймають колір і масштаб як параметри, тому один компонент
 * використовується і в картках, і в демонстраційному налаштуванні.
 */

/** Міні-графік останніх значень сенсора. */
@Composable
fun SensorSparkline(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    lineWidth: Dp = 2.dp,
    fill: Boolean = true,
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minValue = values.min()
        val maxValue = values.max()
        val span = (maxValue - minValue).takeIf { it > 0.0001f } ?: 1f
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = size.width * index / (values.size - 1)
            val y = size.height - (value - minValue) / span * size.height * 0.9f - size.height * 0.05f
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        if (fill) {
            val area = Path().apply {
                addPath(path)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.28f), Color.Transparent),
                ),
            )
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = lineWidth.toPx(), cap = StrokeCap.Round),
        )
    }
}

/**
 * Індикатор нахилу: бульбашка зміщується за акселерометром.
 *
 * @param x прискорення по X, м/с²
 * @param y прискорення по Y, м/с²
 * @param scale множник зміщення (0.6…1.4)
 */
@Composable
fun TiltBubble(
    x: Float,
    y: Float,
    color: Color,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
) {
    val targetX = (x / GRAVITY).coerceIn(-1f, 1f)
    val targetY = (y / GRAVITY).coerceIn(-1f, 1f)
    val animatedX by animateFloatAsState(targetX, tween(220), label = "tiltX")
    val animatedY by animateFloatAsState(targetY, tween(220), label = "tiltY")

    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f - 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = OutlineSubtle, radius = radius, style = Stroke(2f))
        drawCircle(color = OutlineSubtle.copy(alpha = 0.45f), radius = radius * 0.62f, style = Stroke(1f))
        drawLine(
            color = OutlineSubtle,
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1f,
        )
        drawLine(
            color = OutlineSubtle,
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1f,
        )
        val bubbleRadius = radius * 0.17f
        val travel = (radius - bubbleRadius) * scale.coerceIn(0.3f, 1.6f)
        val bubbleCenter = Offset(
            center.x + animatedX * travel,
            center.y - animatedY * travel,
        )
        drawCircle(color = color.copy(alpha = 0.18f), radius = bubbleRadius * 1.6f)
        drawCircle(color = color, radius = bubbleRadius)
        drawCircle(color = Color.Black.copy(alpha = 0.25f), radius = bubbleRadius * 0.35f)
    }
}

/** Кругова шкала зі значенням у центрі. */
@Composable
fun RadialGauge(
    value: Float,
    maxValue: Float,
    unit: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    logarithmic: Boolean = false,
) {
    // Освітленість змінюється від одиниць до тисяч люксів, тому для неї
    // логарифмічна шкала читабельніша за лінійну.
    val target = if (logarithmic) {
        (ln(value.coerceAtLeast(0f) + 1f) / ln(maxValue + 1f)).coerceIn(0f, 1f)
    } else {
        (value / maxValue).coerceIn(0f, 1f)
    }
    val progress by animateFloatAsState(target, tween(320), label = "gauge")
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = size.minDimension * 0.08f
            val inset = strokeWidth
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(
                color = OutlineSubtle,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = START_ANGLE,
                sweepAngle = SWEEP_ANGLE * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatValue(value),
                style = MaterialTheme.typography.headlineMedium,
                color = color,
            )
            Text(
                text = "$unit · $label",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Компас: стрілка показує азимут магнітометра. */
@Composable
fun VectorCompass(
    azimuthDeg: Float,
    color: Color,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
) {
    val animatedAzimuth by animateFloatAsState(azimuthDeg, tween(260), label = "azimuth")
    Canvas(modifier = modifier) {
        val radius = min(size.width, size.height) / 2f - 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = OutlineSubtle, radius = radius, style = Stroke(2f))
        for (step in 0 until 8) {
            val angle = Math.toRadians(step * 45.0)
            val inner = if (step % 2 == 0) radius * 0.82f else radius * 0.9f
            drawLine(
                color = OutlineSubtle,
                start = Offset(
                    center.x + (inner * kotlin.math.sin(angle)).toFloat(),
                    center.y - (inner * kotlin.math.cos(angle)).toFloat(),
                ),
                end = Offset(
                    center.x + (radius * kotlin.math.sin(angle)).toFloat(),
                    center.y - (radius * kotlin.math.cos(angle)).toFloat(),
                ),
                strokeWidth = if (step % 2 == 0) 3f else 1.5f,
            )
        }
        rotate(degrees = -animatedAzimuth, pivot = center) {
            val needleLength = radius * 0.72f * scale.coerceIn(0.4f, 1.3f)
            drawLine(
                color = color,
                start = Offset(center.x, center.y + needleLength * 0.35f),
                end = Offset(center.x, center.y - needleLength),
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = color,
                radius = radius * 0.09f,
                center = Offset(center.x, center.y - needleLength),
            )
        }
        drawCircle(color = color.copy(alpha = 0.85f), radius = radius * 0.07f, center = center)
    }
}

/** Прямокутна шкала зі значенням — компактний варіант для карток. */
@Composable
fun HorizontalGauge(
    value: Float,
    maxValue: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    val progress by animateFloatAsState(
        (value / maxValue).coerceIn(0f, 1f),
        tween(300),
        label = "hbar",
    )
    Canvas(modifier = modifier.height(height)) {
        val radius = size.height / 2f
        drawRoundRect(
            color = OutlineSubtle,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
        )
        drawRoundRect(
            color = color,
            size = Size(size.width * progress, size.height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
        )
    }
}

private fun formatValue(value: Float): String = when {
    value >= 100f -> String.format(Locale.forLanguageTag("uk-UA"), "%.0f", value)
    value >= 10f -> String.format(Locale.forLanguageTag("uk-UA"), "%.1f", value)
    else -> String.format(Locale.forLanguageTag("uk-UA"), "%.2f", value)
}

private const val GRAVITY = 9.81f
private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f
