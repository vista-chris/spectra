package com.spectra.model

/** Phase 7 persisted measurement kinds. Only real captured/measured snapshots are stored. */
enum class TraceKind {
    TRANSFER,
    IMPULSE,
}

/** Library row projection with a real count from the session-trace relation. */
data class SessionSummary(
    val id: Long,
    val name: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val traceCount: Int,
)

/** Fully decoded session and its ordered trace snapshots. */
data class SessionDetail(
    val id: Long,
    val name: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val traces: List<SavedTrace>,
)

data class SavedTrace(
    val id: Long,
    val sessionId: Long,
    val kind: TraceKind,
    val title: String,
    val note: String,
    val createdAt: Long,
    val payload: TracePayload,
)

/** Payloads are the only thing stored as a BLOB; columns remain queryable for organisation. */
sealed interface TracePayload {
    val kind: TraceKind
}

/**
 * A complete frozen Transfer Function H1 snapshot. Arrays are bins 1..binCount; magnitude dB,
 * wrapped phase degrees and ordinary coherence, exactly the real analyzer contract.
 */
data class TransferTracePayload(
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
) : TracePayload {
    override val kind: TraceKind get() = TraceKind.TRANSFER
    val binCount: Int get() = magnitudeDb.size

    fun toSpectrum(): TransferSpectrum = TransferSpectrum(
        sequence = spectraComputed.coerceAtLeast(1L),
        sampleRateHz = sampleRateHz,
        fftSize = fftSize,
        hopSize = hopSize,
        binSpacingHz = binSpacingHz,
        averagingMillis = averagingMillis,
        channelCount = channelCount,
        alignmentEnabled = alignmentEnabled,
        spectraComputed = spectraComputed,
        delaySamples = delaySamples,
        delayMs = delayMs,
        delayConfidence = delayConfidence,
        magnitudeDb = magnitudeDb,
        phaseDeg = phaseDeg,
        coherence = coherence,
    )

    companion object {
        fun from(spectrum: TransferSpectrum): TransferTracePayload = TransferTracePayload(
            sampleRateHz = spectrum.sampleRateHz,
            fftSize = spectrum.fftSize,
            hopSize = spectrum.hopSize,
            binSpacingHz = spectrum.binSpacingHz,
            averagingMillis = spectrum.averagingMillis,
            channelCount = spectrum.channelCount,
            alignmentEnabled = spectrum.alignmentEnabled,
            spectraComputed = spectrum.spectraComputed,
            delaySamples = spectrum.delaySamples,
            delayMs = spectrum.delayMs,
            delayConfidence = spectrum.delayConfidence,
            magnitudeDb = spectrum.magnitudeDb.copyOf(),
            phaseDeg = spectrum.phaseDeg.copyOf(),
            coherence = spectrum.coherence.copyOf(),
        )

        fun hasSameShape(a: TransferTracePayload, b: TransferTracePayload): Boolean =
            a.binCount == b.binCount && a.sampleRateHz == b.sampleRateHz
    }
}

data class SavedImpulseReflection(
    val relativeMillis: Float,
    val levelDb: Float,
    val extraDistanceMeters: Float,
)

/** A complete frozen Phase 6 time-domain result (IR samples, ETC dB, arrival and decay fits). */
data class ImpulseTracePayload(
    val sampleRateHz: Int,
    val fftSize: Int,
    val windowMillis: Float,
    val arrivalIndex: Int,
    val arrivalMillis: Float,
    val reliableFraction: Float,
    val coherenceGate: Float,
    val impulse: FloatArray,
    val etcDb: FloatArray,
    val reflections: List<SavedImpulseReflection>,
    val edtSeconds: Float?,
    val t20Seconds: Float?,
    val t30Seconds: Float?,
) : TracePayload {
    override val kind: TraceKind get() = TraceKind.IMPULSE
    val rt60Seconds: Float? get() = t30Seconds ?: t20Seconds
}
