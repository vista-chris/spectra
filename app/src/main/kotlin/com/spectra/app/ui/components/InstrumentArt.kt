package com.spectra.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.spectra.app.model.Instrument
import com.spectra.designsystem.theme.SpectraTheme
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Deliberately abstract, deterministic illustrations for the planned instruments. They are shown
 * only on explanatory preview screens and are explicitly captioned "not measured data".
 */
@Composable
fun InstrumentArt(
    instrument: Instrument,
    modifier: Modifier = Modifier,
    accent: Color = SpectraTheme.accents.blue,
) {
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) {
        drawBackdrop(neutral)
        when (instrument) {
            Instrument.RTA -> drawRtaArt(accent, neutral)
            Instrument.SPL -> drawSplArt(accent, neutral)
            Instrument.TRANSFER -> drawTransferArt(accent, neutral)
            Instrument.IMPULSE -> drawImpulseArt(accent, neutral)
            Instrument.GENERATOR -> drawGeneratorArt(accent, neutral)
        }
    }
}

private fun DrawScope.drawBackdrop(neutral: Color) {
    repeat(4) { index ->
        val y = size.height * (index + 1) / 5f
        drawLine(
            color = neutral.copy(alpha = 0.10f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1.dp.toPx(),
        )
    }
    repeat(6) { index ->
        val x = size.width * (index + 1) / 7f
        drawLine(
            color = neutral.copy(alpha = 0.06f),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

private fun smoothPath(points: List<Pair<Float, Float>>, width: Float, height: Float): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].first * width, points[0].second * height)
    for (index in 0 until points.size - 1) {
        val before = points.getOrElse(index - 1) { points[index] }
        val current = points[index]
        val next = points[index + 1]
        val after = points.getOrElse(index + 2) { next }
        val control1 = Offset(
            (current.first + (next.first - before.first) / 6f) * width,
            (current.second + (next.second - before.second) / 6f) * height,
        )
        val control2 = Offset(
            (next.first - (after.first - current.first) / 6f) * width,
            (next.second - (after.second - current.second) / 6f) * height,
        )
        path.cubicTo(
            control1.x,
            control1.y,
            control2.x,
            control2.y,
            next.first * width,
            next.second * height,
        )
    }
    return path
}

private fun DrawScope.drawRtaArt(accent: Color, neutral: Color) {
    val width = size.width
    val height = size.height
    val points = listOf(
        0.00f to 0.80f, 0.08f to 0.65f, 0.17f to 0.69f, 0.26f to 0.51f,
        0.34f to 0.58f, 0.42f to 0.38f, 0.49f to 0.48f, 0.55f to 0.27f,
        0.63f to 0.40f, 0.71f to 0.52f, 0.80f to 0.46f, 0.90f to 0.58f,
        1.00f to 0.51f,
    )
    val line = smoothPath(points, width, height)
    val fill = Path().apply {
        addPath(line)
        lineTo(width, height)
        lineTo(0f, height)
        close()
    }
    drawPath(
        path = fill,
        brush = Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.25f), accent.copy(alpha = 0.015f)),
            startY = 0f,
            endY = height,
        ),
    )

    val holdPoints = points.map { (x, y) -> x to (y - 0.10f).coerceAtLeast(0.06f) }
    drawPath(
        path = smoothPath(holdPoints, width, height),
        color = neutral.copy(alpha = 0.40f),
        style = Stroke(
            width = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
        ),
    )
    drawPath(
        path = line,
        color = accent,
        style = Stroke(
            width = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )

    val cursorX = width * 0.55f
    drawLine(
        color = accent.copy(alpha = 0.42f),
        start = Offset(cursorX, 0f),
        end = Offset(cursorX, height),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
    )
    val marker = Offset(cursorX, height * 0.27f)
    drawCircle(accent.copy(alpha = 0.20f), radius = 7.dp.toPx(), center = marker)
    drawCircle(accent, radius = 2.8.dp.toPx(), center = marker)
}

