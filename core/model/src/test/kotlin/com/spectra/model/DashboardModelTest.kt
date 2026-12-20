package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardModelTest {
    private fun levels(
        fast: Float = -25f,
        slow: Float = -27f,
        fastMax: Float = -20f,
        slowMax: Float = -22f,
        peak: Float = -18f,
        leq: Float = -26f,
    ) = SplLevels(
        fastDbFs = fast,
        slowDbFs = slow,
        fastMaxDbFs = fastMax,
        slowMaxDbFs = slowMax,
        fastMinDbFs = fast - 10f,
        slowMinDbFs = slow - 10f,
        peakDbFs = peak,
        leqDbFs = leq,
    )

    private fun reading(
        z: SplLevels = levels(),
        a: SplLevels = levels(fast = -23f, slow = -25f, fastMax = -19f, slowMax = -21f),
        c: SplLevels = levels(fast = -24f, slow = -26f, fastMax = -18f),
        floor: Float = -120f,
        samples: Long = 48000L,
    ) = SplReading(
        sequence = 7L,
        sampleRateHz = 48000,
        elapsedMillis = 1000L,
        sampleCount = samples,
        floorDbFs = floor,
        levels = listOf(z, a, c),
    )

    @Test
    fun `dashboard defaults show all three modules and can toggle them independently`() {
        val defaults = DashboardSettings.Default
        assertTrue(defaults.rtaEnabled)
        assertTrue(defaults.splEnabled)
        assertTrue(defaults.spectroEnabled)
        assertEquals(3, defaults.enabledCount)
        DashboardModule.entries.forEach { assertTrue(defaults.isEnabled(it)) }

        val withoutSpl = defaults.with(DashboardModule.SPL, false)
        assertFalse(withoutSpl.isEnabled(DashboardModule.SPL))
        assertTrue(withoutSpl.isEnabled(DashboardModule.RTA))
        assertTrue(withoutSpl.isEnabled(DashboardModule.SPECTRO))
        assertEquals(2, withoutSpl.enabledCount)

        val onlyRta = withoutSpl.with(DashboardModule.SPECTRO, false)
        assertEquals(1, onlyRta.enabledCount)
        assertTrue(onlyRta.isEnabled(DashboardModule.RTA))
        assertEquals(0, onlyRta.with(DashboardModule.RTA, false).enabledCount)
    }

    @Test
    fun `uncalibrated dashboard SPL estimates from the live weighted reading`() {
        val value = DashboardSpl.from(reading(), SplSettings.Default, calibration = null)
        assertNotNull(value)
        assertEquals(-23f, value!!.levelDbSpl - DashboardSpl.ESTIMATE_OFFSET_DB, 1e-4f)
        assertEquals(97f, value.levelDbSpl, 1e-3f)
        assertEquals(-19f, value.maxDbSpl!! - DashboardSpl.ESTIMATE_OFFSET_DB, 1e-4f)
        assertEquals(SplWeighting.A, value.weighting)
        assertEquals(SplTimeWeighting.FAST, value.timeWeighting)
        assertEquals("SPL A Fast", value.descriptor)
        assertFalse(value.calibrated)
        assertTrue(value.isEstimate)
        assertEquals(DashboardSpl.ESTIMATE_OFFSET_DB, value.offsetDb, 1e-4f)
    }

    @Test
    fun `valid calibration replaces the estimate offset without changing detector selection`() {
        val calibration = SplCalibration.validated(94f, -30f, 1L, "calibrator")
        val value = DashboardSpl.from(
            reading(),
            SplSettings(weighting = SplWeighting.A, timeWeighting = SplTimeWeighting.SLOW),
            calibration,
        )!!
        assertTrue(value.calibrated)
        assertFalse(value.isEstimate)
        assertEquals(124f, value.offsetDb, 1e-4f)
        assertEquals(-25f + 124f, value.levelDbSpl, 1e-3f)
        assertEquals(-21f + 124f, value.maxDbSpl!!, 1e-3f)
        assertEquals("SPL A Slow", value.descriptor)
    }

    @Test
    fun `weighting selects its own detector levels`() {
        val z = DashboardSpl.from(reading(), SplSettings(weighting = SplWeighting.Z), null)!!
        val c = DashboardSpl.from(reading(), SplSettings(weighting = SplWeighting.C), null)!!
        assertEquals(-25f + 120f, z.levelDbSpl, 1e-3f)
        assertEquals(-24f + 120f, c.levelDbSpl, 1e-3f)
        assertEquals(-20f + 120f, z.maxDbSpl!!, 1e-3f)
        assertEquals(-18f + 120f, c.maxDbSpl!!, 1e-3f)
    }

    @Test
    fun `no frame no samples and floor readings produce no numeric dashboard SPL`() {
        assertNull(DashboardSpl.from(null, SplSettings.Default, null))
        assertNull(DashboardSpl.from(reading(samples = 0L), SplSettings.Default, null))
        assertNull(
            DashboardSpl.from(
                reading(a = levels(fast = -120f), floor = -120f),
                SplSettings.Default,
                null,
            ),
        )
        assertNull(
            DashboardSpl.from(
                reading(a = levels(fast = Float.NaN)),
                SplSettings.Default,
                null,
            ),
        )
    }

    @Test
    fun `invalid calibration is ignored and gauge fraction clamps to its scale`() {
        val invalid = SplCalibration(94f, -30f, 0L) // timestamp 0 is not a valid calibration
        val low = DashboardSpl.from(
            reading(a = levels(fast = -100f, fastMax = -100f)),
            SplSettings.Default,
            invalid,
        )!!
        assertFalse(low.calibrated)
        assertEquals(0f, low.fraction)
        val high = DashboardSpl.from(
            reading(a = levels(fast = 5f, fastMax = 5f)),
            SplSettings.Default,
            null,
        )!!
        assertEquals(1f, high.fraction)
    }
}
