package com.spectra.app.feature.spl

import com.spectra.model.SplCalibration
import com.spectra.model.SplWeighting
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SplMathTest {
    private val calibration = SplCalibration.validated(94.0f, -36.0f, 1_700_000_000_000L)!!

    @Test
    fun `calibrated spl requires a valid calibration and a reading above floor`() {
        assertEquals(100.0f, SplMath.splDb(-30.0f, -120.0f, calibration)!!, 1e-4f)
        assertNull(SplMath.splDb(-30.0f, -120.0f, null))
        assertNull(SplMath.splDb(-30.0f, -120.0f, SplCalibration(10f, -36f, 1L)))
        assertNull(SplMath.splDb(-120.0f, -120.0f, calibration))
        assertNull(SplMath.splDb(-119.99f, -120.0f, calibration))
        assertNotNull(SplMath.splDb(-119.9f, -120.0f, calibration))
        assertNull(SplMath.splDb(Float.NaN, -120.0f, calibration))
        assertEquals(130.0f, calibration.offsetDb, 1e-4f)
    }

    @Test
    fun `spl level formatting uses one decimal true minus and no forced plus`() {
        assertEquals("—", SplMath.formatLevel(null))
        assertEquals("—", SplMath.formatLevel(Float.NaN))
        assertEquals("94.0", SplMath.formatLevel(94.04f))
        assertEquals("94.1", SplMath.formatLevel(94.06f))
        assertEquals("−12.3", SplMath.formatLevel(-12.34f))
        assertEquals("0.0", SplMath.formatLevel(-0.04f))
    }

    @Test
    fun `elapsed time has tenths and rolls through minutes and hours`() {
        assertEquals("0:00.0", SplMath.formatElapsed(0L))
        assertEquals("0:00.0", SplMath.formatElapsed(-50L))
        assertEquals("0:05.4", SplMath.formatElapsed(5_400L))
        assertEquals("1:05.4", SplMath.formatElapsed(65_400L))
        assertEquals("1:00:00.0", SplMath.formatElapsed(3_600_000L))
        assertEquals("1:01:01.1", SplMath.formatElapsed(3_661_100L))
    }

    @Test
    fun `leq labels name the selected frequency weighting`() {
        assertEquals("LAeq", SplMath.leqLabel(SplWeighting.A))
        assertEquals("LCeq", SplMath.leqLabel(SplWeighting.C))
        assertEquals("LZeq", SplMath.leqLabel(SplWeighting.Z))
    }

    @Test
    fun `timestamps format in a caller supplied zone`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals(
                "14 Nov 2023 · 22:13",
                SplMath.formatTimestamp(1_700_000_000_000L, ZoneOffset.UTC),
            )
        } finally {
            Locale.setDefault(previous)
        }
    }
}
