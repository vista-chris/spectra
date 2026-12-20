package com.spectra.model

enum class EnginePhase {
    /** The native library could not be loaded on this device/build. */
    UNAVAILABLE,

    /** Native library is loaded, no input stream is open. */
    IDLE,

    /** Opening, starting, or reconnecting an input stream. */
    STARTING,

    /** An input stream is delivering audio blocks. */
    RUNNING,

    /** The last open/start/reconnect attempt failed. */
    ERROR,
}

/**
 * UI-facing audio engine state. Levels are relative dBFS values from the input health monitor,
 * never calibrated SPL.
 */
data class EngineStatus(
    val phase: EnginePhase = EnginePhase.UNAVAILABLE,
    val peakDbFs: Float? = null,
    val rmsDbFs: Float? = null,
    val sampleRateHz: Int? = null,
    val channelCount: Int = 0,
    val framesPerBurst: Int = 0,
    val callbackFrames: Int = 0,
    val framesCaptured: Long = 0,
    val xRuns: Int = 0,
    val restarts: Int = 0,
    val errorCode: Int? = null,
    val errorDetail: String? = null,
    val exclusive: Boolean = false,
    val deviceId: Int? = null,
    val inputPreset: String? = null,
    val engineVersion: String = "0.12.0",
    val oboeVersion: String = "unknown",
) {
    val isRunning: Boolean get() = phase == EnginePhase.RUNNING
    val isActive: Boolean get() = phase == EnginePhase.RUNNING || phase == EnginePhase.STARTING
}
