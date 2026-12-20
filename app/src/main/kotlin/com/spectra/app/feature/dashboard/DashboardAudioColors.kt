package com.spectra.app.feature.dashboard

import androidx.compose.ui.graphics.Color
import com.spectra.designsystem.theme.SpectraAudioGreen
import com.spectra.designsystem.theme.SpectraAudioRed
import com.spectra.designsystem.theme.SpectraAudioYellow

/**
 * One audio colour language for the dashboard: normal readings are green, rising energy turns
 * yellow, and the hottest region is red. These are visual presentation thresholds on relative
 * dBFS bands; they are not calibrated SPL thresholds or safety limits.
 */
internal object DashboardAudioColors {
    val green = SpectraAudioGreen
    val yellow = SpectraAudioYellow
    val red = SpectraAudioRed

    const val RTA_YELLOW_ABOVE_DBFS = -36f
    const val RTA_RED_ABOVE_DBFS = -12f

    fun rta(levelDb: Float): Color = when {
        !levelDb.isFinite() -> green
        levelDb >= RTA_RED_ABOVE_DBFS -> red
        levelDb >= RTA_YELLOW_ABOVE_DBFS -> yellow
        else -> green
    }
}
