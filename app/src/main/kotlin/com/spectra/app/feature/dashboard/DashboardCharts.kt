package com.spectra.app.feature.dashboard

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectra.app.R
import com.spectra.app.feature.rta.RtaMath
import com.spectra.designsystem.theme.JetBrainsMonoFontFamily
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.DashboardSpl
import com.spectra.model.DashboardSplValue
import com.spectra.model.RtaSpectrum
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val frequencyTicks = listOf(
    31f, 63f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f,
)
private val rtaDbTicks = listOf(0f, -24f, -48f, -72f, -96f)
private const val RTA_FLOOR_DB = -96f
private const val SMOOTH_IMAGE_WIDTH = 256
private const val SMOOTH_IMAGE_HEIGHT = 144

internal fun bandFractionLabel(fraction: Int): String = when (fraction) {
    1 -> "1/1"
    2 -> "1/2"
    3 -> "1/3"
    6 -> "1/6"
    else -> "1/$fraction"
}

private fun axisTextStyle(color: Color) = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontSize = 8.sp,
    color = color,
)

private fun DrawScope.drawMonoLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    x: Float,
    y: Float,
    minX: Float = 0f,
    maxX: Float = size.width,
) {
    val measured = measurer.measure(text, style)
    val left = (x - measured.size.width / 2f)
        .coerceIn(minX, (maxX - measured.size.width).coerceAtLeast(minX))
    drawText(
        textMeasurer = measurer,
        text = text,
        topLeft = Offset(left, y),
        style = style,
    )
}

private fun axisLabelFor(frequencyHz: Float): String = when {
    frequencyHz >= 16_000f -> "16k"
    frequencyHz >= 8_000f -> "8k"
    frequencyHz >= 4_000f -> "4k"
    frequencyHz >= 2_000f -> "2k"
    frequencyHz >= 1_000f -> "1k"
    else -> frequencyHz.roundToInt().toString()
}

/**
 * Compact graphite-on-canvas RTA: real fractional-octave band levels drawn directly on the page
 * background (no plot card/well). Bars use the shared traffic-light palette; tapping or dragging
 * horizontally reports the nearest measured band's frequency/level to the header cursor readout.
 */
