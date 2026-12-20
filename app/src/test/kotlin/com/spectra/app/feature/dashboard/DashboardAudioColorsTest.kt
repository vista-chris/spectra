package com.spectra.app.feature.dashboard

import com.spectra.designsystem.theme.SpectraAudioGreen
import com.spectra.designsystem.theme.SpectraAudioRed
import com.spectra.designsystem.theme.SpectraAudioYellow
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardAudioColorsTest {
    @Test
    fun `audio anchors are the shared green yellow red palette`() {
        assertEquals(SpectraAudioGreen, DashboardAudioColors.green)
        assertEquals(SpectraAudioYellow, DashboardAudioColors.yellow)
        assertEquals(SpectraAudioRed, DashboardAudioColors.red)
    }

    @Test
    fun `rta band colour moves green to yellow to red at presentation thresholds`() {
        assertEquals(DashboardAudioColors.green, DashboardAudioColors.rta(-60f))
        assertEquals(DashboardAudioColors.green, DashboardAudioColors.rta(-36.01f))
        assertEquals(DashboardAudioColors.yellow, DashboardAudioColors.rta(-36f))
        assertEquals(DashboardAudioColors.yellow, DashboardAudioColors.rta(-12.01f))
        assertEquals(DashboardAudioColors.red, DashboardAudioColors.rta(-12f))
        assertEquals(DashboardAudioColors.red, DashboardAudioColors.rta(-1f))
        assertEquals(DashboardAudioColors.green, DashboardAudioColors.rta(Float.NaN))
    }
}