private fun DrawScope.drawSplArt(accent: Color, neutral: Color) {
    val width = size.width
    val height = size.height
    val baseline = height * 0.86f
    val fractions = listOf(0.26f, 0.42f, 0.35f, 0.58f, 0.73f, 0.49f, 0.84f, 0.64f, 0.90f, 0.71f, 0.55f, 0.76f, 0.48f)
    val gapRatio = 0.48f
    val barSlot = width / fractions.size
    val barWidth = barSlot * gapRatio
    fractions.forEachIndexed { index, fraction ->
        val left = index * barSlot + (barSlot - barWidth) / 2f
        val barHeight = (baseline - height * 0.10f) * fraction
        drawRoundRect(
            color = accent.copy(alpha = 0.28f + 0.58f * fraction),
            topLeft = Offset(left, baseline - barHeight),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
    }
    val thresholdY = height * 0.20f
    drawLine(
        color = neutral.copy(alpha = 0.55f),
        start = Offset(0f, thresholdY),
        end = Offset(width, thresholdY),
        strokeWidth = 1.2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
    )
    drawCircle(accent, radius = 3.dp.toPx(), center = Offset(width - 7.dp.toPx(), thresholdY))
    drawLine(
        color = neutral.copy(alpha = 0.5f),
        start = Offset(0f, baseline),
        end = Offset(width, baseline),
        strokeWidth = 1.dp.toPx(),
    )
}

private fun DrawScope.drawTransferArt(accent: Color, neutral: Color) {
    val width = size.width
    val height = size.height
    val magnitude = listOf(
        0.00f to 0.66f, 0.10f to 0.55f, 0.20f to 0.45f, 0.30f to 0.49f,
        0.40f to 0.35f, 0.50f to 0.38f, 0.60f to 0.52f, 0.70f to 0.46f,
        0.80f to 0.58f, 0.90f to 0.62f, 1.00f to 0.56f,
    )
    val phase = listOf(
        0.00f to 0.74f, 0.12f to 0.66f, 0.25f to 0.72f, 0.38f to 0.52f,
        0.50f to 0.40f, 0.63f to 0.46f, 0.76f to 0.36f, 0.88f to 0.42f,
        1.00f to 0.34f,
    )
    val magnitudePath = smoothPath(magnitude, width, height)
    val fill = Path().apply {
        addPath(magnitudePath)
        lineTo(width, height)
        lineTo(0f, height)
        close()
    }
    drawPath(
        path = fill,
        brush = Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.18f), accent.copy(alpha = 0.01f)),
            startY = 0f,
            endY = height,
        ),
    )
    drawPath(
        path = smoothPath(phase, width, height),
        color = neutral.copy(alpha = 0.65f),
        style = Stroke(
            width = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        ),
    )
    drawPath(
        path = magnitudePath,
        color = accent,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    repeat(22) { index ->
        val x = width * (index + 0.5f) / 22f
        val coherence = 0.45f + 0.45f * (0.5f + 0.5f * sin(index * 0.72f))
        drawCircle(
            color = accent.copy(alpha = coherence.coerceIn(0.15f, 0.9f)),
            radius = 1.45.dp.toPx(),
            center = Offset(x, height - 8.dp.toPx()),
        )
    }
}

private fun DrawScope.drawImpulseArt(accent: Color, neutral: Color) {
    val width = size.width
    val height = size.height
    val baseline = height * 0.85f
    val envelopePoints = (0..26).map { index ->
        val x = 0.19f + (0.95f - 0.19f) * index / 26f
        val decay = exp(-7.0 * (x - 0.19f)).toFloat()
        x to (baseline / height - 0.61f * decay)
    }
    val envelope = smoothPath(envelopePoints, width, height)
    val fill = Path().apply {
        addPath(envelope)
        lineTo(width * 0.95f, baseline)
        lineTo(width * 0.19f, baseline)
        close()
    }
    drawPath(
        path = fill,
        brush = Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.01f)),
            startY = height * 0.2f,
            endY = baseline,
        ),
    )
    drawPath(
        path = envelope,
        color = accent.copy(alpha = 0.75f),
        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
    )
    drawLine(
        color = neutral.copy(alpha = 0.5f),
        start = Offset(0f, baseline),
        end = Offset(width, baseline),
        strokeWidth = 1.dp.toPx(),
    )
    val reflections = listOf(0.22f to 0.70f, 0.48f to 0.34f, 0.61f to 0.20f, 0.78f to 0.12f)
    reflections.forEachIndexed { index, (xFraction, amplitude) ->
        val x = width * xFraction
        drawLine(
            color = if (index == 0) accent else accent.copy(alpha = 0.62f),
            start = Offset(x, baseline - height * amplitude),
            end = Offset(x, baseline + 3.dp.toPx()),
            strokeWidth = if (index == 0) 3.dp.toPx() else 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
    drawCircle(accent, radius = 2.8.dp.toPx(), center = Offset(width * 0.22f, height * 0.15f))
}

private fun DrawScope.drawGeneratorArt(accent: Color, neutral: Color) {
    val width = size.width
    val height = size.height
    val mid = height * 0.5f
    val amplitude = height * 0.27f
    repeat(2) { index ->
        val y = if (index == 0) mid - amplitude else mid + amplitude
        drawLine(
            color = neutral.copy(alpha = 0.22f),
            start = Offset(0f, y),
            end = Offset(width, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())),
        )
    }
    val wave = Path()
    val steps = 96
    for (index in 0..steps) {
        val fraction = index / steps.toFloat()
        val x = fraction * width
        val envelope = 0.55f + 0.45f * sin(PI.toFloat() * fraction).coerceAtLeast(0f)
        val y = mid - sin(fraction * 2f * PI.toFloat() * 2.35f) * amplitude * envelope
        if (index == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
    }
    drawPath(
        path = wave,
        color = accent,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val playCenter = Offset(20.dp.toPx(), mid)
    drawCircle(color = accent.copy(alpha = 0.16f), radius = 14.dp.toPx(), center = playCenter)
    val triangle = Path().apply {
        moveTo(playCenter.x - 3.dp.toPx(), playCenter.y - 5.dp.toPx())
        lineTo(playCenter.x + 5.dp.toPx(), playCenter.y)
        lineTo(playCenter.x - 3.dp.toPx(), playCenter.y + 5.dp.toPx())
        close()
    }
    drawPath(triangle, accent)
}
