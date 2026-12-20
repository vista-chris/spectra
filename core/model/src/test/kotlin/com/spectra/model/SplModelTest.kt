package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplModelTest {
    private fun calibration(
        level: Float = 94.0f,
        measured: Float = -36.0f,
        at: Long = 1_700_000_000_000L,
        note: String = "bench",
    ): SplCalibration = SplCalibration.validated(level, measured, at, note)!!

    private fun run(
        timestamp: Long = 1_700_000_001_000L,
        note: String = "bench",
    ): SplRun = SplRun(
        timestampMillis = timestamp,
        durationMillis = 12_400L,
        weighting = SplWeighting.A,
        timeWeighting = SplTimeWeighting.FAST,
        leqDbSpl = 83.2f,
        peakDbSpl = 96.1f,
        maxLevelDbSpl = 85.4f,
        calibration = calibration(note = note),
    )

    @Test
    fun `calibration offset and validation reject impossible references`() {
        val valid = calibration(level = 94f, measured = -36f)
        assertEquals(130f, valid.offsetDb, 1e-4f)
        assertTrue(valid.isValid)
        assertNull(SplCalibration.validated(39.9f, -36f, 1L))
        assertNull(SplCalibration.validated(160.1f, -36f, 1L))
        assertNull(SplCalibration.validated(94f, -110.1f, 1L))
        assertNull(SplCalibration.validated(94f, 20.1f, 1L))
        assertNull(SplCalibration.validated(94f, -36f, 0L))
        assertNull(SplCalibration.validated(Float.NaN, -36f, 1L))
        assertNull(SplCalibration.validated(94f, Float.POSITIVE_INFINITY, 1L))
    }

    @Test
    fun `calibration normalizes note and rejects invalid records as a whole`() {
        val valid = SplCalibration.validated(94f, -36f, 5L, "  calibrator  ".repeat(40))!!
        assertEquals(200, valid.note.length)
        assertFalse(valid.note.startsWith(" "))
        assertTrue(SplCalibration(94f, -36f, 5L).isValid)
    }

    @Test
    fun `weighting codes round trip and unknown code is rejected`() {
        for (weighting in SplWeighting.entries) {
            assertEquals(weighting, SplWeighting.fromCode(weighting.code))
        }
        assertNull(SplWeighting.fromCode(9))
        assertEquals(SplWeighting.A, SplSettings.Default.weighting)
        assertEquals(SplTimeWeighting.FAST, SplSettings.Default.timeWeighting)
    }

    @Test
    fun `run codec round trips separators and unicode in the note`() {
        val original = listOf(run(note = "61 dB|pistonphone — café\nline two"))
        val decoded = SplRunCodec.decode(SplRunCodec.encode(original))
        assertEquals(original, decoded)
        assertTrue(decoded.single().isValid)
    }

    @Test
    fun `codec skips malformed lines and bounds history to twenty`() {
        assertTrue(SplRunCodec.decode(null).isEmpty())
        assertTrue(SplRunCodec.decode("").isEmpty())
        assertTrue(SplRunCodec.decode("garbage").isEmpty())
        val many = (0 until 30).map { run(timestamp = 1000L + it) }
        val encoded = SplRunCodec.encode(many)
        val decoded = SplRunCodec.decode(encoded + "\nnot|a|run\n")
        assertEquals(20, decoded.size)
        assertEquals(1000L, decoded.first().timestampMillis)
        assertEquals(1019L, decoded.last().timestampMillis)
        assertEquals(20, SplRunCodec.decode("garbage\n$encoded").size)
    }

    @Test
    fun `saved run helper keeps newest first and bounded`() {
        var history = emptyList<SplRun>()
        for (i in 0 until 25) history = history.withSavedRun(run(timestamp = 2000L + i))
        assertEquals(20, history.size)
        assertEquals(2024L, history.first().timestampMillis)
        assertEquals(2005L, history.last().timestampMillis)
        val before = history
        assertEquals(before, history.withSavedRun(SplRun(
            timestampMillis = 0L,
            durationMillis = 0L,
            weighting = SplWeighting.Z,
            timeWeighting = SplTimeWeighting.SLOW,
            leqDbSpl = Float.NaN,
            peakDbSpl = 0f,
            maxLevelDbSpl = 0f,
            calibration = calibration(),
        )))
    }

    @Test
    fun `calibrate level requires valid calibration and adds its offset`() {
        assertNull(calibrateLevelDb(-30f, null))
        assertNull(calibrateLevelDb(-30f, SplCalibration(10f, -36f, 1L)))
        val valid = calibration(level = 94f, measured = -36f)
        assertNotNull(calibrateLevelDb(-30f, valid))
        assertEquals(100f, calibrateLevelDb(-30f, valid)!!, 1e-4f)
    }
}
