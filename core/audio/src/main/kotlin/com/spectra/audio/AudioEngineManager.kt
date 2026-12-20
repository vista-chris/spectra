package com.spectra.audio

import android.util.Log
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus
import com.spectra.model.RtaSettings
import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaWeighting
import com.spectra.model.SplLevels
import com.spectra.model.SplReading
import com.spectra.model.TransferSpectrum
import java.io.Closeable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Owns the native input engine and exposes a lifecycle-friendly, throttled telemetry StateFlow.
 *
 * Polling is demand-driven through [SharingStarted.WhileSubscribed]: no telemetry read loop runs
 * while no screen/diagnostic is observing the engine. Control calls are serialized and execute off
 * the main thread because opening an audio stream may block briefly.
 */
class AudioEngineManager(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val native: NativeInputEngine? = NativeInputEngine.createOrNull()
    private val buildInfo: EngineBuildInfo = readBuildInfo()
    private val controlMutex = Mutex()

    private val initialStatus: EngineStatus =
        if (native == null) {
            EngineStatus(
                phase = EnginePhase.UNAVAILABLE,
                errorDetail = "Native audio engine could not be loaded on this device.",
                engineVersion = buildInfo.engineVersion,
                oboeVersion = buildInfo.oboeVersion,
            )
        } else {
            EngineStatus(
                phase = EnginePhase.IDLE,
                engineVersion = buildInfo.engineVersion,
                oboeVersion = buildInfo.oboeVersion,
            )
        }

    val status: StateFlow<EngineStatus> = flow {
        if (native == null) {
            emit(initialStatus)
            return@flow
        }

        val telemetry = DoubleArray(NativeInputEngine.TELEMETRY_SIZE)
        while (currentCoroutineContext().isActive) {
            val engineStatus = readStatus(telemetry)
            emit(engineStatus)
            // Live input reads at 20 Hz; an idle/unavailable engine barely polls.
            delay(if (engineStatus.isActive) ACTIVE_POLL_MS else IDLE_POLL_MS)
        }
    }
        .flowOn(ioDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialStatus)

    /**
     * Demand-driven RTA stream. Only the RTA screen subscribes; frames are emitted once per new
     * native FFT sequence (at most 20 Hz). No FFT/JNI polling happens while no one observes it.
     */
    val rtaSpectrum: StateFlow<RtaSpectrum?> = flow {
        if (native == null) {
            emit(null)
            return@flow
        }
        val packed = DoubleArray(NativeInputEngine.RTA_BUFFER_SIZE)
        var lastSequence = 0L
        while (currentCoroutineContext().isActive) {
            val count = native.readRta(packed)
            val frame = parseRta(packed, count)
            if (frame != null) {
                if (frame.sequence != lastSequence) {
                    lastSequence = frame.sequence
                    emit(frame)
                }
            } else {
                // Always clear a previous value when the native frame is empty (stopped, reset or
                // waiting for the first FFT). StateFlow de-duplicates repeated nulls.
                lastSequence = 0L
                emit(null)
            }
            // A frame-producing stream is polled at 20 Hz; an idle/waiting one much less often.
            delay(if (lastSequence != 0L) RTA_POLL_MS else IDLE_POLL_MS)
        }
    }
        .flowOn(ioDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /**
     * Demand-driven SPL detector stream (relative dBFS for Z/A/C; calibration is applied in the
     * app). Only the SPL screen subscribes; new native sequences are emitted at most 20 Hz.
     */
    val splReading: StateFlow<SplReading?> = flow {
        if (native == null) {
            emit(null)
            return@flow
        }
        val packed = DoubleArray(NativeInputEngine.SPL_BUFFER_SIZE)
        var lastSequence = 0L
        while (currentCoroutineContext().isActive) {
            val count = native.readSpl(packed)
            val frame = parseSpl(packed, count)
            if (frame != null) {
                if (frame.sequence != lastSequence) {
                    lastSequence = frame.sequence
                    emit(frame)
                }
            } else {
                lastSequence = 0L
                emit(null)
            }
            delay(if (lastSequence != 0L) SPL_POLL_MS else IDLE_POLL_MS)
        }
    }
        .flowOn(ioDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /**
     * Demand-driven dual-channel transfer-function stream. Native frames are empty until a stereo
     * stream and enough aligned samples exist; the app never fabricates a response for mono input.
     */
    val transferSpectrum: StateFlow<TransferSpectrum?> = flow {
        if (native == null) {
            emit(null)
            return@flow
        }
        val packed = DoubleArray(NativeInputEngine.TRANSFER_BUFFER_SIZE)
        var lastSequence = 0L
        while (currentCoroutineContext().isActive) {
            val count = native.readTransfer(packed)
            val frame = parseTransfer(packed, count)
            if (frame != null) {
                if (frame.sequence != lastSequence) {
                    lastSequence = frame.sequence
                    emit(frame)
                }
            } else {
                lastSequence = 0L
                emit(null)
            }
            delay(if (lastSequence != 0L) TRANSFER_POLL_MS else IDLE_POLL_MS)
        }
    }
        .flowOn(ioDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Open the default Android input and start relative level monitoring. */
    suspend fun start(
        preferredSampleRate: Int = DEFAULT_SAMPLE_RATE,
        inputDeviceId: Int? = null,
        preferredChannels: Int = 1,
    ): Boolean =
        withContext(ioDispatcher) {
            controlMutex.withLock {
                native?.start(preferredSampleRate, inputDeviceId ?: 0, preferredChannels) ?: false
            }
        }

    suspend fun stop() {
        withContext(ioDispatcher) {
            controlMutex.withLock {
                native?.stop()
            }
        }
    }

    /**
     * Ask the native supervisor to reopen the stream after a route change. This is safe to call
     * repeatedly and is a no-op when the engine is idle.
     */
    fun requestRestart() {
        if (native == null) return
        scope.launch(ioDispatcher) {
            controlMutex.withLock { native.requestRestart() }
        }
    }

    /**
     * Apply analysis settings. The native config is atomic and is picked up by the audio callback
     * on its next block, so changing FFT/bands/averaging/weighting never closes the input stream.
     */
    suspend fun configureRta(settings: RtaSettings): Boolean =
        withContext(ioDispatcher) {
            controlMutex.withLock {
                native?.configureRta(
                    fftSize = settings.fftSize,
                    bandFraction = settings.bands.fraction,
                    averagingMillis = settings.averaging.millis,
                    weightingCode = settings.weighting.code,
                    peakHold = settings.peakHold,
                ) ?: false
            }
        }

    /** Restart peak-hold accumulation at the next computed FFT frame. */
    fun resetRtaPeakHold() {
        val engine = native ?: return
        scope.launch(ioDispatcher) {
            controlMutex.withLock { engine.resetRtaPeakHold() }
        }
    }

    /** Begin a fresh SPL measurement interval (Leq, extrema, peak and elapsed time). */
    fun resetSplMeasurement() {
        val engine = native ?: return
        scope.launch(ioDispatcher) {
            controlMutex.withLock { engine.resetSplMeasurement() }
        }
    }

    suspend fun configureTransfer(
        fftSize: Int,
        averagingMillis: Int,
        alignmentEnabled: Boolean,
    ): Boolean = withContext(ioDispatcher) {
        controlMutex.withLock {
            native?.configureTransfer(fftSize, averagingMillis, alignmentEnabled) ?: false
        }
    }

    fun resetTransfer() {
        val engine = native ?: return
        scope.launch(ioDispatcher) {
            controlMutex.withLock { engine.resetTransfer() }
        }
    }

    private fun parseRta(buffer: DoubleArray, count: Int): RtaSpectrum? {
        if (count < NativeInputEngine.RTA_HEADER_SIZE) return null
        val sequence = buffer[0].toLong()
        if (sequence <= 0L) return null
        val binCount = buffer[4].toInt()
        val bandCount = buffer[5].toInt()
        if (binCount < 0 || binCount > NativeInputEngine.RTA_MAX_BINS ||
            bandCount < 0 || bandCount > NativeInputEngine.RTA_MAX_BANDS
        ) {
            return null
        }
        val required = NativeInputEngine.RTA_HEADER_SIZE + 2 * binCount + 3 * bandCount
        if (count < required) return null

        var cursor = NativeInputEngine.RTA_HEADER_SIZE
        fun next(countValues: Int): FloatArray =
            FloatArray(countValues) { buffer[cursor + it].toFloat() }.also { cursor += countValues }

        val spectrum = next(binCount)
        val peak = next(binCount)
        val bandLevels = next(bandCount)
        val bandPeaks = next(bandCount)
        val bandCentres = next(bandCount)
        val weightingCode = buffer[9].toInt()
        val weighting = RtaWeighting.entries.firstOrNull { it.code == weightingCode }
            ?: RtaWeighting.Z
        return RtaSpectrum(
            sequence = sequence,
            sampleRateHz = buffer[1].toInt(),
            fftSize = buffer[2].toInt(),
            hopSize = buffer[3].toInt(),
            binSpacingHz = buffer[7].toFloat(),
            bandFraction = buffer[6].toInt(),
            averagingMillis = buffer[8].toInt(),
            weighting = weighting,
            peakHoldEnabled = buffer[10] > 0.5,
            enbw = buffer[11].toFloat(),
            spectraComputed = buffer[12].toLong(),
            spectrumDb = spectrum,
            peakHoldDb = peak,
            bandCentreHz = bandCentres,
            bandDb = bandLevels,
            bandPeakDb = bandPeaks,
        )
    }

    private fun parseSpl(buffer: DoubleArray, count: Int): SplReading? {
        if (count < NativeInputEngine.SPL_BUFFER_SIZE) return null
        val sequence = buffer[0].toLong()
        if (sequence <= 0L) return null
        val weightingCount = buffer[6].toInt()
        if (weightingCount != NativeInputEngine.SPL_WEIGHTING_COUNT) return null
        var cursor = NativeInputEngine.SPL_HEADER_SIZE
        val levels = List(weightingCount) {
            val fast = buffer[cursor++].toFloat()
            val slow = buffer[cursor++].toFloat()
            val fastMax = buffer[cursor++].toFloat()
            val slowMax = buffer[cursor++].toFloat()
            val fastMin = buffer[cursor++].toFloat()
            val slowMin = buffer[cursor++].toFloat()
            val peak = buffer[cursor++].toFloat()
            val leq = buffer[cursor++].toFloat()
            SplLevels(
                fastDbFs = fast,
                slowDbFs = slow,
                fastMaxDbFs = fastMax,
                slowMaxDbFs = slowMax,
                fastMinDbFs = fastMin,
                slowMinDbFs = slowMin,
                peakDbFs = peak,
                leqDbFs = leq,
            )
        }
        return SplReading(
            sequence = sequence,
            sampleRateHz = buffer[1].toInt(),
            elapsedMillis = buffer[2].toLong(),
            sampleCount = buffer[3].toLong(),
            floorDbFs = buffer[4].toFloat(),
            weightingFit = buffer[5] > 0.5,
            levels = levels,
        )
    }

    private fun parseTransfer(buffer: DoubleArray, count: Int): TransferSpectrum? {
        if (count < NativeInputEngine.TRANSFER_HEADER_SIZE) return null
        val sequence = buffer[0].toLong()
        if (sequence <= 0L) return null
        val binCount = buffer[4].toInt()
        if (binCount < 0 || binCount > NativeInputEngine.TRANSFER_MAX_BINS) return null
        val required = NativeInputEngine.TRANSFER_HEADER_SIZE + 3 * binCount
        if (count < required) return null
        var cursor = NativeInputEngine.TRANSFER_HEADER_SIZE
        fun next(countValues: Int): FloatArray =
            FloatArray(countValues) { buffer[cursor + it].toFloat() }.also { cursor += countValues }
        return TransferSpectrum(
            sequence = sequence,
            sampleRateHz = buffer[1].toInt(),
            fftSize = buffer[2].toInt(),
            hopSize = buffer[3].toInt(),
            binSpacingHz = buffer[9].toFloat(),
            averagingMillis = buffer[5].toInt(),
            channelCount = buffer[6].toInt(),
            alignmentEnabled = buffer[7] > 0.5,
            spectraComputed = buffer[8].toLong(),
            delaySamples = buffer[10].toInt(),
            delayMs = buffer[12].toFloat(),
            delayConfidence = buffer[11].toFloat(),
            magnitudeDb = next(binCount),
            phaseDeg = next(binCount),
            coherence = next(binCount),
        )
    }

    private fun readStatus(telemetry: DoubleArray): EngineStatus {
        val engine = native ?: return initialStatus
        if (!engine.readTelemetry(telemetry)) return initialStatus

        val phase = when (telemetry[0].toInt()) {
            1 -> EnginePhase.STARTING
            2 -> EnginePhase.RUNNING
            3 -> EnginePhase.ERROR
            else -> EnginePhase.IDLE
        }
        val errorCode = telemetry[ERROR_CODE].toInt().takeIf { it != 0 }
        val errorDetail = if (phase == EnginePhase.ERROR) engine.errorText().ifBlank { null } else null
        val sampleRate = telemetry[SAMPLE_RATE].toInt().takeIf { it > 0 }
        val running = phase == EnginePhase.RUNNING

        return EngineStatus(
            phase = phase,
            peakDbFs = if (running) telemetry[PEAK_DB].toFloat() else null,
            rmsDbFs = if (running) telemetry[RMS_DB].toFloat() else null,
            sampleRateHz = sampleRate,
            channelCount = telemetry[CHANNEL_COUNT].toInt(),
            framesPerBurst = telemetry[FRAMES_PER_BURST].toInt(),
            callbackFrames = telemetry[CALLBACK_FRAMES].toInt(),
            framesCaptured = telemetry[FRAMES_CAPTURED].toLong(),
            xRuns = telemetry[X_RUNS].toInt(),
            restarts = telemetry[RESTARTS].toInt(),
            errorCode = errorCode,
            errorDetail = errorDetail,
            exclusive = telemetry[EXCLUSIVE].toInt() != 0,
            deviceId = telemetry[DEVICE_ID].toInt().takeIf { it != 0 },
            inputPreset = null,
            engineVersion = buildInfo.engineVersion,
            oboeVersion = buildInfo.oboeVersion,
        )
    }

    private fun readBuildInfo(): EngineBuildInfo = try {
        val parts = NativeBridge.nativeBuildInfo().split('|', limit = 2)
        EngineBuildInfo(
            engineVersion = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: FALLBACK_PLATFORM_VERSION,
            oboeVersion = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "unknown",
        )
    } catch (error: Throwable) {
        Log.e("SpectraAudio", "Could not read native engine build info", error)
        EngineBuildInfo(FALLBACK_PLATFORM_VERSION, "unknown")
    }

    override fun close() {
        native?.close()
    }

    private data class EngineBuildInfo(
        val engineVersion: String,
        val oboeVersion: String,
    )

    companion object {
        const val DEFAULT_SAMPLE_RATE = 48_000
    private const val FALLBACK_PLATFORM_VERSION = "0.13.0"
        private const val ACTIVE_POLL_MS = 50L
        private const val IDLE_POLL_MS = 250L
        private const val RTA_POLL_MS = 50L
        private const val SPL_POLL_MS = 50L
        private const val TRANSFER_POLL_MS = 80L
        private const val STOP_TIMEOUT_MS = 5_000L

        private const val SAMPLE_RATE = 1
        private const val CHANNEL_COUNT = 2
        private const val FRAMES_PER_BURST = 3
        private const val CALLBACK_FRAMES = 4
        private const val FRAMES_CAPTURED = 5
        private const val X_RUNS = 6
        private const val ERROR_CODE = 7
        private const val RESTARTS = 8
        private const val EXCLUSIVE = 9
        private const val DEVICE_ID = 10
        private const val PEAK_DB = 11
        private const val RMS_DB = 12
    }
}
