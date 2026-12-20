package com.spectra.app.feature.rta

import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

data class RtaPoint(
    val frequencyHz: Float,
    val levelDb: Float,
)

/**
 * Pure geometry/readout helpers for the RTA graph. Keeping log-frequency mapping, peak selection and
 * cursor resolution here makes them deterministic and unit-testable without Android or Compose.
 */
object RtaMath {
    const val MIN_FREQUENCY_HZ = 20f
    const val MAX_FREQUENCY_HZ = 20_000f
    private val LOG_SPAN = ln(MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)

    fun frequencyToFraction(frequencyHz: Float): Float {
        if (!(frequencyHz > 0f)) return 0f
        return (ln(frequencyHz / MIN_FREQUENCY_HZ) / LOG_SPAN).toFloat().coerceIn(0f, 1f)
    }

    fun fractionToFrequency(fraction: Float): Float =
        MIN_FREQUENCY_HZ * (MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)
            .toDouble()
            .pow(fraction.coerceIn(0f, 1f).toDouble())
            .toFloat()

    fun peak(frame: RtaSpectrum, view: RtaView): RtaPoint? =
        if (view == RtaView.BANDS) peakBand(frame) else peakSpectrum(frame)

    fun cursorAt(frame: RtaSpectrum, view: RtaView, frequencyHz: Float): RtaPoint? =
        if (view == RtaView.BANDS) nearestBand(frame, frequencyHz) else nearestBin(frame, frequencyHz)

    fun peakSpectrum(frame: RtaSpectrum): RtaPoint? {
        var bestIndex = -1
        var bestLevel = Float.NEGATIVE_INFINITY
        for (index in 0 until frame.binCount) {
            val frequency = frame.binFrequencyHz(index)
            if (frequency < MIN_FREQUENCY_HZ || frequency > MAX_FREQUENCY_HZ) continue
            val level = frame.spectrumDb[index]
            if (level > bestLevel) {
                bestLevel = level
                bestIndex = index
            }
        }
        return if (bestIndex >= 0) {
            RtaPoint(frame.binFrequencyHz(bestIndex), bestLevel)
        } else {
            null
        }
    }

    fun peakBand(frame: RtaSpectrum): RtaPoint? {
        var bestIndex = -1
        var bestLevel = Float.NEGATIVE_INFINITY
        for (index in 0 until frame.bandCount) {
            val level = frame.bandDb[index]
            if (level > bestLevel) {
                bestLevel = level
                bestIndex = index
            }
        }
        return if (bestIndex >= 0) {
            RtaPoint(frame.bandCentreHz[bestIndex], bestLevel)
        } else {
            null
        }
    }

    fun nearestBin(frame: RtaSpectrum, frequencyHz: Float): RtaPoint? {
        if (frame.binCount == 0 || !(frame.binSpacingHz > 0f)) return null
        val k = (frequencyHz / frame.binSpacingHz).roundToInt().coerceIn(1, frame.binCount)
        val index = k - 1
        return RtaPoint(frame.binFrequencyHz(index), frame.spectrumDb[index])
    }

    fun nearestBand(frame: RtaSpectrum, frequencyHz: Float): RtaPoint? {
        if (frame.bandCount == 0) return null
        val target = frequencyHz.coerceAtLeast(0.001f)
        var bestIndex = 0
        var bestDistance = Float.POSITIVE_INFINITY
        for (index in 0 until frame.bandCount) {
            val centre = frame.bandCentreHz[index]
            val distance = abs(ln((centre / target).coerceAtLeast(0.0001f)))
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = index
            }
        }
        return RtaPoint(frame.bandCentreHz[bestIndex], frame.bandDb[bestIndex])
    }

    fun formatFrequencyHz(frequencyHz: Float): String = when {
        frequencyHz >= 10_000f -> String.format(Locale.US, "%.1f kHz", frequencyHz / 1000f)
        frequencyHz >= 1_000f -> String.format(Locale.US, "%.2f kHz", frequencyHz / 1000f)
        else -> String.format(Locale.US, "%.0f Hz", frequencyHz)
    }

    fun formatAxisFrequencyHz(frequencyHz: Float): String = when {
        frequencyHz >= 20_000f -> "20k"
        frequencyHz >= 10_000f -> "10k"
        frequencyHz >= 1_000f -> {
            val khz = frequencyHz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()}k" else "${khz} k".replace(".0 ", " ")
        }
        else -> frequencyHz.roundToInt().toString()
    }

    fun formatBinSpacingHz(binSpacingHz: Float): String = when {
        binSpacingHz >= 100f -> String.format(Locale.US, "%.0f Hz", binSpacingHz)
        binSpacingHz >= 10f -> String.format(Locale.US, "%.1f Hz", binSpacingHz)
        else -> String.format(Locale.US, "%.2f Hz", binSpacingHz)
    }

    fun formatDbAxis(db: Float): String {
        val rounded = db.roundToInt()
        return if (rounded == 0) "0" else "−${abs(rounded)}"
    }

    fun fftLabel(fftSize: Int): String = when (fftSize) {
        2048 -> "2K"
        4096 -> "4K"
        8192 -> "8K"
        16384 -> "16K"
        else -> fftSize.toString()
    }
}
