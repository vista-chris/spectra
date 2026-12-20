package com.spectra.app.feature.dashboard

import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaWeighting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SpectrogramMathTest {
    private fun frame(
        spectrumDb: FloatArray,
        binSpacingHz: Float = 10f,
        sampleRateHz: Int = 48000,
        sequence: Long = 1L,
        bandFraction: Int = 3,
    ) = RtaSpectrum(
        sequence = sequence,
        sampleRateHz = sampleRateHz,
        fftSize = 8192,
        hopSize = 4096,
        binSpacingHz = binSpacingHz,
        bandFraction = bandFraction,
        averagingMillis = 500,
        weighting = RtaWeighting.Z,
        peakHoldEnabled = true,
        enbw = 1.5f,
        spectraComputed = sequence,
        spectrumDb = spectrumDb,
        peakHoldDb = FloatArray(spectrumDb.size) { -120f },
        bandCentreHz = FloatArray(0),
        bandDb = FloatArray(0),
        bandPeakDb = FloatArray(0),
    )

    private fun rowNearest(frequencyHz: Float): Int =
        (0 until SpectrogramMath.ROWS).minByOrNull {
            abs(SpectrogramMath.rowCentreFrequencyHz(it) - frequencyHz)
        }!!

    @Test
    fun `row frequencies cover the log range monotonically`() {
        assertTrue(SpectrogramMath.rowCentreFrequencyHz(0) in 20f..30f)
        assertTrue(SpectrogramMath.rowCentreFrequencyHz(SpectrogramMath.ROWS - 1) in 17_000f..20_000f)
        for (row in 1 until SpectrogramMath.ROWS) {
            assertTrue(
                SpectrogramMath.rowCentreFrequencyHz(row) >
                    SpectrogramMath.rowCentreFrequencyHz(row - 1),
            )
        }
        assertEquals("63", SpectrogramMath.axisLabel(63f))
        assertEquals("1k", SpectrogramMath.axisLabel(1000f))
        assertEquals("16k", SpectrogramMath.axisLabel(16000f))
    }

    @Test
    fun `sampling picks the strongest bin in a log band and floors bins above nyquist`() {
        val bins = FloatArray(2400) { -100f }
        val binOneK = (1000f / 10f).toInt() - 1
        bins[binOneK] = -20f
        val sampled = SpectrogramMath.sample(frame(bins))!!
        val row = rowNearest(1000f)
        assertEquals(-20f, sampled[row], 1e-4f)
        assertEquals(-100f, sampled[rowNearest(125f)], 1e-4f)
        // At a 24 kHz stream Nyquist is 12 kHz, so rows above it are forced to the floor.
        val belowNyquist = SpectrogramMath.sample(frame(bins, sampleRateHz = 24000))!!
        assertEquals(SpectrogramMath.FLOOR_DB, belowNyquist[rowNearest(15000f)], 1e-4f)
    }

    @Test
    fun `sampling clamps beyond available bins and rejects invalid frames`() {
        val bins = FloatArray(100) { -75f }
        val sampled = SpectrogramMath.sample(frame(bins, binSpacingHz = 100f, sampleRateHz = 48000))!!
        assertTrue(sampled.all { it.isFinite() })
        assertNull(SpectrogramMath.sample(frame(FloatArray(10), binSpacingHz = 0f)))
        assertNull(SpectrogramMath.sample(frame(FloatArray(0))))
    }

    @Test
    fun `history appends newest last and stays bounded`() {
        var history = SpectrogramHistory.Empty
        repeat(SpectrogramMath.HISTORY_COLUMNS + 8) { index ->
            val bins = FloatArray(2400) { -100f }
            bins[99] = -30f - index
            history = SpectrogramMath.append(history, frame(bins, sequence = index + 1L))
        }
        assertEquals(SpectrogramMath.HISTORY_COLUMNS, history.columnCount)
        assertEquals(-38f, history.columns.first()[rowNearest(1000f)], 1e-4f)
        // The peak-preserving row falls back to the surrounding -100 dB bins once its own bin is
        // weaker than them; this is expected for a maximum-per-band waterfall sample.
        assertEquals(-100f, history.columns.last()[rowNearest(1000f)], 1e-4f)
        assertEquals(history, SpectrogramMath.append(history, frame(FloatArray(0))))
    }

    @Test
    fun `intensity mapping clamps and nonfinite values fall to the floor`() {
        assertEquals(0f, SpectrogramMath.intensity(SpectrogramMath.FLOOR_DB), 1e-5f)
        assertEquals(0f, SpectrogramMath.intensity(-500f), 0f)
        assertEquals(1f, SpectrogramMath.intensity(SpectrogramMath.CEILING_DB), 1e-5f)
        assertEquals(1f, SpectrogramMath.intensity(40f), 0f)
        assertEquals(0f, SpectrogramMath.intensity(Float.NaN), 0f)
        assertEquals(0.5f, SpectrogramMath.intensity((SpectrogramMath.FLOOR_DB + SpectrogramMath.CEILING_DB) / 2f), 1e-5f)
    }

    @Test
    fun `false colour map is opaque and follows the shared green yellow red audio palette`() {
        val low = SpectrogramMath.argbFor(0f)
        val green = SpectrogramMath.argbFor(0.54f)
        val yellow = SpectrogramMath.argbFor(0.76f)
        val high = SpectrogramMath.argbFor(1f)
        assertEquals(0xFF, (low ushr 24) and 0xFF)
        assertEquals(0xFF, (high ushr 24) and 0xFF)
        assertEquals(0xFF22C55E.toInt(), green)
        assertEquals(0xFFFACC15.toInt(), yellow)
        assertEquals(0xFFEF4444.toInt(), high)
        assertTrue(((green shr 8) and 0xFF) > ((green shr 16) and 0xFF))
        assertTrue(((yellow shr 16) and 0xFF) > ((yellow shr 8) and 0xFF))
        assertTrue(((high shr 16) and 0xFF) > ((high shr 8) and 0xFF))
    }

    @Test
    fun `newest frame is the bottom row and older frames move upward`() {
        assertEquals(0, SpectrogramMath.rowAgeFromNewest(frameIndex = 71, frameCount = 72))
        assertEquals(1, SpectrogramMath.rowAgeFromNewest(frameIndex = 70, frameCount = 72))
        assertEquals(71, SpectrogramMath.rowAgeFromNewest(frameIndex = 0, frameCount = 72))
        assertEquals(0, SpectrogramMath.rowAgeFromNewest(frameIndex = 0, frameCount = 1))
        assertEquals(0, SpectrogramMath.rowAgeFromNewest(frameIndex = 0, frameCount = 0))
    }

    @Test
    fun `smooth pixels are transparent until history grows and newest sits at the bottom`() {
        val width = 64
        val height = 36
        val empty = SpectrogramMath.smoothPixels(SpectrogramHistory.Empty, width, height)
        assertTrue(empty.all { it == 0 })

        val one = SpectrogramHistory(
            listOf(FloatArray(SpectrogramMath.ROWS) { -55f }),
        )
        val early = SpectrogramMath.smoothPixels(one, width, height)
        assertEquals(0, early[0] ushr 24)
        assertEquals(0xFF, early[(height - 1) * width + width / 2] ushr 24)

        val full = SpectrogramHistory(
            List(SpectrogramMath.HISTORY_COLUMNS) {
                FloatArray(SpectrogramMath.ROWS) { row -> -50f - row * 0.4f }
            },
        )
        val filled = SpectrogramMath.smoothPixels(full, width, height)
        assertTrue((filled[0] ushr 24) < 0xFF)
        assertEquals(0xFF, filled[(height - 1) * width + width / 2] ushr 24)
        assertEquals(0xFF, filled[(height / 2) * width + width / 2] ushr 24)
        assertTrue((filled[(height / 2) * width] ushr 24) < 0xFF)
        assertTrue((filled[(height / 2) * width + width - 1] ushr 24) < 0xFF)
    }

    @Test
    fun `smooth pixels interpolate between frequency bins instead of hard blocks`() {
        val history = SpectrogramHistory(
            List(SpectrogramMath.HISTORY_COLUMNS) {
                FloatArray(SpectrogramMath.ROWS) { row -> -100f + row * 1.75f }
            },
        )
        val width = 48
        val height = 16
        val pixels = SpectrogramMath.smoothPixels(history, width, height)
        val rowColors = (width / 10 until width * 9 / 10)
            .map { pixels[(height / 2) * width + it] }
            .filter { (it ushr 24) == 0xFF }
        assertTrue(rowColors.size == width * 9 / 10 - width / 10)
        val uniqueColours = rowColors.toSet().size
        assertTrue("expected interpolated colour ramp, got $uniqueColours colours", uniqueColours > 8)
        assertTrue(rowColors.first() != rowColors.last())
        assertTrue(rowColors.first() != rowColors[rowColors.size / 2])
    }

    @Test
    fun `spectrogram row count follows fractional octave banding`() {
        assertEquals(10, SpectrogramMath.bandRows(1))
        assertEquals(30, SpectrogramMath.bandRows(3))
        assertEquals(60, SpectrogramMath.bandRows(6))
        assertEquals(120, SpectrogramMath.bandRows(12))
        assertEquals(239, SpectrogramMath.bandRows(24))
        val bins = FloatArray(2400) { -70f }
        assertEquals(120, SpectrogramMath.sample(frame(bins, bandFraction = 12))!!.size)
        assertEquals(239, SpectrogramMath.sample(frame(bins, bandFraction = 24))!!.size)
    }

    @Test
    fun `history resets when banding changes instead of mixing row widths`() {
        val bins = FloatArray(2400) { -70f }
        var history = SpectrogramHistory.Empty
        history = SpectrogramMath.append(history, frame(bins, sequence = 1L, bandFraction = 3))
        assertEquals(3, history.bandFraction)
        assertEquals(30, history.rowCount)
        history = SpectrogramMath.append(history, frame(bins, sequence = 2L, bandFraction = 24))
        assertEquals(24, history.bandFraction)
        assertEquals(239, history.rowCount)
        assertEquals(1, history.columnCount)
        history = SpectrogramMath.append(history, frame(bins, sequence = 3L, bandFraction = 24))
        assertEquals(2, history.columnCount)
        assertEquals(239, history.rowCount)
    }
}
