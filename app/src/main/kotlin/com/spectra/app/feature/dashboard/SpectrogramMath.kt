package com.spectra.app.feature.dashboard

import com.spectra.model.RtaSpectrum
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Newest frame last. Each entry is one time frame with [SpectrogramMath.ROWS] log-frequency bins
 * sampled from one FFT. The dashboard renders these as horizontal rows: newest at the bottom,
 * older frames moving upward.
 */
data class SpectrogramHistory(
    val columns: List<FloatArray> = emptyList(),
    val bandFraction: Int = SpectrogramMath.DEFAULT_BAND_FRACTION,
) {
    val columnCount: Int get() = columns.size
    val rowCount: Int
        get() = columns.firstOrNull()?.size ?: SpectrogramMath.bandRows(bandFraction)

    companion object {
        val Empty = SpectrogramHistory()
    }
}

/**
 * Pure history and colour-map math for the dashboard Spectro view. One column is sampled from
 * each new [RtaSpectrum] FFT line. Frequency bands span 20 Hz to 20 kHz on the same log axis as
 * the RTA, and their count follows the selected fractional-octave banding. This is a
 * visualization of real measured spectrum lines, not a calibrated acoustic analysis.
 */
object SpectrogramMath {
    const val DEFAULT_BAND_FRACTION = 3
    /** Rows for the default 1/3-octave view. Finer band selections use proportionally more rows. */
    val ROWS: Int get() = bandRows(DEFAULT_BAND_FRACTION)
    const val HISTORY_COLUMNS = 72
    const val MIN_FREQUENCY_HZ = 20f
    const val MAX_FREQUENCY_HZ = 20_000f
    /** Shared RTA display axis. The waterfall fades out between the data range and these edges. */
    const val AXIS_MIN_FREQUENCY_HZ = 20f
    const val AXIS_MAX_FREQUENCY_HZ = 20_000f
    private const val EDGE_FADE_FRACTION = 0.025f

    /** Colour-map input range in tone-calibrated spectrum dB values from the RTA line. */
    const val FLOOR_DB = -105f
    const val CEILING_DB = -25f

    private val logSpan = ln(MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)
    private val axisLogSpan = ln(AXIS_MAX_FREQUENCY_HZ / AXIS_MIN_FREQUENCY_HZ)
    private val octaveSpan = ln(MAX_FREQUENCY_HZ.toDouble() / MIN_FREQUENCY_HZ) / ln(2.0)

    fun bandRows(bandFraction: Int): Int =
        (octaveSpan * bandFraction.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)

    fun rowCentreFrequencyHz(row: Int, rowCount: Int = ROWS): Float {
        val fraction = (row.coerceIn(0, rowCount - 1) + 0.5f) / rowCount
        return MIN_FREQUENCY_HZ * exp(logSpan * fraction)
    }

    private fun rowEdgeFrequencyHz(edge: Int, rowCount: Int): Float =
        MIN_FREQUENCY_HZ * exp(logSpan * edge.toFloat() / rowCount)

    /**
     * Sample one log-frequency column from the current tone-calibrated FFT line. Each row takes
     * the strongest bin inside its band (peak-preserving like a spectrogram), falling back to
     * the nearest bin when the band is narrower than one FFT bin. Rows above Nyquist are floor.
     */
    fun sample(frame: RtaSpectrum, bandFraction: Int = frame.bandFraction): FloatArray? {
        val bins = frame.spectrumDb
        val binCount = frame.binCount
        if (binCount <= 0 || bins.size < binCount || !(frame.binSpacingHz > 0f)) return null
        val rows = bandRows(bandFraction)
        val out = FloatArray(rows)
        val nyquist = frame.sampleRateHz / 2f
        for (row in 0 until rows) {
            val low = rowEdgeFrequencyHz(row, rows)
            val high = rowEdgeFrequencyHz(row + 1, rows)
            if (!(nyquist > MIN_FREQUENCY_HZ) || low >= nyquist) {
                out[row] = FLOOR_DB
                continue
            }
            val clampedHigh = minOf(high, nyquist)
            val firstBin = ceil(low / frame.binSpacingHz).toInt().coerceAtLeast(1)
            val lastBin = floor(clampedHigh / frame.binSpacingHz).toInt().coerceAtLeast(0)
            var best = Float.NEGATIVE_INFINITY
            if (lastBin >= firstBin) {
                for (bin in firstBin..lastBin.coerceAtMost(binCount)) {
                    val value = bins[bin - 1]
                    if (value.isFinite() && value > best) best = value
                }
            } else {
                val centre = rowCentreFrequencyHz(row, rows)
                val nearest = (centre / frame.binSpacingHz).roundToInt()
                    .coerceIn(1, binCount)
                best = bins[nearest - 1].takeIf { it.isFinite() } ?: FLOOR_DB
            }
            out[row] = if (best.isFinite()) best else FLOOR_DB
        }
        return out
    }

    /** Append the newest frame's column, dropping the oldest once the bounded history is full. */
    fun append(history: SpectrogramHistory, frame: RtaSpectrum): SpectrogramHistory {
        val fraction = frame.bandFraction
        val column = sample(frame, fraction) ?: return history
        // A resolution change starts a fresh history at the new banding instead of mixing rows
        // with incompatible frequency widths.
        if (history.columns.isNotEmpty() && history.bandFraction != fraction) {
            return SpectrogramHistory(listOf(column), fraction)
        }
        val next = (history.columns + column).takeLast(HISTORY_COLUMNS)
        return SpectrogramHistory(next, fraction)
    }

