package com.spectra.app

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.spectra.model.AudioRouteSnapshot
import com.spectra.model.DashboardModule
import com.spectra.model.EngineStatus
import com.spectra.model.GeneratorOutputStatus
import com.spectra.model.GeneratorSettings
import com.spectra.model.MicrophoneSelection
import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedImpulseReflection
import com.spectra.model.RtaSettings
import com.spectra.model.RtaSpectrum
import com.spectra.model.SavedTrace
import com.spectra.model.SessionDetail
import com.spectra.model.SessionSummary
import com.spectra.model.SplCalibration
import com.spectra.model.SplReading
import com.spectra.model.SplRun
import com.spectra.model.SplSettings
import com.spectra.model.SplTimeWeighting
import com.spectra.model.SplWeighting
import com.spectra.model.ThemeMode
import com.spectra.model.TransferSpectrum
import com.spectra.model.TransferSettings
import com.spectra.model.TransferTrace
import com.spectra.model.TransferTracePayload
import com.spectra.model.TraceKind
import com.spectra.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.spectra.app.feature.impulse.ImpulseResult

/**
 * Phase 1 application state: preferences, Android audio endpoints, permission state and the
 * input-health monitor. Feature ViewModels arrive with their own modules in later phases.
 */
class MainViewModel(
    application: Application,
    private val container: AppContainer,
) : AndroidViewModel(application) {
    val preferences: StateFlow<UserPreferences> = container.preferences.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPreferences(),
        )

    /** Live FFT frames; polled only while the RTA screen subscribes. */
    val rtaSpectrum: StateFlow<RtaSpectrum?> = container.audioEngine.rtaSpectrum

    /** Live SPL detector frames (relative dBFS for Z/A/C); polled only while SPL is visible. */
    val splReading: StateFlow<SplReading?> = container.audioEngine.splReading

    /** Live dual-channel H1 frames; only polled while the Transfer Function workspace subscribes. */
    val transferSpectrum: StateFlow<TransferSpectrum?> = container.audioEngine.transferSpectrum

    private val _transferTraces = MutableStateFlow<List<TransferTrace>>(emptyList())
    val transferTraces: StateFlow<List<TransferTrace>> = _transferTraces

    /** Room-backed library rows and the currently opened session (Phase 7). */
    val sessions: StateFlow<List<SessionSummary>> = container.sessions.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _openedSessionId = MutableStateFlow<Long?>(null)
    val openedSessionId: StateFlow<Long?> = _openedSessionId

    @OptIn(ExperimentalCoroutinesApi::class)
    val openedSession: StateFlow<SessionDetail?> = _openedSessionId
        .flatMapLatest { id -> if (id == null) flowOf(null) else container.sessions.observeSession(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Remembers that the current foreground workspace asked for 2-channel capture. */
    private var transferCaptureRequested = false

    /** Output-engine lifecycle/telemetry for the Phase 4 signal generator. */
    val generatorStatus: StateFlow<GeneratorOutputStatus> = container.generator.status

    /** Audio-focus / output notices that are not part of native telemetry. */
    val generatorNotice = container.generator.notice

    private val microphoneGranted = MutableStateFlow(hasMicrophonePermission())
    private val permissionDenied = MutableStateFlow(false)

    /**
     * A bounded history of smoothed RMS readings in dBFS, sampled only while the engine reports a
     * live input. It exists to feed the compact monitor chart, not as measurement storage.
     */
    private val levelHistory: StateFlow<List<Float>> = container.audioEngine.status
        .scan(emptyList<Float>()) { history, status ->
            val rms = status.rmsDbFs
            if (status.isRunning && rms != null) {
                (history + rms).takeLast(HISTORY_POINTS)
            } else {
                emptyList()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val uiState: StateFlow<SpectraUiState> = combine(
        container.audioEngine.status,
        container.devices.snapshot,
        microphoneGranted,
        permissionDenied,
        levelHistory,
    ) { engine, routes, granted, denied, history ->
        SpectraUiState(
            engine = engine,
            routes = routes,
            microphonePermissionGranted = granted,
            microphonePermissionDenied = denied,
            levelHistory = history,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SpectraUiState(
            engine = container.audioEngine.status.value,
            routes = container.devices.snapshot.value,
            microphonePermissionGranted = microphoneGranted.value,
        ),
    )

    init {
        // A connection change is a hint for the native supervisor to reopen a running stream.
        // The repository StateFlow is conflated, so unchanged refreshes produce no work here.
        viewModelScope.launch {
            container.devices.snapshot
                .drop(1)
                .collect {
                    container.audioEngine.requestRestart()
                    container.generator.requestRestart()
                }
        }
    }

    /** Refresh the permission snapshot and return whether recording is currently granted. */
    fun refreshMicrophonePermission(): Boolean {
        val granted = hasMicrophonePermission()
        microphoneGranted.value = granted
        if (granted) permissionDenied.value = false
        return granted
    }

    fun onMicrophonePermissionResult(granted: Boolean) {
        microphoneGranted.value = granted
        permissionDenied.value = !granted
        if (granted) startMonitoring()
    }

    fun startMonitoring() {
        if (!hasMicrophonePermission()) {
            refreshMicrophonePermission()
            return
        }
        viewModelScope.launch {
            val current = container.preferences.preferences.first()
            val inputDeviceId = MicrophoneSelection.resolveDeviceId(
                preferredId = current.microphoneDeviceId,
                inputs = container.devices.snapshot.value.inputs,
            )
            val channels = if (transferCaptureRequested) 2 else 1
            val started = container.audioEngine.start(
                inputDeviceId = inputDeviceId,
                preferredChannels = channels,
            )
            if (started && transferCaptureRequested) {
                val transfer = current.transfer.normalized
                container.audioEngine.configureTransfer(
                    fftSize = transfer.fftSize,
                    averagingMillis = transfer.averaging.millis,
                    alignmentEnabled = transfer.alignmentEnabled,
                )
            }
        }
    }

    fun stopMonitoring() {
        viewModelScope.launch { container.audioEngine.stop() }
    }

    fun onAppBackgrounded() {
        // Input monitoring is foreground-only. The signal generator owns an independent output
        // stream and keeps playing across screens and in the background until explicitly stopped.
        viewModelScope.launch {
            container.audioEngine.stop()
        }
    }

    fun refreshDevices() {
        container.devices.refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferences.setThemeMode(mode) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setHapticsEnabled(enabled) }
    }

    /** Persist the microphone choice (null = automatic/top-first) and apply it to a running input. */
    fun setMicrophoneDeviceId(deviceId: Int?) {
        viewModelScope.launch {
            container.preferences.setMicrophoneDeviceId(deviceId)
            if (container.audioEngine.status.value.isActive) {
                val requested = MicrophoneSelection.resolveDeviceId(
                    preferredId = deviceId,
                    inputs = container.devices.snapshot.value.inputs,
                )
                container.audioEngine.stop()
                val channels = if (transferCaptureRequested) 2 else 1
                container.audioEngine.start(inputDeviceId = requested, preferredChannels = channels)
            }
        }
    }

    fun setDashboardModuleEnabled(module: DashboardModule, enabled: Boolean) {
        viewModelScope.launch { container.preferences.setDashboardModuleEnabled(module, enabled) }
    }

    fun updateRtaSettings(transform: (RtaSettings) -> RtaSettings) {
        viewModelScope.launch {
            container.preferences.updateRtaSettings(transform)
        }
    }

    fun configureRta(settings: RtaSettings) {
        viewModelScope.launch { container.audioEngine.configureRta(settings) }
    }

    fun resetRtaPeakHold() {
        container.audioEngine.resetRtaPeakHold()
    }

    fun updateSplSettings(transform: (SplSettings) -> SplSettings) {
        viewModelScope.launch { container.preferences.updateSplSettings(transform) }
    }

    fun resetSplMeasurement() {
        container.audioEngine.resetSplMeasurement()
    }

    /**
     * Capture a calibration from the current live Z-weighted Fast reading. Returns false when the
     * input is not live, the reading is at/below the usable floor, or the entered calibrator level
     * is out of range; nothing is persisted in that case.
     */
    fun saveSplCalibration(calibratorLevelDbSpl: Float, note: String): Boolean {
        val frame = splReading.value ?: return false
        if (!uiState.value.engine.isRunning) return false
        val measured = frame.levelsFor(SplWeighting.Z)?.fastDbFs ?: return false
        if (measured < SplCalibration.MIN_MEASURED_DBFS) return false
        val calibration = SplCalibration.validated(
            calibratorLevelDbSpl = calibratorLevelDbSpl,
            measuredLevelDbFs = measured,
            calibratedAtEpochMillis = System.currentTimeMillis(),
            note = note,
        ) ?: return false
        viewModelScope.launch { container.preferences.setSplCalibration(calibration) }
        return true
    }

    fun clearSplCalibration() {
        viewModelScope.launch { container.preferences.clearSplCalibration() }
    }

    /**
     * Snapshot the current calibrated interval into bounded history. Fast/Slow only selects which
     * extrema are stored; Leq and peak are independent of that view selection.
     */
    fun saveSplRun(): Boolean {
        val preferences = preferences.value
        val calibration = preferences.splCalibration?.takeIf { it.isValid } ?: return false
        val frame = splReading.value ?: return false
        if (!uiState.value.engine.isRunning || frame.elapsedMillis <= 0L) return false
        val settings = preferences.spl
        val levels = frame.levelsFor(settings.weighting) ?: return false
        if (levels.peakDbFs <= frame.floorDbFs + 0.05f) return false
        val offset = calibration.offsetDb
        val maximum = when (settings.timeWeighting) {
            SplTimeWeighting.FAST -> levels.fastMaxDbFs
            SplTimeWeighting.SLOW -> levels.slowMaxDbFs
        }
        val run = SplRun(
            timestampMillis = System.currentTimeMillis(),
            durationMillis = frame.elapsedMillis,
            weighting = settings.weighting,
            timeWeighting = settings.timeWeighting,
            leqDbSpl = levels.leqDbFs + offset,
            peakDbSpl = levels.peakDbFs + offset,
            maxLevelDbSpl = maximum + offset,
            calibration = calibration,
        ).takeIf { it.isValid } ?: return false
        viewModelScope.launch { container.preferences.addSplRun(run) }
        return true
    }

    fun clearSplRuns() {
        viewModelScope.launch { container.preferences.clearSplRuns() }
    }

    /**
     * Persist generator controls atomically and push the actually stored value to the live output
     * engine. Invalid numeric/range values are normalized by the repository/model.
     */
    fun updateGeneratorSettings(transform: (GeneratorSettings) -> GeneratorSettings) {
        viewModelScope.launch {
            val updated = container.preferences.updateGeneratorSettings(transform)
            container.generator.configure(updated)
        }
    }

    /**
     * Transfer Function workspace owns the input in real stereo (channel 1 reference, channel 2
     * measurement). A running mono stream is reopened; if stereo cannot open, the native start
     * failure falls back to normal mono monitoring and the analyzer frame stays empty.
     */
    fun startTransferCapture() {
        if (!hasMicrophonePermission()) {
            refreshMicrophonePermission()
            return
        }
        transferCaptureRequested = true
        viewModelScope.launch {
            val current = container.preferences.preferences.first()
            val inputDeviceId = MicrophoneSelection.resolveDeviceId(
                preferredId = current.microphoneDeviceId,
                inputs = container.devices.snapshot.value.inputs,
            )
            val started = container.audioEngine.start(
                inputDeviceId = inputDeviceId,
                preferredChannels = 2,
            )
            if (started) {
                val transfer = current.transfer.normalized
                container.audioEngine.configureTransfer(
                    fftSize = transfer.fftSize,
                    averagingMillis = transfer.averaging.millis,
                    alignmentEnabled = transfer.alignmentEnabled,
                )
            } else {
                transferCaptureRequested = false
                container.audioEngine.start(
                    inputDeviceId = inputDeviceId,
                    preferredChannels = 1,
                )
            }
        }
    }

    /** Leaving the workspace restores the normal single-channel monitoring stream. */
    fun restoreMonoAfterTransfer() {
        transferCaptureRequested = false
        viewModelScope.launch {
            val current = container.preferences.preferences.first()
            val inputDeviceId = MicrophoneSelection.resolveDeviceId(
                preferredId = current.microphoneDeviceId,
                inputs = container.devices.snapshot.value.inputs,
            )
            if (container.audioEngine.status.value.isActive) {
                container.audioEngine.stop()
                container.audioEngine.start(
                    inputDeviceId = inputDeviceId,
                    preferredChannels = 1,
                )
            }
        }
    }

    fun updateTransferSettings(transform: (TransferSettings) -> TransferSettings) {
        viewModelScope.launch {
            val updated = container.preferences.updateTransferSettings(transform)
            container.audioEngine.configureTransfer(
                fftSize = updated.fftSize,
                averagingMillis = updated.averaging.millis,
                alignmentEnabled = updated.alignmentEnabled,
            )
        }
    }

    fun resetTransferAverage() {
        container.audioEngine.resetTransfer()
    }

    /** Capture the currently displayed live transfer frame as a bounded comparison trace. */
    fun captureTransferTrace() {
        val frame = transferSpectrum.value ?: return
        if (!frame.isDualChannel) return
        val engine = uiState.value.engine
        if (!engine.isRunning || engine.channelCount < 2) return
        _transferTraces.update { traces ->
            (traces + TransferTrace(System.currentTimeMillis(), frame)).takeLast(3)
        }
    }

    fun clearTransferTraces() {
        _transferTraces.value = emptyList()
    }

    fun openSession(sessionId: Long?) {
        _openedSessionId.value = sessionId
    }

    suspend fun createSession(name: String, notes: String = ""): Long =
        container.sessions.createSession(name, notes)

    suspend fun updateSession(sessionId: Long, name: String, notes: String) {
        container.sessions.updateSession(sessionId, name, notes)
    }

    suspend fun deleteSession(sessionId: Long) {
        container.sessions.deleteSession(sessionId)
        if (_openedSessionId.value == sessionId) _openedSessionId.value = null
    }

    suspend fun updateTrace(traceId: Long, title: String, note: String) {
        container.sessions.updateTrace(traceId, title, note)
    }

    suspend fun deleteTrace(traceId: Long) {
        container.sessions.deleteTrace(traceId)
    }

    suspend fun saveTransferTrace(
        sessionId: Long,
        spectrum: TransferSpectrum,
        title: String,
        note: String = "",
    ): Long = container.sessions.addTrace(
        sessionId = sessionId,
        kind = TraceKind.TRANSFER,
        title = title,
        payload = TransferTracePayload.from(spectrum),
        note = note,
    )

    suspend fun saveImpulseTrace(
        sessionId: Long,
        result: ImpulseResult,
        title: String,
        note: String = "",
    ): Long = container.sessions.addTrace(
        sessionId = sessionId,
        kind = TraceKind.IMPULSE,
        title = title,
        payload = ImpulseTracePayload(
            sampleRateHz = result.sampleRateHz,
            fftSize = result.fftSize,
            windowMillis = result.windowMillis,
            arrivalIndex = result.arrivalIndex,
            arrivalMillis = result.arrivalMillis,
            reliableFraction = result.reliableFraction,
            coherenceGate = result.coherenceGate,
            impulse = result.impulse.copyOf(),
            etcDb = result.etcDb.copyOf(),
            reflections = result.reflections.map {
                SavedImpulseReflection(it.relativeMillis, it.levelDb, it.extraDistanceMeters)
            },
            edtSeconds = result.edtSeconds,
            t20Seconds = result.t20Seconds,
            t30Seconds = result.t30Seconds,
        ),
        note = note,
    )

    fun startGenerator() {
        val settings = preferences.value.generator
        viewModelScope.launch {
            val started = container.generator.start(settings)
            if (started) {
                GeneratorPlaybackService.start(getApplication())
            }
        }
    }

    fun stopGenerator() {
        viewModelScope.launch {
            container.generator.stop()
            GeneratorPlaybackService.stop(getApplication())
        }
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val HISTORY_POINTS = 48
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(application: SpectraApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(MainViewModel::class.java)) {
                        "Unknown ViewModel: ${modelClass.name}"
                    }
                    return MainViewModel(application, application.container) as T
                }
            }
    }
}

data class SpectraUiState(
    val engine: EngineStatus = EngineStatus(),
    val routes: AudioRouteSnapshot = AudioRouteSnapshot(),
    val microphonePermissionGranted: Boolean = false,
    val microphonePermissionDenied: Boolean = false,
    val levelHistory: List<Float> = emptyList(),
)
