package com.spectra.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.model.RTA_FFT_SIZES
import com.spectra.model.RtaAveraging
import com.spectra.model.RtaBandResolution
import com.spectra.model.RtaView
import com.spectra.model.RtaWeighting

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory(application as SpectraApplication)
    }
    private var pendingDebugStartInput = false
    private var pendingDebugRtaExtras: Intent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        captureDebugIntent(intent)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            SpectraTheme(themeMode = preferences.themeMode) {
                SpectraApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshMicrophonePermission()
        viewModel.refreshDevices()
        applyDebugRtaExtras()
        if (pendingDebugStartInput) {
            pendingDebugStartInput = false
            viewModel.startMonitoring()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDebugIntent(intent)
        applyDebugRtaExtras()
        if (pendingDebugStartInput) {
            pendingDebugStartInput = false
            viewModel.refreshMicrophonePermission()
            viewModel.startMonitoring()
        }
    }

    /**
     * Debug-build automation hook for on-device smoke verification. It is compiled out of release
     * behaviour by the BuildConfig.DEBUG guard and never bypasses Android's RECORD_AUDIO grant.
     */
    private fun captureDebugIntent(intent: Intent?) {
        pendingDebugStartInput = BuildConfig.DEBUG &&
            intent?.getBooleanExtra(EXTRA_DEBUG_START_INPUT, false) == true
        pendingDebugRtaExtras = if (BuildConfig.DEBUG && intent != null && hasDebugRtaExtras(intent)) {
            intent
        } else {
            null
        }
    }

    private fun hasDebugRtaExtras(intent: Intent): Boolean =
        intent.hasExtra(EXTRA_DEBUG_RTA_VIEW) ||
            intent.hasExtra(EXTRA_DEBUG_RTA_WEIGHTING) ||
            intent.hasExtra(EXTRA_DEBUG_RTA_FFT) ||
            intent.hasExtra(EXTRA_DEBUG_RTA_BAND) ||
            intent.hasExtra(EXTRA_DEBUG_RTA_AVERAGING) ||
            intent.hasExtra(EXTRA_DEBUG_RTA_PEAK)

    /** Debug-build-only controls for ADB-driven device verification of persisted RTA settings. */
    private fun applyDebugRtaExtras() {
        val extras = pendingDebugRtaExtras ?: return
        pendingDebugRtaExtras = null
        if (!BuildConfig.DEBUG) return
        viewModel.updateRtaSettings { current ->
            var next = current
            extras.getStringExtra(EXTRA_DEBUG_RTA_VIEW)?.lowercase()?.let { value ->
                when (value) {
                    "bands" -> next = next.copy(view = RtaView.BANDS)
                    "fft", "spectrum" -> next = next.copy(view = RtaView.SPECTRUM)
                }
            }
            extras.getStringExtra(EXTRA_DEBUG_RTA_WEIGHTING)?.lowercase()?.let { value ->
                RtaWeighting.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                    ?.let { next = next.copy(weighting = it) }
            }
            extras.getIntExtra(EXTRA_DEBUG_RTA_FFT, 0)
                .takeIf { it in RTA_FFT_SIZES }
                ?.let { next = next.copy(fftSize = it) }
            extras.getIntExtra(EXTRA_DEBUG_RTA_BAND, 0).let { fraction ->
                RtaBandResolution.entries.firstOrNull { it.fraction == fraction }
                    ?.let { next = next.copy(bands = it) }
            }
            extras.getIntExtra(EXTRA_DEBUG_RTA_AVERAGING, -1).let { millis ->
                RtaAveraging.entries.firstOrNull { it.millis == millis }
                    ?.let { next = next.copy(averaging = it) }
            }
            extras.getStringExtra(EXTRA_DEBUG_RTA_PEAK)?.let { value ->
                next = next.copy(peakHold = value.equals("on", true) || value.equals("true", true))
            }
            next
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
        super.onStop()
    }

    private companion object {
        const val EXTRA_DEBUG_START_INPUT = "spectra_debug_start_input"
        const val EXTRA_DEBUG_RTA_VIEW = "spectra_debug_rta_view"
        const val EXTRA_DEBUG_RTA_WEIGHTING = "spectra_debug_rta_weighting"
        const val EXTRA_DEBUG_RTA_FFT = "spectra_debug_rta_fft"
        const val EXTRA_DEBUG_RTA_BAND = "spectra_debug_rta_band"
        const val EXTRA_DEBUG_RTA_AVERAGING = "spectra_debug_rta_averaging"
        const val EXTRA_DEBUG_RTA_PEAK = "spectra_debug_rta_peak"
    }
}