    /** Map a spectrum dB level to [0,1], where 0 is the floor and 1 is the colour-map ceiling. */
    fun intensity(levelDb: Float): Float {
        if (!levelDb.isFinite()) return 0f
        return ((levelDb - FLOOR_DB) / (CEILING_DB - FLOOR_DB)).coerceIn(0f, 1f)
    }

    // Same green / yellow / red anchors as the RTA bars and SPL gauge. No blue/violet data hues.
    private val colourStops: List<Pair<Float, Int>> = listOf(
        0.00f to 0xFF020806.toInt(),
        0.24f to 0xFF064E3B.toInt(),
        0.54f to 0xFF22C55E.toInt(),
        0.76f to 0xFFFACC15.toInt(),
        1.00f to 0xFFEF4444.toInt(),
    )

    /**
     * Traffic-light heat map: deep green at the floor, green for normal energy, yellow for
     * rising energy and red for the hottest spectral regions. Returns opaque ARGB.
     */
    fun argbFor(intensity: Float): Int {
        val x = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0f
        for (index in 0 until colourStops.lastIndex) {
            val (startAt, start) = colourStops[index]
            val (endAt, end) = colourStops[index + 1]
            if (x <= endAt) {
                val t = ((x - startAt) / (endAt - startAt)).coerceIn(0f, 1f)
                val r = lerpChannel(start, end, 16, t)
                val g = lerpChannel(start, end, 8, t)
                val b = lerpChannel(start, end, 0, t)
                return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return colourStops.last().second
    }

    /**
     * Build a smooth RGBA bitmap for the waterfall on the same 20 Hz–20 kHz log axis as the RTA.
     * The display grid is larger than the stored history and every pixel bilinearly interpolates
     * both frequency bins and adjacent time frames. The image spans the full 20 Hz–20 kHz axis
     * and feathers to transparent in a small outermost margin, so it fades softly at the edges.
     * Newest data stays anchored at
     * the bottom; rows above the available history are transparent so it grows from the baseline.
     * Callers should draw this image with filtering so the colour field stays soft.
     */
    fun smoothPixels(history: SpectrogramHistory, width: Int, height: Int): IntArray {
        val pixels = IntArray(width.coerceAtLeast(0) * height.coerceAtLeast(0))
        val frames = history.columns
        val frameCount = frames.size
        if (width <= 0 || height <= 0 || frameCount == 0) return pixels
        val rowCount = history.rowCount.coerceAtLeast(1)
        val binPositions = FloatArray(width)
        val edgeAlphas = IntArray(width)
        for (x in 0 until width) {
            val axisFraction = (x + 0.5f) / width
            binPositions[x] = axisFraction * rowCount - 0.5f
            val fade = (minOf(axisFraction, 1f - axisFraction) / EDGE_FADE_FRACTION)
                .coerceIn(0f, 1f)
            val smoothFade = fade * fade * (3f - 2f * fade)
            edgeAlphas[x] = (smoothFade * 255f).roundToInt().coerceIn(0, 255)
        }
        for (y in 0 until height) {
            val fromBottom = (height - 1 - y + 0.5f) / height * HISTORY_COLUMNS
            if (fromBottom > frameCount) continue
            val position = (frameCount - 1) - (fromBottom - 0.5f).coerceIn(0f, (frameCount - 1).toFloat())
            val lowerFrame = floor(position).toInt().coerceIn(0, frameCount - 1)
            val upperFrame = (lowerFrame + 1).coerceAtMost(frameCount - 1)
            val timeBlend = (position - lowerFrame).coerceIn(0f, 1f)
            val lower = frames[lowerFrame]
            val upper = frames[upperFrame]
            for (x in 0 until width) {
                val frequencyPosition = binPositions[x]
                val lowBin = floor(frequencyPosition).toInt().coerceIn(0, rowCount - 1)
                val highBin = (lowBin + 1).coerceAtMost(rowCount - 1)
                val frequencyBlend = (frequencyPosition - lowBin).coerceIn(0f, 1f)
                val a = lerpLevel(lower, lowBin, lower, highBin, frequencyBlend)
                val b = lerpLevel(upper, lowBin, upper, highBin, frequencyBlend)
                val colour = argbFor(intensity(a + (b - a) * timeBlend))
                pixels[y * width + x] = (colour and 0x00FFFFFF) or (edgeAlphas[x] shl 24)
            }
        }
        return pixels
    }

    private fun lerpLevel(
        lower: FloatArray,
        lowerIndex: Int,
        upper: FloatArray,
        upperIndex: Int,
        fraction: Float,
    ): Float {
        val a = lower.getOrElse(lowerIndex) { FLOOR_DB }
        val b = upper.getOrElse(upperIndex) { FLOOR_DB }
        return a + (b - a) * fraction
    }

    private fun lerpChannel(a: Int, b: Int, shift: Int, t: Float): Int {
        val ca = (a shr shift) and 0xFF
        val cb = (b shr shift) and 0xFF
        return (ca + (cb - ca) * t).roundToInt().coerceIn(0, 255)
    }

    /**
     * Time-row age for the upward-moving waterfall: 0 is the newest bottom row, increasing
     * upward as history ages. Kept pure so the chart ordering is unit-testable.
     */
    fun rowAgeFromNewest(frameIndex: Int, frameCount: Int): Int =
        (frameCount - 1 - frameIndex).coerceAtLeast(0)

    /** Frequency labels used under the compact log-frequency waterfall. */
    fun axisLabel(frequencyHz: Float): String = when {
        frequencyHz >= 1_000f -> "${(frequencyHz / 1_000f).roundToInt()}k"
        else -> frequencyHz.roundToInt().toString()
    }
}
