package com.spectra.model

/** FFT sizes offered by the dual-channel transfer-function analyzer. */
val TRANSFER_FFT_SIZES: List<Int> = listOf(2048, 4096, 8192, 16384)
val TRANSFER_DEFAULT_FFT_SIZE = 8192

enum class TransferAveraging(val millis: Int) {
    FAST(500),
    SLOW(2000),
}

/**
 * Phase 5 dual-channel settings. Channel 1 is always the reference and channel 2 the device under
 * test. Alignment shifts the reference window by the captured integer delay.
 */
data class TransferSettings(
    val fftSize: Int = TRANSFER_DEFAULT_FFT_SIZE,
    val averaging: TransferAveraging = TransferAveraging.FAST,
    val alignmentEnabled: Boolean = false,
) {
    val normalized: TransferSettings
        get() = copy(
            fftSize = if (fftSize in TRANSFER_FFT_SIZES) fftSize else TRANSFER_DEFAULT_FFT_SIZE,
        )

    companion object {
        val Default = TransferSettings()
    }
}

/**
 * One live H1 transfer-function frame. Arrays are positive-frequency bins 1..binCount:
 * magnitude dB of |Sxy/Sxx|, wrapped phase of Sxy in degrees [-180, 180], and ordinary coherence
 * |Sxy|^2/(Sxx*Syy) in [0,1]. This is a different contract from RtaSpectrum and never feeds RTA.
 */
class TransferSpectrum(
    val sequence: Long,
    val sampleRateHz: Int,
    val fftSize: Int,
    val hopSize: Int,
    val binSpacingHz: Float,
    val averagingMillis: Int,
    val channelCount: Int,
    val alignmentEnabled: Boolean,
    val spectraComputed: Long,
    val delaySamples: Int,
    val delayMs: Float,
    val delayConfidence: Float,
    val magnitudeDb: FloatArray,
    val phaseDeg: FloatArray,
    val coherence: FloatArray,
) {
    val binCount: Int get() = magnitudeDb.size
    val frequencyHz: Float get() = binSpacingHz
    val isDualChannel: Boolean get() = channelCount >= 2

    fun frequencyAt(index: Int): Float = (index + 1) * binSpacingHz

    /**
     * Coherence label used to avoid promising a meaningful response where the two channels are
     * not sufficiently related. Thresholds are product guidance, not a statistical confidence.
     */
    fun coherenceQuality(index: Int): TransferCoherenceQuality = when {
        index !in coherence.indices -> TransferCoherenceQuality.UNAVAILABLE
        coherence[index] >= 0.75f -> TransferCoherenceQuality.USABLE
        coherence[index] >= 0.5f -> TransferCoherenceQuality.CAUTION
        else -> TransferCoherenceQuality.UNRELIABLE
    }

    /** Phase in degrees at the most coherent bin near [frequencyHz], else null when unreliable. */
    fun readoutNear(frequencyHz: Float): TransferReadout? {
        if (binCount == 0) return null
        val centre = (frequencyHz / binSpacingHz).toInt().coerceIn(1, binCount)
        val radius = 2
        var best = -1
        var bestCoherence = -1f
        for (k in (centre - radius).coerceAtLeast(1)..(centre + radius).coerceAtMost(binCount)) {
            val c = coherence[k - 1]
            if (c > bestCoherence) {
                bestCoherence = c
                best = k
            }
        }
        if (best < 0) return null
        val index = best - 1
        return TransferReadout(
            frequencyHz = best * binSpacingHz,
            magnitudeDb = magnitudeDb[index],
            phaseDeg = phaseDeg[index],
            coherence = coherence[index],
            quality = coherenceQuality(index),
        )
    }
}

enum class TransferCoherenceQuality { USABLE, CAUTION, UNRELIABLE, UNAVAILABLE }

data class TransferReadout(
    val frequencyHz: Float,
    val magnitudeDb: Float,
    val phaseDeg: Float,
    val coherence: Float,
    val quality: TransferCoherenceQuality,
)

/** A frozen snapshot for trace capture/compare. Capture is explicit; it is not auto-saved. */
data class TransferTrace(
    val capturedAtMillis: Long,
    val spectrum: TransferSpectrum,
)
