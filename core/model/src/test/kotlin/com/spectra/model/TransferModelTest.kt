package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferModelTest {
    private fun spectrum(coherence: Float, magnitude: Float = -6f, phase: Float = 45f) =
        TransferSpectrum(
            sequence = 1L,
            sampleRateHz = 48000,
            fftSize = 4096,
            hopSize = 2048,
            binSpacingHz = 48_000f / 4096f,
            averagingMillis = 500,
            channelCount = 2,
            alignmentEnabled = false,
            spectraComputed = 1L,
            delaySamples = 12,
            delayMs = 0.25f,
            delayConfidence = 0.9f,
            magnitudeDb = FloatArray(2047) { magnitude },
            phaseDeg = FloatArray(2047) { phase },
            coherence = FloatArray(2047) { coherence },
        )

    @Test
    fun `transfer settings normalize unsupported fft sizes`() {
        assertEquals(
            TRANSFER_DEFAULT_FFT_SIZE,
            TransferSettings(fftSize = 12345).normalized.fftSize,
        )
        assertEquals(8192, TransferSettings.Default.fftSize)
        assertEquals(TransferAveraging.FAST, TransferSettings.Default.averaging)
        assertFalse(TransferSettings.Default.alignmentEnabled)
        assertTrue(TransferSettings(fftSize = 2048, alignmentEnabled = true).normalized.alignmentEnabled)
    }

    @Test
    fun `coherence quality thresholds and readout are explicit`() {
        assertEquals(TransferCoherenceQuality.USABLE, spectrum(0.75f).coherenceQuality(0))
        assertEquals(TransferCoherenceQuality.CAUTION, spectrum(0.5f).coherenceQuality(0))
        assertEquals(TransferCoherenceQuality.UNRELIABLE, spectrum(0.49f).coherenceQuality(0))
        assertEquals(TransferCoherenceQuality.UNAVAILABLE, spectrum(0.9f).coherenceQuality(-1))
        val readout = spectrum(0.9f).readoutNear(1000f)
        assertNotNull(readout)
        assertEquals(TransferCoherenceQuality.USABLE, readout!!.quality)
        assertEquals(-6f, readout.magnitudeDb, 0.001f)
        assertEquals(45f, readout.phaseDeg, 0.001f)
    }

    @Test
    fun `mono or zero bin frame is not a dual channel response`() {
        val mono = TransferSpectrum(
            sequence = 1L,
            sampleRateHz = 48000,
            fftSize = 2048,
            hopSize = 1024,
            binSpacingHz = 23.4375f,
            averagingMillis = 500,
            channelCount = 1,
            alignmentEnabled = false,
            spectraComputed = 1L,
            delaySamples = 0,
            delayMs = 0f,
            delayConfidence = 0f,
            magnitudeDb = FloatArray(1023) { -120f },
            phaseDeg = FloatArray(1023),
            coherence = FloatArray(1023),
        )
        assertFalse(mono.isDualChannel)
        val zero = TransferSpectrum(
            0L, 0, 0, 0, 0f, 500, 2, false, 0L, 0, 0f, 0f,
            FloatArray(0), FloatArray(0), FloatArray(0),
        )
        assertNull(zero.readoutNear(1000f))
    }
}
