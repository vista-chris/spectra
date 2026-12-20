package com.spectra.app.feature.rta

import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaView
import com.spectra.model.RtaWeighting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RtaMathTest {
    private fun frame(
        spectrum: FloatArray,
        bandCentres: FloatArray = floatArrayOf(31.25f, 39.37f, 49.6f, 62.5f, 125f),
        bands: FloatArray = floatArrayOf(-80f, -50f, -40f, -60f, -70f),
        spacing: Float = 10f,
    ) = RtaSpectrum(
        sequence = 1,
        sampleRateHz = 48_000,
        fftSize = 4096,
        hopSize = 2048,
        binSpacingHz = spacing,
        bandFraction = 3,
        averagingMillis = 0,
        weighting = RtaWeighting.Z,
        peakHoldEnabled = true,
        enbw = 1.5f,
        spectraComputed = 1,
        spectrumDb = spectrum,
        peakHoldDb = FloatArray(spectrum.size) { -120f },
        bandCentreHz = bandCentres,
        bandDb = bands,
        bandPeakDb = FloatArray(bands.size) { -120f },
    )

    @Test
    fun `log axis spans 20 Hz to 20 kHz`() {
        assertEquals(0f, RtaMath.frequencyToFraction(20f), 1e-6f)
        assertEquals(1f, RtaMath.frequencyToFraction(20_000f), 1e-6f)
        assertEquals(1f / 3f, RtaMath.frequencyToFraction(200f), 1e-5f)
        assertEquals(200f, RtaMath.fractionToFrequency(1f / 3f), 0.05f)
        assertEquals(1250f, RtaMath.fractionToFrequency(
            RtaMath.frequencyToFraction(1250f),
        ), 0.05f)
        assertEquals(0f, RtaMath.frequencyToFraction(0f), 0f)
    }

    @Test
    fun `spectrum peak ignores bins below 20 Hz and does not use peak hold`() {
        // 10 Hz is below the display range even though it is the loudest bin.
        val spectrum = floatArrayOf(0f, -25f, -15f, -30f)
        val result = RtaMath.peakSpectrum(frame(spectrum))
        assertEquals(30f, result!!.frequencyHz, 1e-4f)
        assertEquals(-15f, result.levelDb, 1e-4f)
        assertNull(RtaMath.peakSpectrum(frame(floatArrayOf())))
    }

    @Test
    fun `band peak and view dispatch read the matching array`() {
        val message = frame(floatArrayOf(-120f, -120f))
        assertEquals(49.6f, RtaMath.peak(message, RtaView.BANDS)!!.frequencyHz, 1e-4f)
        assertEquals(-40f, RtaMath.peak(message, RtaView.BANDS)!!.levelDb, 1e-4f)
        assertEquals(-120f, RtaMath.peak(message, RtaView.SPECTRUM)!!.levelDb, 1e-4f)
        assertNull(RtaMath.peakBand(frame(floatArrayOf(), bands = floatArrayOf())))
    }

    @Test
    fun `cursor snaps to nearest spectral bin or fractional band centre`() {
        val spectrum = frame(floatArrayOf(-70f, -60f, -50f, -40f, -30f))
        val bin = RtaMath.cursorAt(spectrum, RtaView.SPECTRUM, 31f)!!
        assertEquals(30f, bin.frequencyHz, 1e-4f)
        assertEquals(-50f, bin.levelDb, 1e-4f)
        val band = RtaMath.cursorAt(spectrum, RtaView.BANDS, 42f)!!
        assertEquals(39.37f, band.frequencyHz, 1e-3f)
        assertEquals(-50f, band.levelDb, 1e-4f)
        val clamped = RtaMath.cursorAt(spectrum, RtaView.SPECTRUM, 1f)!!
        assertEquals(10f, clamped.frequencyHz, 1e-4f)
        assertNull(RtaMath.nearestBin(frame(floatArrayOf(), spacing = 0f), 100f))
    }

    @Test
    fun `frequency and axis labels use readable measurement typography`() {
        assertEquals("996 Hz", RtaMath.formatFrequencyHz(996f))
        assertEquals("1.25 kHz", RtaMath.formatFrequencyHz(1250f))
        assertEquals("20.0 kHz", RtaMath.formatFrequencyHz(20_000f))
        assertEquals("20", RtaMath.formatAxisFrequencyHz(20f))
        assertEquals("2k", RtaMath.formatAxisFrequencyHz(2_000f))
        assertEquals("10k", RtaMath.formatAxisFrequencyHz(10_000f))
        assertEquals("−30", RtaMath.formatDbAxis(-30f))
        assertEquals("0", RtaMath.formatDbAxis(0f))
        assertEquals("5.86 Hz", RtaMath.formatBinSpacingHz(5.859375f))
        assertEquals("23.4 Hz", RtaMath.formatBinSpacingHz(23.4375f))
        assertEquals("8K", RtaMath.fftLabel(8192))
        assertTrue(RtaMath.fftLabel(16384) == "16K")
    }
}
