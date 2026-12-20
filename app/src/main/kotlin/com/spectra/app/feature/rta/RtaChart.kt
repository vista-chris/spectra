package com.spectra.app.feature.rta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectra.app.R
import com.spectra.designsystem.theme.JetBrainsMonoFontFamily
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaView
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val kFrequencyTicks = listOf(
    20f, 50f, 100f, 200f, 500f, 1_000f, 2_000f, 5_000f, 10_000f, 20_000f,
)

private val kCompactFrequencyLabels = setOf(20f, 100f, 1_000f, 20_000f)

/**
 * Real measured RTA chart. Bands are filled fractional-octave bars; FFT mode is the Hann-windowed
 * spectrum envelope (maximum bin per horizontal column, so peaks are never hidden by decimation).
 * No placeholder data is drawn: callers only mount this with a live/frozen [RtaSpectrum].
 */
@Composable
fun RtaChart(
    frame: RtaSpectrum,
    view: RtaView,
    rangeDb: Int,
    cursorFrequencyHz: Float?,
    onCursorFrequency: (Float) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = 272.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = SpectraTheme.accents.blue
    val peakColor = SpectraTheme.accents.amber
    val gridColor = scheme.outlineVariant
    val axisColor = scheme.onSurfaceVariant
    val cursorColor = scheme.onSurface
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val updatedOnCursor by rememberUpdatedState(onCursorFrequency)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val leftInset = 38.dp
    val rightInset = 8.dp
    val topInset = 8.dp
    val bottomInset = 25.dp

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { canvasSize = it }
            .pointerInput(canvasSize, density, rangeDb) {
                val left = with(density) { leftInset.toPx() }
                val right = canvasSize.width - with(density) { rightInset.toPx() }
                val width = right - left
                if (width <= 0f) return@pointerInput
                detectTapGestures { position ->
                    val fraction = ((position.x - left) / width).coerceIn(0f, 1f)
                    updatedOnCursor(RtaMath.fractionToFrequency(fraction))
                }
            }
            .semantics { this.contentDescription = contentDescription },
    ) {
        val left = leftInset.toPx()
        val right = size.width - rightInset.toPx()
        val top = topInset.toPx()
        val bottom = size.height - bottomInset.toPx()
        val plotWidth = right - left
        val plotHeight = bottom - top
        if (plotWidth <= 2f || plotHeight <= 2f) return@Canvas

        fun xForFrequency(frequencyHz: Float): Float =
            left + RtaMath.frequencyToFraction(frequencyHz) * plotWidth

        fun yForDb(db: Float): Float =
            top + ((0f - db) / rangeDb.toFloat()).coerceIn(0f, 1f) * plotHeight

        val axisStyle = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = axisColor.copy(alpha = 0.82f),
        )
        val horizontalTicks = when (rangeDb) {
            60 -> listOf(0f, -20f, -40f, -60f)
            120 -> listOf(0f, -30f, -60f, -90f, -120f)
            else -> listOf(0f, -30f, -60f, -90f)
        }
        horizontalTicks.forEach { db ->
            val y = top + (-db / rangeDb.toFloat()) * plotHeight
            drawLine(
                color = gridColor.copy(alpha = if (db == 0f) 0.65f else 0.36f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            val measured = textMeasurer.measure(RtaMath.formatDbAxis(db), axisStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = RtaMath.formatDbAxis(db),
                topLeft = Offset(
                    x = left - measured.size.width - 6.dp.toPx(),
                    y = y - measured.size.height / 2f,
                ),
                style = axisStyle,
            )
        }
        kFrequencyTicks.forEach { tick ->
            val x = xForFrequency(tick)
            drawLine(
                color = gridColor.copy(alpha = 0.25f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val wideEnoughForAllLabels = plotWidth >= 360.dp.toPx()
        kFrequencyTicks.forEach { tick ->
            if (!wideEnoughForAllLabels && tick !in kCompactFrequencyLabels) return@forEach
            val label = RtaMath.formatAxisFrequencyHz(tick)
            val measured = textMeasurer.measure(label, axisStyle)
            val x = when (tick) {
                RtaMath.MIN_FREQUENCY_HZ -> left
                RtaMath.MAX_FREQUENCY_HZ -> right - measured.size.width
                else -> xForFrequency(tick) - measured.size.width / 2f
            }
            drawText(
                textMeasurer = textMeasurer,
                text = label,
                topLeft = Offset(x, bottom + 5.dp.toPx()),
                style = axisStyle,
            )
        }

        clipRect(left = left, top = top, right = right, bottom = bottom) {
            if (view == RtaView.BANDS) {
                drawBands(frame, accent, peakColor, rangeDb, ::xForFrequency, ::yForDb, top, bottom)
            } else {
                drawSpectrum(
                    frame = frame,
                    accent = accent,
                    peakColor = peakColor,
                    rangeDb = rangeDb,
                    xForFrequency = ::xForFrequency,
                    yForDb = ::yForDb,
                    left = left,
                    top = top,
                    bottom = bottom,
                    plotWidth = plotWidth,
                )
            }
            cursorFrequencyHz?.let { requested ->
                val point = RtaMath.cursorAt(frame, view, requested) ?: return@let
                if (point.frequencyHz < RtaMath.MIN_FREQUENCY_HZ ||
                    point.frequencyHz > RtaMath.MAX_FREQUENCY_HZ
                ) {
                    return@let
                }
                val x = xForFrequency(point.frequencyHz)
                drawLine(
                    color = cursorColor.copy(alpha = 0.55f),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = 1.dp.toPx(),
                )
                val y = yForDb(point.levelDb)
                drawCircle(color = scheme.surface, radius = 4.4.dp.toPx(), center = Offset(x, y))
                drawCircle(color = accent, radius = 2.5.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}

private fun DrawScope.drawBands(
    frame: RtaSpectrum,
    accent: Color,
    peakColor: Color,
    rangeDb: Int,
    xForFrequency: (Float) -> Float,
    yForDb: (Float) -> Float,
    top: Float,
    bottom: Float,
) {
    if (frame.bandFraction == 0 || frame.bandCount == 0) return
    val fraction = frame.bandFraction.toDouble()
    val edgeRatio = 2.0.pow(1.0 / (2.0 * fraction)).toFloat()
    val minVisibleDb = -rangeDb.toFloat()
    val brush = Brush.verticalGradient(
        colors = listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.26f)),
        startY = top,
        endY = bottom,
    )
    for (index in 0 until frame.bandCount) {
        val level = frame.bandDb[index]
        if (level < minVisibleDb) continue
        val centre = frame.bandCentreHz[index]
        if (!(centre > 0f)) continue
        val lower = centre / edgeRatio
        val upper = centre * edgeRatio
        val x0 = max(xForFrequency(RtaMath.MIN_FREQUENCY_HZ), xForFrequency(lower))
        val x1 = min(xForFrequency(RtaMath.MAX_FREQUENCY_HZ), xForFrequency(upper))
        val rawWidth = x1 - x0
        if (rawWidth <= 0f) continue
        val gap = if (rawWidth > 3.2.dp.toPx() && frame.bandCount < 90) 1.4.dp.toPx() else 0f
        val barWidth = max(rawWidth - gap, 1.dp.toPx())
        val left = x0 + (rawWidth - barWidth) / 2f
        val y = yForDb(level)
        val height = (bottom - y).coerceAtLeast(1.dp.toPx())
        drawRoundRect(
            brush = brush,
            topLeft = Offset(left, y),
            size = Size(barWidth, height),
            cornerRadius = CornerRadius(min(1.8.dp.toPx(), barWidth / 3f)),
        )
    }
    if (!frame.peakHoldEnabled) return
    for (index in 0 until frame.bandCount) {
        val peak = frame.bandPeakDb[index]
        if (peak < minVisibleDb) continue
        val centre = frame.bandCentreHz[index]
        val lower = centre / edgeRatio
        val upper = centre * edgeRatio
        val x0 = max(xForFrequency(RtaMath.MIN_FREQUENCY_HZ), xForFrequency(lower))
        val x1 = min(xForFrequency(RtaMath.MAX_FREQUENCY_HZ), xForFrequency(upper))
        if (x1 - x0 <= 0f) continue
        val y = yForDb(peak)
        drawLine(
            color = peakColor.copy(alpha = 0.90f),
            start = Offset(x0 + 0.5.dp.toPx(), y),
            end = Offset(x1 - 0.5.dp.toPx(), y),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSpectrum(
    frame: RtaSpectrum,
    accent: Color,
    peakColor: Color,
    rangeDb: Int,
    xForFrequency: (Float) -> Float,
    yForDb: (Float) -> Float,
    left: Float,
    top: Float,
    bottom: Float,
    plotWidth: Float,
) {
    if (frame.binCount == 0 || !(frame.binSpacingHz > 0f)) return
    val columns = plotWidth.roundToInt().coerceIn(1, 640)
    val minVisibleDb = -rangeDb.toFloat() - 1.5f
    val spacing = frame.binSpacingHz
    val levelPath = Path()
    val peakPath = Path()
    var hasLevel = false
    var hasPeak = false
    var firstLevelX = 0f
    var lastLevelX = 0f

    fun columnRange(column: Int): Pair<Int, Int> {
        val f0 = RtaMath.fractionToFrequency(column / columns.toFloat())
        val f1 = RtaMath.fractionToFrequency((column + 1) / columns.toFloat())
        val firstK = max(1, ceil((f0 - spacing * 0.5f) / spacing).toInt())
        val lastK = min(frame.binCount, floor((f1 + spacing * 0.5f) / spacing).toInt())
        return firstK to lastK
    }

    for (column in 0 until columns) {
        val (firstK, lastK) = columnRange(column)
        if (firstK > lastK) continue
        var levelMax = Float.NEGATIVE_INFINITY
        var peakMax = Float.NEGATIVE_INFINITY
        for (k in firstK..lastK) {
            levelMax = max(levelMax, frame.spectrumDb[k - 1])
            peakMax = max(peakMax, frame.peakHoldDb[k - 1])
        }
        val x = left + (column + 0.5f) / columns * plotWidth
        if (levelMax >= minVisibleDb) {
            val y = yForDb(levelMax)
            if (!hasLevel) {
                levelPath.moveTo(x, y)
                firstLevelX = x
                hasLevel = true
            } else {
                levelPath.lineTo(x, y)
            }
            lastLevelX = x
        }
        if (frame.peakHoldEnabled && peakMax >= minVisibleDb) {
            val yPeak = yForDb(peakMax)
            if (!hasPeak) {
                peakPath.moveTo(x, yPeak)
                hasPeak = true
            } else {
                peakPath.lineTo(x, yPeak)
            }
        }
    }

    if (hasLevel) {
        val fill = Path().apply {
            addPath(levelPath)
            lineTo(lastLevelX, bottom)
            lineTo(firstLevelX, bottom)
            close()
        }
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                colors = listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.0f)),
                startY = top,
                endY = bottom,
            ),
        )
    }
    if (hasPeak) {
        drawPath(
            path = peakPath,
            color = peakColor.copy(alpha = 0.80f),
            style = Stroke(
                width = 1.15.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                ),
            ),
        )
    }
    if (hasLevel) {
        drawPath(
            path = levelPath,
            color = accent,
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
