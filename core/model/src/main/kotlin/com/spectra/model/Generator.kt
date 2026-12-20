package com.spectra.model

/** Phase 4 test-signal waveforms; codes are shared with the native SignalGenerator. */
enum class GeneratorWaveform(val code: Int) {
    SINE(0),
    WHITE_NOISE(1),
    PINK_NOISE(2),
    SWEEP(3),
    ;

    val isNoise: Boolean get() = this == WHITE_NOISE || this == PINK_NOISE

    companion object {
        fun fromCode(code: Int): GeneratorWaveform? = entries.firstOrNull { it.code == code }
    }
}

enum class SweepCurve(val code: Int) {
    LINEAR(0),
    LOGARITHMIC(1),
}

/**
 * Pure Generator settings. All levels are digital stream-domain dBFS RMS with 0 dBFS as a
 * full-scale sample peak. No acoustic/output calibration is implied. Noise ceiling is lower than
 * deterministic-tone ceiling because noise has a higher crest factor. outputDeviceId == null
 * means Android's default output route.
 */
data class GeneratorSettings(
    val waveform: GeneratorWaveform = GeneratorWaveform.SINE,
    val sweepCurve: SweepCurve = SweepCurve.LOGARITHMIC,
    val frequencyHz: Float = 1000.0f,
    val sweepStartHz: Float = 20.0f,
    val sweepEndHz: Float = 20000.0f,
    val sweepDurationSeconds: Float = 5.0f,
    val levelDbFsRms: Float = -20.0f,
    val outputDeviceId: Int? = null,
) {
    val maxLevelDbFs: Float get() = GeneratorLimits.maxLevelDbFs(waveform)
    val requiresHighLevelConfirmation: Boolean
        get() = GeneratorLimits.requiresHighLevelConfirmation(this)

    companion object {
        val Default = GeneratorSettings()
    }
}

object GeneratorLimits {
    const val MIN_FREQUENCY_HZ = 20f
    const val MAX_FREQUENCY_HZ = 20000f
    const val MIN_SWEEP_DURATION_SECONDS = 0.1f
    const val MAX_SWEEP_DURATION_SECONDS = 60f
    const val MIN_LEVEL_DBFS_RMS = -80f
    const val MAX_TONE_LEVEL_DBFS_RMS = -4f
    const val MAX_NOISE_LEVEL_DBFS_RMS = -18f
    const val HIGH_LEVEL_CONFIRMATION_DBFS_RMS = -6f
    const val DEFAULT_FREQUENCY_HZ = 1000f
    const val DEFAULT_SWEEP_START_HZ = 20f
    const val DEFAULT_SWEEP_END_HZ = 20000f
    const val DEFAULT_SWEEP_DURATION_SECONDS = 5f
    const val DEFAULT_LEVEL_DBFS_RMS = -20f

    fun maxLevelDbFs(waveform: GeneratorWaveform): Float =
        if (waveform.isNoise) MAX_NOISE_LEVEL_DBFS_RMS else MAX_TONE_LEVEL_DBFS_RMS

    fun requiresHighLevelConfirmation(settings: GeneratorSettings): Boolean =
        (settings.waveform == GeneratorWaveform.SINE || settings.waveform == GeneratorWaveform.SWEEP) &&
            settings.levelDbFsRms >= HIGH_LEVEL_CONFIRMATION_DBFS_RMS

    fun isValid(settings: GeneratorSettings): Boolean =
        settings.frequencyHz.isFinite() &&
            settings.frequencyHz in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ &&
            settings.sweepStartHz.isFinite() && settings.sweepStartHz in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ &&
            settings.sweepEndHz.isFinite() && settings.sweepEndHz in MIN_FREQUENCY_HZ..MAX_FREQUENCY_HZ &&
            settings.sweepStartHz < settings.sweepEndHz &&
            settings.sweepDurationSeconds.isFinite() &&
            settings.sweepDurationSeconds in MIN_SWEEP_DURATION_SECONDS..MAX_SWEEP_DURATION_SECONDS &&
            settings.levelDbFsRms.isFinite() &&
            settings.levelDbFsRms in MIN_LEVEL_DBFS_RMS..maxLevelDbFs(settings.waveform) &&
            (settings.outputDeviceId == null || settings.outputDeviceId > 0)

    /** Tolerant normalization for persisted/UI values; keeps the next power-of-two layout simple. */
    fun normalized(settings: GeneratorSettings): GeneratorSettings {
        val frequency = finiteOrDefault(settings.frequencyHz, DEFAULT_FREQUENCY_HZ)
            .coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        var start = finiteOrDefault(settings.sweepStartHz, DEFAULT_SWEEP_START_HZ)
            .coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        var end = finiteOrDefault(settings.sweepEndHz, DEFAULT_SWEEP_END_HZ)
            .coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        if (end <= start) {
            start = DEFAULT_SWEEP_START_HZ
            end = DEFAULT_SWEEP_END_HZ
        }
        val duration = finiteOrDefault(settings.sweepDurationSeconds, DEFAULT_SWEEP_DURATION_SECONDS)
            .coerceIn(MIN_SWEEP_DURATION_SECONDS, MAX_SWEEP_DURATION_SECONDS)
        val level = finiteOrDefault(settings.levelDbFsRms, DEFAULT_LEVEL_DBFS_RMS)
            .coerceIn(MIN_LEVEL_DBFS_RMS, maxLevelDbFs(settings.waveform))
        return settings.copy(
            frequencyHz = frequency,
            sweepStartHz = start,
            sweepEndHz = end,
            sweepDurationSeconds = duration,
            levelDbFsRms = level,
            outputDeviceId = settings.outputDeviceId?.takeIf { it > 0 },
        )
    }

    /** Select a waveform while keeping the level legal for the new waveform. */
    fun withWaveform(settings: GeneratorSettings, waveform: GeneratorWaveform): GeneratorSettings =
        normalized(settings.copy(waveform = waveform))

    private fun finiteOrDefault(value: Float, default: Float): Float =
        if (value.isFinite()) value else default
}

/**
 * Output-engine lifecycle/telemetry. This is deliberately separate from the input EngineStatus.
 * Levels are measured digital stream levels (dBFS) of the generated signal, not acoustic output.
 */
data class GeneratorOutputStatus(
    val phase: EnginePhase = EnginePhase.UNAVAILABLE,
    val sampleRateHz: Int? = null,
    val channelCount: Int = 0,
    val framesPerBurst: Int = 0,
    val callbackFrames: Int = 0,
    val framesRendered: Long = 0,
    val elapsedMillis: Long = 0,
    val xRuns: Int = 0,
    val restarts: Int = 0,
    val clippedSamples: Long = 0,
    val peakDbFs: Float? = null,
    val rmsDbFs: Float? = null,
    val exclusive: Boolean = false,
    val deviceId: Int? = null,
    val signalActive: Boolean = false,
    val errorCode: Int? = null,
    val errorDetail: String? = null,
) {
    val isRunning: Boolean get() = phase == EnginePhase.RUNNING
    val isActive: Boolean get() = phase == EnginePhase.RUNNING || phase == EnginePhase.STARTING
}

enum class GeneratorNotice {
    FOCUS_DENIED,
    FOCUS_LOST,
}
