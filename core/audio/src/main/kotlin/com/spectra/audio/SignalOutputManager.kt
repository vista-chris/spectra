package com.spectra.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.spectra.model.EnginePhase
import com.spectra.model.GeneratorLimits
import com.spectra.model.GeneratorNotice
import com.spectra.model.GeneratorOutputStatus
import com.spectra.model.GeneratorSettings
import java.io.Closeable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the Phase 4 Oboe output engine, its demand-driven telemetry and Android audio focus.
 *
 * Starting requests AUDIOFOCUS_GAIN for USAGE_MEDIA; any focus loss stops and abandons output.
 * Focus denial is surfaced through [notice]. Device snapshot changes ask the native supervisor to
 * fade/reopen (a no-op when not running). The generator output is kept alive independently of the
 * Activity lifecycle across workspace navigation and while the app is backgrounded.
 */
class SignalOutputManager(
    private val scope: CoroutineScope,
    context: Context?,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val native: NativeOutputEngine? = NativeOutputEngine.createOrNull()
    private val controlMutex = Mutex()
    private val audioManager = context?.applicationContext
        ?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var focusRequest: AudioFocusRequest? = null

    private val _notice = MutableStateFlow<GeneratorNotice?>(null)
    val notice: StateFlow<GeneratorNotice?> = _notice.asStateFlow()

    private val initialStatus = if (native == null) {
        GeneratorOutputStatus(
            phase = EnginePhase.UNAVAILABLE,
            errorDetail = "Native audio output engine could not be loaded on this device.",
        )
    } else {
        GeneratorOutputStatus(phase = EnginePhase.IDLE)
    }

    /**
     * Polls the native output telemetry (20 Hz while active, 4 Hz idle) while observed. Audio
     * stays entirely native; this only copies a small fixed telemetry frame.
     */
    val status: StateFlow<GeneratorOutputStatus> = flow {
        if (native == null) {
            emit(initialStatus)
            return@flow
        }
        val packed = DoubleArray(NativeOutputEngine.GENERATOR_TELEMETRY_SIZE)
        while (currentCoroutineContext().isActive) {
            val base = if (native.readTelemetry(packed)) parseGeneratorTelemetry(packed) else null
            val observed = if (base == null) {
                initialStatus.copy(
                    phase = EnginePhase.UNAVAILABLE,
                    errorDetail = "The output engine returned an invalid telemetry frame.",
                )
            } else if (base.phase == EnginePhase.ERROR) {
                base.copy(errorDetail = native.errorText().takeIf { it.isNotBlank() })
            } else {
                base
            }
            emit(observed)
            delay(if (observed.isActive) OUTPUT_ACTIVE_POLL_MS else OUTPUT_IDLE_POLL_MS)
        }
    }
        .flowOn(ioDispatcher)
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialStatus)

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> {
                _notice.value = GeneratorNotice.FOCUS_LOST
                scope.launch(ioDispatcher) {
                    controlMutex.withLock { stopLocked(clearNotice = false) }
                }
            }
        }
    }

    /** Request audio focus, configure and open the selected output route. */
    suspend fun start(settings: GeneratorSettings): Boolean = withContext(ioDispatcher) {
        controlMutex.withLock {
            val engine = native ?: return@withLock false
            if (!GeneratorLimits.isValid(settings)) return@withLock false
            _notice.value = null
            if (!requestAudioFocusLocked()) {
                _notice.value = GeneratorNotice.FOCUS_DENIED
                return@withLock false
            }
            val started = engine.start(
                preferredSampleRate = DEFAULT_SAMPLE_RATE,
                deviceId = settings.outputDeviceId ?: 0,
                settings = settings,
            )
            if (!started) abandonAudioFocusLocked()
            started
        }
    }

    /** Stop with the native fade-out path, then abandon audio focus. */
    suspend fun stop() = withContext(ioDispatcher) {
        controlMutex.withLock { stopLocked(clearNotice = true) }
    }

    /** Push live settings to the callback (no stream reopen). No-op when native is unavailable. */
    suspend fun configure(settings: GeneratorSettings): Boolean = withContext(ioDispatcher) {
        controlMutex.withLock {
            if (!GeneratorLimits.isValid(settings)) return@withLock false
            native?.configure(settings) ?: false
        }
    }

    /** Route/device change hint; the native supervisor fades/reopens only if output is active. */
    fun requestRestart() {
        val engine = native ?: return
        scope.launch(ioDispatcher) { controlMutex.withLock { engine.requestRestart() } }
    }

    private fun stopLocked(clearNotice: Boolean) {
        native?.stop()
        abandonAudioFocusLocked()
        if (clearNotice) _notice.value = null
    }

    private fun requestAudioFocusLocked(): Boolean {
        val manager = audioManager ?: return true
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(focusListener, mainHandler)
            .build()
            .also { focusRequest = it }
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocusLocked() {
        val request = focusRequest ?: return
        audioManager?.abandonAudioFocusRequest(request)
    }

    override fun close() {
        native?.let {
            it.stop()
            it.close()
        }
        abandonAudioFocusLocked()
        mainHandler.removeCallbacksAndMessages(null)
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 48000
        private const val OUTPUT_ACTIVE_POLL_MS = 50L
        private const val OUTPUT_IDLE_POLL_MS = 250L
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Decode the fixed 18-double native output telemetry layout. Numeric state mapping is explicit:
 * native EngineState 0=Idle,1=Starting,2=Running,3=Error,4=Unavailable.
 */
internal fun parseGeneratorTelemetry(buffer: DoubleArray): GeneratorOutputStatus? {
    if (buffer.size < NativeOutputEngine.GENERATOR_TELEMETRY_SIZE) return null
    val phase = when (buffer[1].toInt()) {
        0 -> EnginePhase.IDLE
        1 -> EnginePhase.STARTING
        2 -> EnginePhase.RUNNING
        3 -> EnginePhase.ERROR
        4 -> EnginePhase.UNAVAILABLE
        else -> return null
    }
    val sampleRate = buffer[2].toInt().takeIf { it > 0 }
    val channels = buffer[3].toInt().coerceAtLeast(0)
    val peak = buffer[15].toFloat().takeIf { it.isFinite() && it > -119.5f }
    val rms = buffer[16].toFloat().takeIf { it.isFinite() && it > -119.5f }
    return GeneratorOutputStatus(
        phase = phase,
        sampleRateHz = sampleRate,
        channelCount = channels,
        framesPerBurst = buffer[4].toInt().coerceAtLeast(0),
        callbackFrames = buffer[5].toInt().coerceAtLeast(0),
        framesRendered = buffer[6].toLong().coerceAtLeast(0),
        elapsedMillis = buffer[7].toLong().coerceAtLeast(0),
        xRuns = buffer[8].toInt().coerceAtLeast(0),
        restarts = buffer[10].toInt().coerceAtLeast(0),
        clippedSamples = buffer[14].toLong().coerceAtLeast(0),
        peakDbFs = peak,
        rmsDbFs = rms,
        exclusive = buffer[11] > 0.5,
        deviceId = buffer[12].toInt().takeIf { it > 0 },
        signalActive = buffer[13] > 0.5,
        errorCode = buffer[9].toInt().takeIf { it != 0 },
    )
}
