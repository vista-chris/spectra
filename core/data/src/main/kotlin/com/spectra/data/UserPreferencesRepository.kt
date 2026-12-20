package com.spectra.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spectra.model.DashboardModule
import com.spectra.model.DashboardSettings
import com.spectra.model.RTA_DEFAULT_FFT_SIZE
import com.spectra.model.RTA_FFT_SIZES
import com.spectra.model.GeneratorLimits
import com.spectra.model.GeneratorSettings
import com.spectra.model.GeneratorWaveform
import com.spectra.model.RtaAveraging
import com.spectra.model.RtaBandResolution
import com.spectra.model.RtaSettings
import com.spectra.model.RtaView
import com.spectra.model.RtaWeighting
import com.spectra.model.SplCalibration
import com.spectra.model.SplRun
import com.spectra.model.SplRunCodec
import com.spectra.model.SplSettings
import com.spectra.model.SplTimeWeighting
import com.spectra.model.SplWeighting
import com.spectra.model.SweepCurve
import com.spectra.model.ThemeMode
import com.spectra.model.TRANSFER_DEFAULT_FFT_SIZE
import com.spectra.model.TRANSFER_FFT_SIZES
import com.spectra.model.TransferAveraging
import com.spectra.model.TransferSettings
import com.spectra.model.UserPreferences
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** One DataStore instance per process, owned by the application Context. */
val Context.spectraPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "spectra_preferences",
)

/**
 * Small, typed preferences layer. Measurement/session persistence arrives with the Room-backed
 * session store in Phase 7; preferences do not belong in that relational store.
 */
class UserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { stored ->
            UserPreferences(
                themeMode = ThemeMode.fromStorage(stored[KEY_THEME_MODE]),
                hapticsEnabled = stored[KEY_HAPTICS] ?: true,
                rta = readRtaSettings(stored),
                spl = readSplSettings(stored),
                splCalibration = readSplCalibration(stored),
                splRuns = SplRunCodec.decode(stored[KEY_SPL_RUNS]),
                generator = readGeneratorSettings(stored),
                dashboard = DashboardSettings(
                    rtaEnabled = stored[KEY_DASHBOARD_RTA_ENABLED] ?: true,
                    splEnabled = stored[KEY_DASHBOARD_SPL_ENABLED] ?: true,
                    spectroEnabled = stored[KEY_DASHBOARD_SPECTRO_ENABLED] ?: true,
                ),
                microphoneDeviceId = stored[KEY_MICROPHONE_DEVICE_ID]?.takeIf { it > 0 },
                transfer = TransferSettings(
                    fftSize = stored[KEY_TRANSFER_FFT_SIZE]
                        ?.takeIf { it in TRANSFER_FFT_SIZES }
                        ?: TRANSFER_DEFAULT_FFT_SIZE,
                    averaging = parseEnum(stored[KEY_TRANSFER_AVERAGING], TransferAveraging.FAST),
                    alignmentEnabled = stored[KEY_TRANSFER_ALIGNMENT] ?: false,
                ),
            )
        }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences -> preferences[KEY_THEME_MODE] = themeMode.storageValue }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[KEY_HAPTICS] = enabled }
    }

    /** Null stores automatic microphone choice (top mic preferred on multi-mic phones). */
    suspend fun setMicrophoneDeviceId(deviceId: Int?) {
        dataStore.edit { preferences ->
            val validId = deviceId?.takeIf { it > 0 }
            if (validId != null) {
                preferences[KEY_MICROPHONE_DEVICE_ID] = validId
            } else {
                preferences.remove(KEY_MICROPHONE_DEVICE_ID)
            }
        }
    }

    /** Persist one main-dashboard module visibility choice. Defaults are all enabled. */
    suspend fun setDashboardModuleEnabled(module: DashboardModule, enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[dashboardKey(module)] = enabled
        }
    }

    private fun dashboardKey(module: DashboardModule) = when (module) {
        DashboardModule.RTA -> KEY_DASHBOARD_RTA_ENABLED
        DashboardModule.SPL -> KEY_DASHBOARD_SPL_ENABLED
        DashboardModule.SPECTRO -> KEY_DASHBOARD_SPECTRO_ENABLED
    }

    suspend fun setRtaSettings(settings: RtaSettings) {
        dataStore.edit { preferences ->
            writeRtaSettings(preferences, settings.normalized)
        }
    }

    suspend fun updateTransferSettings(
        transform: (TransferSettings) -> TransferSettings,
    ): TransferSettings {
        var updated = TransferSettings.Default
        dataStore.edit { preferences ->
            updated = transform(
                TransferSettings(
                    fftSize = preferences[KEY_TRANSFER_FFT_SIZE]
                        ?.takeIf { it in TRANSFER_FFT_SIZES }
                        ?: TRANSFER_DEFAULT_FFT_SIZE,
                    averaging = parseEnum(
                        preferences[KEY_TRANSFER_AVERAGING],
                        TransferAveraging.FAST,
                    ),
                    alignmentEnabled = preferences[KEY_TRANSFER_ALIGNMENT] ?: false,
                ),
            ).normalized
            preferences[KEY_TRANSFER_FFT_SIZE] = updated.fftSize
            preferences[KEY_TRANSFER_AVERAGING] = updated.averaging.name
            preferences[KEY_TRANSFER_ALIGNMENT] = updated.alignmentEnabled
        }
        return updated
    }

    /**
     * Serialize read-modify-write updates inside one DataStore edit. This keeps rapid control
     * changes (for example weighting then FFT size) from overwriting one another with a stale
     * preferences snapshot.
     */
    suspend fun updateRtaSettings(transform: (RtaSettings) -> RtaSettings) {
        dataStore.edit { preferences ->
            writeRtaSettings(preferences, transform(readRtaSettings(preferences)).normalized)
        }
    }

    private fun readRtaSettings(preferences: Preferences): RtaSettings = RtaSettings(
        fftSize = preferences[KEY_RTA_FFT_SIZE]
            ?.takeIf { it in RTA_FFT_SIZES }
            ?: RTA_DEFAULT_FFT_SIZE,
        bands = parseEnum(preferences[KEY_RTA_BANDS], RtaBandResolution.THIRD),
        averaging = parseEnum(preferences[KEY_RTA_AVERAGING], RtaSettings.Default.averaging),
        weighting = parseEnum(preferences[KEY_RTA_WEIGHTING], RtaWeighting.Z),
        peakHold = preferences[KEY_RTA_PEAK_HOLD] ?: true,
        view = parseEnum(preferences[KEY_RTA_VIEW], RtaView.BANDS),
    )

    private fun writeRtaSettings(preferences: MutablePreferences, settings: RtaSettings) {
        preferences[KEY_RTA_FFT_SIZE] = settings.fftSize
        preferences[KEY_RTA_BANDS] = settings.bands.name
        preferences[KEY_RTA_AVERAGING] = settings.averaging.name
        preferences[KEY_RTA_WEIGHTING] = settings.weighting.name
        preferences[KEY_RTA_PEAK_HOLD] = settings.peakHold
        preferences[KEY_RTA_VIEW] = settings.view.name
    }

    suspend fun setSplSettings(settings: SplSettings) {
        dataStore.edit { preferences -> writeSplSettings(preferences, settings) }
    }

    suspend fun updateSplSettings(transform: (SplSettings) -> SplSettings) {
        dataStore.edit { preferences ->
            writeSplSettings(preferences, transform(readSplSettings(preferences)))
        }
    }

    private fun readSplSettings(preferences: Preferences): SplSettings = SplSettings(
        weighting = parseEnum(preferences[KEY_SPL_WEIGHTING], SplWeighting.A),
        timeWeighting = parseEnum(preferences[KEY_SPL_TIME_WEIGHTING], SplTimeWeighting.FAST),
    )

    private fun writeSplSettings(preferences: MutablePreferences, settings: SplSettings) {
        preferences[KEY_SPL_WEIGHTING] = settings.weighting.name
        preferences[KEY_SPL_TIME_WEIGHTING] = settings.timeWeighting.name
    }

    /** Store one validated calibration atomically; an invalid record is ignored. */
    suspend fun setSplCalibration(calibration: SplCalibration) {
        if (!calibration.isValid) return
        dataStore.edit { preferences ->
            preferences[KEY_SPL_CALIBRATOR_DB] = calibration.calibratorLevelDbSpl
            preferences[KEY_SPL_MEASURED_DBFS] = calibration.measuredLevelDbFs
            preferences[KEY_SPL_CALIBRATED_AT] = calibration.calibratedAtEpochMillis
            preferences[KEY_SPL_CAL_NOTE] = calibration.note
        }
    }

    suspend fun clearSplCalibration() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_SPL_CALIBRATOR_DB)
            preferences.remove(KEY_SPL_MEASURED_DBFS)
            preferences.remove(KEY_SPL_CALIBRATED_AT)
            preferences.remove(KEY_SPL_CAL_NOTE)
        }
    }

    private fun readSplCalibration(preferences: Preferences): SplCalibration? {
        val calibratorDb = preferences[KEY_SPL_CALIBRATOR_DB] ?: return null
        val measuredDbFs = preferences[KEY_SPL_MEASURED_DBFS] ?: return null
        val calibratedAt = preferences[KEY_SPL_CALIBRATED_AT] ?: return null
        return SplCalibration.validated(
            calibratorLevelDbSpl = calibratorDb,
            measuredLevelDbFs = measuredDbFs,
            calibratedAtEpochMillis = calibratedAt,
            note = preferences[KEY_SPL_CAL_NOTE] ?: "",
        )
    }

    /** Add a snapshot newest-first with the bounded history codec (max 20 runs). */
    suspend fun addSplRun(run: SplRun) {
        if (!run.isValid) return
        dataStore.edit { preferences ->
            val existing = SplRunCodec.decode(preferences[KEY_SPL_RUNS])
            val updated = (listOf(run) + existing).take(SplRunCodec.MAX_RUNS)
            preferences[KEY_SPL_RUNS] = SplRunCodec.encode(updated)
        }
    }

    suspend fun clearSplRuns() {
        dataStore.edit { preferences -> preferences.remove(KEY_SPL_RUNS) }
    }

    suspend fun setGeneratorSettings(settings: GeneratorSettings) {
        dataStore.edit { preferences ->
            writeGeneratorSettings(preferences, GeneratorLimits.normalized(settings))
        }
    }

    /**
     * Atomic read-modify-write for generator controls. Invalid transform results are ignored, so
     * the audio engine is never handed an unsafe configuration. Returns the settings actually
     * persisted; callers push that value to the live output engine.
     */
    suspend fun updateGeneratorSettings(
        transform: (GeneratorSettings) -> GeneratorSettings,
    ): GeneratorSettings {
        var applied = GeneratorSettings.Default
        dataStore.edit { preferences ->
            val current = readGeneratorSettings(preferences)
            val candidate = GeneratorLimits.normalized(transform(current))
            val next = if (GeneratorLimits.isValid(candidate)) candidate else current
            writeGeneratorSettings(preferences, next)
            applied = next
        }
        return applied
    }

    private fun readGeneratorSettings(preferences: Preferences): GeneratorSettings {
        val raw = GeneratorSettings(
            waveform = parseEnum(preferences[KEY_GENERATOR_WAVEFORM], GeneratorWaveform.SINE),
            sweepCurve = parseEnum(preferences[KEY_GENERATOR_SWEEP_CURVE], SweepCurve.LOGARITHMIC),
            frequencyHz = preferences[KEY_GENERATOR_FREQUENCY_HZ]
                ?: GeneratorLimits.DEFAULT_FREQUENCY_HZ,
            sweepStartHz = preferences[KEY_GENERATOR_SWEEP_START_HZ]
                ?: GeneratorLimits.DEFAULT_SWEEP_START_HZ,
            sweepEndHz = preferences[KEY_GENERATOR_SWEEP_END_HZ]
                ?: GeneratorLimits.DEFAULT_SWEEP_END_HZ,
            sweepDurationSeconds = preferences[KEY_GENERATOR_SWEEP_DURATION_S]
                ?: GeneratorLimits.DEFAULT_SWEEP_DURATION_SECONDS,
            levelDbFsRms = preferences[KEY_GENERATOR_LEVEL_DBFS]
                ?: GeneratorLimits.DEFAULT_LEVEL_DBFS_RMS,
            outputDeviceId = preferences[KEY_GENERATOR_OUTPUT_DEVICE_ID]?.takeIf { it > 0 },
        )
        val normalized = GeneratorLimits.normalized(raw)
        return if (GeneratorLimits.isValid(normalized)) normalized else GeneratorSettings.Default
    }

    private fun writeGeneratorSettings(
        preferences: MutablePreferences,
        settings: GeneratorSettings,
    ) {
        preferences[KEY_GENERATOR_WAVEFORM] = settings.waveform.name
        preferences[KEY_GENERATOR_SWEEP_CURVE] = settings.sweepCurve.name
        preferences[KEY_GENERATOR_FREQUENCY_HZ] = settings.frequencyHz
        preferences[KEY_GENERATOR_SWEEP_START_HZ] = settings.sweepStartHz
        preferences[KEY_GENERATOR_SWEEP_END_HZ] = settings.sweepEndHz
        preferences[KEY_GENERATOR_SWEEP_DURATION_S] = settings.sweepDurationSeconds
        preferences[KEY_GENERATOR_LEVEL_DBFS] = settings.levelDbFsRms
        val outputId = settings.outputDeviceId
        if (outputId != null) {
            preferences[KEY_GENERATOR_OUTPUT_DEVICE_ID] = outputId
        } else {
            preferences.remove(KEY_GENERATOR_OUTPUT_DEVICE_ID)
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        val KEY_MICROPHONE_DEVICE_ID = intPreferencesKey("microphone_device_id")
        val KEY_DASHBOARD_RTA_ENABLED = booleanPreferencesKey("dashboard_rta_enabled")
        val KEY_DASHBOARD_SPL_ENABLED = booleanPreferencesKey("dashboard_spl_enabled")
        val KEY_DASHBOARD_SPECTRO_ENABLED = booleanPreferencesKey("dashboard_spectro_enabled")
        val KEY_RTA_FFT_SIZE = intPreferencesKey("rta_fft_size")
        val KEY_RTA_BANDS = stringPreferencesKey("rta_band_resolution")
        val KEY_RTA_AVERAGING = stringPreferencesKey("rta_averaging")
        val KEY_RTA_WEIGHTING = stringPreferencesKey("rta_weighting")
        val KEY_RTA_PEAK_HOLD = booleanPreferencesKey("rta_peak_hold")
        val KEY_RTA_VIEW = stringPreferencesKey("rta_view")
        val KEY_TRANSFER_FFT_SIZE = intPreferencesKey("transfer_fft_size")
        val KEY_TRANSFER_AVERAGING = stringPreferencesKey("transfer_averaging")
        val KEY_TRANSFER_ALIGNMENT = booleanPreferencesKey("transfer_alignment")
        val KEY_SPL_WEIGHTING = stringPreferencesKey("spl_weighting")
        val KEY_SPL_TIME_WEIGHTING = stringPreferencesKey("spl_time_weighting")
        val KEY_SPL_CALIBRATOR_DB = floatPreferencesKey("spl_calibrator_level_db")
        val KEY_SPL_MEASURED_DBFS = floatPreferencesKey("spl_measured_level_dbfs")
        val KEY_SPL_CALIBRATED_AT = longPreferencesKey("spl_calibrated_at_ms")
        val KEY_SPL_CAL_NOTE = stringPreferencesKey("spl_calibration_note")
        val KEY_SPL_RUNS = stringPreferencesKey("spl_runs")
        val KEY_GENERATOR_WAVEFORM = stringPreferencesKey("generator_waveform")
        val KEY_GENERATOR_SWEEP_CURVE = stringPreferencesKey("generator_sweep_curve")
        val KEY_GENERATOR_FREQUENCY_HZ = floatPreferencesKey("generator_frequency_hz")
        val KEY_GENERATOR_SWEEP_START_HZ = floatPreferencesKey("generator_sweep_start_hz")
        val KEY_GENERATOR_SWEEP_END_HZ = floatPreferencesKey("generator_sweep_end_hz")
        val KEY_GENERATOR_SWEEP_DURATION_S = floatPreferencesKey("generator_sweep_duration_s")
        val KEY_GENERATOR_LEVEL_DBFS = floatPreferencesKey("generator_level_dbfs_rms")
        val KEY_GENERATOR_OUTPUT_DEVICE_ID = intPreferencesKey("generator_output_device_id")
    }
}

private inline fun <reified T : Enum<T>> parseEnum(value: String?, default: T): T =
    value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