@Composable
fun DashboardRtaChart(
    frame: RtaSpectrum,
    cursorFrequencyHz: Float?,
    onCursorFrequency: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axisColor = scheme.onSurfaceVariant.copy(alpha = 0.82f)
    val gridColor = scheme.onSurface
    val cursorColor = scheme.primary
    val updatedOnCursor by rememberUpdatedState(onCursorFrequency)
    var peakHz = 0f
    var peakLevel = Float.NEGATIVE_INFINITY
    for (index in 0 until frame.bandCount) {
        val level = frame.bandDb[index]
        if (level > peakLevel) {
            peakLevel = level
            peakHz = frame.bandCentreHz[index]
        }
    }
    val peakLabel = if (peakHz > 0f) RtaMath.formatFrequencyHz(peakHz) else "—"
    val description = stringResource(
        R.string.dashboard_rta_chart_description,
        bandFractionLabel(frame.bandFraction),
        peakLabel,
    )
    val cursorPoint = cursorFrequencyHz?.let { RtaMath.nearestBand(frame, it) }
    Canvas(
        modifier = modifier
            .semantics { contentDescription = description }
            .testTag("dashboard-rta-chart")
            .pointerInput(Unit) {
                fun report(x: Float, width: Int) {
                    val left = 27.dp.toPx()
                    val right = width - 4.dp.toPx()
                    if (right <= left) return
                    val fraction = ((x - left) / (right - left)).coerceIn(0f, 1f)
                    updatedOnCursor(RtaMath.fractionToFrequency(fraction))
                }
                detectTapGestures(
                    onPress = { offset ->
                        report(offset.x, size.width)
                        try {
                            tryAwaitRelease()
                        } finally {
                            updatedOnCursor(null)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                fun report(x: Float, width: Int) {
                    val left = 27.dp.toPx()
                    val right = width - 4.dp.toPx()
                    if (right <= left) return
                    val fraction = ((x - left) / (right - left)).coerceIn(0f, 1f)
                    updatedOnCursor(RtaMath.fractionToFrequency(fraction))
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset -> report(offset.x, size.width) },
                    onDragEnd = { updatedOnCursor(null) },
                    onDragCancel = { updatedOnCursor(null) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        report(change.position.x, size.width)
                    },
                )
            },
    ) {
        val left = 27.dp.toPx()
        val right = size.width - 4.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 15.dp.toPx()
        val plotWidth = right - left
        val plotHeight = bottom - top
        if (plotWidth <= 2f || plotHeight <= 2f) return@Canvas

        fun xForFrequency(frequencyHz: Float): Float =
            left + RtaMath.frequencyToFraction(frequencyHz) * plotWidth

        fun yForDb(level: Float): Float {
            val fraction = ((level - RTA_FLOOR_DB) / (0f - RTA_FLOOR_DB)).coerceIn(0f, 1f)
            return bottom - fraction * plotHeight
        }

        val labelStyle = axisTextStyle(axisColor)
        rtaDbTicks.forEach { db ->
            val y = top + (-db / -RTA_FLOOR_DB) * plotHeight
            drawLine(
                color = gridColor.copy(alpha = if (db == 0f) 0.11f else 0.055f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            val text = if (db == 0f) "0" else "−${abs(db).roundToInt()}"
            val measured = measurer.measure(text, labelStyle)
            drawText(
                textMeasurer = measurer,
                text = text,
                topLeft = Offset(left - measured.size.width - 5.dp.toPx(), y - measured.size.height / 2f),
                style = labelStyle,
            )
        }
        frequencyTicks.forEach { tick ->
            val x = xForFrequency(tick)
            drawLine(
                color = gridColor.copy(alpha = 0.055f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = 1.dp.toPx(),
            )
            drawMonoLabel(
                measurer = measurer,
                text = axisLabelFor(tick),
                style = labelStyle,
                x = x,
                y = bottom + 4.dp.toPx(),
                minX = left,
                maxX = right,
            )
        }

        clipRect(left = left, top = top, right = right, bottom = bottom) {
            if (frame.bandFraction <= 0 || frame.bandCount == 0) return@clipRect
            val edgeRatio = 2.0.pow(1.0 / (2.0 * frame.bandFraction)).toFloat()
            for (index in 0 until frame.bandCount) {
                val level = frame.bandDb[index]
                val centre = frame.bandCentreHz[index]
                if (!level.isFinite() || !(centre > 0f) || level <= RTA_FLOOR_DB) continue
                val x0 = left + RtaMath.frequencyToFraction(centre / edgeRatio) * plotWidth
                val x1 = left + RtaMath.frequencyToFraction(centre * edgeRatio) * plotWidth
                val y = yForDb(level)
                val barLeft = x0.coerceAtLeast(left)
                val barRight = x1.coerceAtMost(right)
                val cellWidth = barRight - barLeft
                if (cellWidth <= 0f) continue
                // Scale the gap with the cell instead of forcing a fixed 2 dp minimum; keep at
                // least a hairline of level so adjacent bands remain distinguishable.
                val gap = (cellWidth * 0.14f).coerceAtMost(1.1.dp.toPx())
                val width = (cellWidth - gap).coerceAtLeast(minOf(cellWidth, 0.75.dp.toPx()))
                val barColor = DashboardAudioColors.rta(level)
                val brush = Brush.verticalGradient(
                    colors = listOf(barColor.copy(alpha = 0.98f), barColor.copy(alpha = 0.38f)),
                    startY = top,
                    endY = bottom,
                )
                drawRect(
                    brush = brush,
                    topLeft = Offset(barLeft + gap / 2f, y),
                    size = Size(width, bottom - y),
                )
            }
            if (peakHz > 0f && peakLevel > RTA_FLOOR_DB) {
                drawCircle(
                    color = DashboardAudioColors.rta(peakLevel),
                    radius = 2.dp.toPx(),
                    center = Offset(xForFrequency(peakHz), yForDb(peakLevel)),
                )
            }
            if (cursorFrequencyHz != null && cursorPoint != null) {
                val x = xForFrequency(cursorPoint.frequencyHz)
                val y = yForDb(cursorPoint.levelDb).coerceIn(top, bottom)
                drawLine(
                    color = cursorColor.copy(alpha = 0.74f),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = 0.75.dp.toPx(),
                )
                drawLine(
                    color = cursorColor.copy(alpha = 0.58f),
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 0.75.dp.toPx(),
                )
                drawCircle(
                    color = cursorColor,
                    radius = 2.4.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }
    }
}

/**
 * Real FFT-driven Spectro waterfall. Newest frame is at the bottom and older frames move
 * upward. Values are bilinearly upsampled (frequency and time) with filtered image drawing, so
 * the colour field is soft instead of blocky. Drawn directly on the page background.
 */
@Composable
fun DashboardSpectrogramChart(
    history: SpectrogramHistory,
    cursorFrequencyHz: Float? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val axisColor = scheme.onSurfaceVariant.copy(alpha = 0.82f)
    val gridColor = scheme.onSurface
    val cursorColor = scheme.primary
    val description = stringResource(R.string.dashboard_spectro_chart_description)
    // Reuse one native bitmap and its ImageBitmap wrapper; only pixel contents change per frame.
    val bitmap = remember {
        Bitmap.createBitmap(SMOOTH_IMAGE_WIDTH, SMOOTH_IMAGE_HEIGHT, Bitmap.Config.ARGB_8888)
    }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val pixels = remember(history) {
        SpectrogramMath.smoothPixels(history, SMOOTH_IMAGE_WIDTH, SMOOTH_IMAGE_HEIGHT)
    }
    remember(pixels) {
        bitmap.setPixels(
            pixels,
            0,
            SMOOTH_IMAGE_WIDTH,
            0,
            0,
            SMOOTH_IMAGE_WIDTH,
            SMOOTH_IMAGE_HEIGHT,
        )
        bitmap
    }
    Canvas(
        modifier = modifier
            .semantics { contentDescription = description }
            .testTag("dashboard-spectrogram-chart"),
    ) {
        // Same plot insets and 20 Hz–20 kHz log-frequency mapping as the RTA below, so the
        // horizontal frequency labels line up and both graphs share the vertical frequency line.
        val left = 27.dp.toPx()
        val right = size.width - 4.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 15.dp.toPx()
        val plotWidth = right - left
        val plotHeight = bottom - top
        if (plotWidth <= 2f || plotHeight <= 2f) return@Canvas
        if (history.columnCount > 0) {
            clipRect(left = left, top = top, right = right, bottom = bottom) {
                drawImage(
                    image = imageBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(SMOOTH_IMAGE_WIDTH, SMOOTH_IMAGE_HEIGHT),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(plotWidth.roundToInt(), plotHeight.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
        }
        val labelStyle = axisTextStyle(axisColor)
        frequencyTicks.forEach { tick ->
            val x = left + RtaMath.frequencyToFraction(tick) * plotWidth
            drawLine(
                color = gridColor.copy(alpha = 0.07f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = 1.dp.toPx(),
            )
            drawMonoLabel(
                measurer = measurer,
                text = axisLabelFor(tick),
                style = labelStyle,
                x = x,
                y = bottom + 4.dp.toPx(),
                minX = left,
                maxX = right,
            )
        }
        if (cursorFrequencyHz != null) {
            val x = left + RtaMath.frequencyToFraction(cursorFrequencyHz) * plotWidth
            drawLine(
                color = cursorColor.copy(alpha = 0.74f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = 0.75.dp.toPx(),
            )
        }
    }
}

/**
 * Straight horizontal SPL meter. This intentionally replaces the large semicircular gauge to give
 * vertical space back to the graphs. The same 30–120 dB presentation scale is shown as a thin
 * green → yellow → red line with a white knob for the current value. The numeric reading,
 * weighting/time descriptor and MAX remain above the line; only a valid calibration shows the
 * small CALIBRATED label. The uncalibrated estimate is disclosed through accessibility text, not
 * a visible ESTIMATE badge.
 */
@Composable
fun DashboardSplMeter(
    value: DashboardSplValue?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val green = DashboardAudioColors.green
    val yellow = DashboardAudioColors.yellow
    val red = DashboardAudioColors.red
    val valueColor = when {
        value == null -> scheme.onSurfaceVariant
        value.levelDbSpl >= DashboardSpl.GAUGE_RED_ABOVE_DB -> red
        value.levelDbSpl >= DashboardSpl.GAUGE_YELLOW_ABOVE_DB -> yellow
        else -> green
    }
    val descriptor = value?.descriptor ?: "SPL"
    val accessibilitySource = when {
        value == null -> stringResource(R.string.dashboard_spl_waiting)
        value.isEstimate -> stringResource(R.string.dashboard_spl_estimate_accessibility)
        else -> stringResource(R.string.dashboard_spl_calibrated_accessibility)
    }
    val chartDescription = if (value != null) {
        stringResource(
            R.string.dashboard_spl_gauge_description,
            value.descriptor,
            value.levelDbSpl,
            accessibilitySource,
        )
    } else {
        stringResource(R.string.dashboard_spl_gauge_empty_description, descriptor)
    }
    Column(
        modifier = modifier
            .testTag("dashboard-spl-gauge")
            .semantics { contentDescription = chartDescription },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = value?.let { formatSplValue(it.levelDbSpl) } ?: "—",
                color = valueColor,
                style = SpectraType.numberHero.copy(
                    fontSize = 34.sp,
                    lineHeight = 37.sp,
                    letterSpacing = (-1.0).sp,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.padding(bottom = 2.dp)) {
                Text(
                    text = if (value != null) value.descriptor.uppercase() else "SPL",
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.overline.copy(fontSize = 9.sp, letterSpacing = 0.85.sp),
                    maxLines = 1,
                )
                Text(
                    text = value?.maxDbSpl?.let { "MAX ${formatSplValue(it)}" } ?: "MAX —",
                    color = scheme.onSurfaceVariant.copy(alpha = 0.82f),
                    style = SpectraType.meta.copy(fontSize = 10.sp),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            if (value?.calibrated == true) {
                Text(
                    text = stringResource(R.string.spl_calibrated_badge),
                    color = DashboardAudioColors.green,
                    style = SpectraType.overline.copy(fontSize = 8.sp, letterSpacing = 0.7.sp),
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(13.dp)) {
            val centreY = size.height / 2f
            val knobRadius = 5.dp.toPx()
            val start = knobRadius
            val end = size.width - knobRadius
            val span = (end - start).coerceAtLeast(0f)
            val lineWidth = 3.dp.toPx()
            drawLine(
                color = scheme.onSurface.copy(alpha = 0.16f),
                start = Offset(start, centreY),
                end = Offset(end, centreY),
                strokeWidth = lineWidth,
                cap = StrokeCap.Round,
            )
            val total = DashboardSpl.GAUGE_MAX_DB - DashboardSpl.GAUGE_MIN_DB
            val yellowFraction = (
                (DashboardSpl.GAUGE_YELLOW_ABOVE_DB - DashboardSpl.GAUGE_MIN_DB) / total
                ).coerceIn(0f, 1f)
            val redFraction = (
                (DashboardSpl.GAUGE_RED_ABOVE_DB - DashboardSpl.GAUGE_MIN_DB) / total
                ).coerceIn(yellowFraction, 1f)
            val greenEnd = start + span * yellowFraction
            val yellowEnd = start + span * redFraction
            drawLine(green, Offset(start, centreY), Offset(greenEnd, centreY), lineWidth, StrokeCap.Butt)
            drawLine(yellow, Offset(greenEnd, centreY), Offset(yellowEnd, centreY), lineWidth, StrokeCap.Butt)
            drawLine(red, Offset(yellowEnd, centreY), Offset(end, centreY), lineWidth, StrokeCap.Butt)
            if (value != null) {
                val knobX = start + span * value.fraction
                drawCircle(Color.Black.copy(alpha = 0.42f), radius = knobRadius + 1.dp.toPx(), center = Offset(knobX, centreY))
                drawCircle(Color.White, radius = knobRadius, center = Offset(knobX, centreY))
                drawCircle(valueColor, radius = knobRadius * 0.36f, center = Offset(knobX, centreY))
            }
        }
    }
}

private fun formatSplValue(value: Float): String =
    if (!value.isFinite()) "—" else String.format(Locale.US, "%.1f", value)
