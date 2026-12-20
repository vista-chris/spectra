package com.spectra.model

/** FFT lengths supported by the Phase 2 real-time analyzer. */
val RTA_FFT_SIZES: List<Int> = listOf(2048, 4096, 8192, 16384)

val RTA_DEFAULT_FFT_SIZE = 8192

enum class RtaBandResolution(val fraction: Int) {
    ONE(1),
    THIRD(3),
    SIXTH(6),
}

enum class RtaAveraging(val millis: Int) {
    OFF(0),
    HALF_SECOND(500),
    TWO_SECONDS(2000),
}

enum class RtaWeighting(val code: Int) {
    Z(0),
    A(1),
    C(2),
}

enum class RtaView {
    BANDS,
    SPECTRUM,
}

data class RtaSettings(
    val fftSize: Int = RTA_DEFAULT_FFT_SIZE,
    val bands: RtaBandResolution = RtaBandResolution.THIRD,
    val averaging: RtaAveraging = RtaAveraging.OFF,
    val weighting: RtaWeighting = RtaWeighting.Z,
    val peakHold: Boolean = true,
    val view: RtaView = RtaView.BANDS,
) {
    val normalized: RtaSettings
        get() = copy(
            fftSize = if (fftSize in RTA_FFT_SIZES) fftSize else RTA_DEFAULT_FFT_SIZE,
        )

    companion object {
        val Default = RtaSettings()
    }
}

/**
 * One live RTA snapshot after decoding the native frame. Arrays are immutable by convention and
 * replaced wholesale on every new sequence. Levels are relative dBFS (never calibrated SPL).
 *
 * Spectrum values are tone-calibrated with Hann ENBW: a bin-centred full-scale sine reads about
 * -3.01 dBFS. Band values integrate the PSD over each band and therefore preserve broadband noise
 * power without the ENBW inflation. Bands narrower than one FFT bin are omitted natively.
 */
class RtaSpectrum(
    val sequence: Long,
    val sampleRateHz: Int,
    val fftSize: Int,
    val hopSize: Int,
    val binSpacingHz: Float,
    val bandFraction: Int,
    val averagingMillis: Int,
    val weighting: RtaWeighting,
    val peakHoldEnabled: Boolean,
    val enbw: Float,
    val spectraComputed: Long,
    val spectrumDb: FloatArray,
    val peakHoldDb: FloatArray,
    val bandCentreHz: FloatArray,
    val bandDb: FloatArray,
    val bandPeakDb: FloatArray,
) {
    val binCount: Int get() = spectrumDb.size
    val bandCount: Int get() = bandDb.size

    fun binFrequencyHz(binArrayIndex: Int): Float =
        (binArrayIndex + 1) * binSpacingHz
}
