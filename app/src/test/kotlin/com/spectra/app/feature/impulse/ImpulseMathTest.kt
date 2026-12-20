package com.spectra.app.feature.impulse

import com.spectra.model.TransferSpectrum
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImpulseMathTest {
    private fun spectrumFromImpulse(
        impulse: DoubleArray,
        sampleRateHz: Int = 48_000,
        coherence: (Int) -> Float = { 1f },
        channelCount: Int = 2,
    ): TransferSpectrum {
        val n = impulse.size
        val re = impulse.copyOf()
        val im = DoubleArray(n)
        ImpulseMath.fft(re, im, inverse = false)
        val binCount = n / 2 - 1
        val magnitudeDb = FloatArray(binCount) { index ->
            val magnitude = hypot(re[index + 1], im[index + 1])
            (20.0 * log10(magnitude.coerceAtLeast(1.0e-6))).toFloat()
        }
        val phaseDeg = FloatArray(binCount) { index ->
            Math.toDegrees(atan2(im[index + 1], re[index + 1])).toFloat()
        }
        val coherenceArray = FloatArray(binCount) { index -> coherence(index + 1) }
        return TransferSpectrum(
            sequence = 1L,
            sampleRateHz = sampleRateHz,
            fftSize = n,
            hopSize = n / 2,
            binSpacingHz = sampleRateHz.toFloat() / n,
            averagingMillis = 500,
            channelCount = channelCount,
            alignmentEnabled = false,
            spectraComputed = 100L,
            delaySamples = 0,
            delayMs = 0f,
            delayConfidence = 1f,
            magnitudeDb = magnitudeDb,
            phaseDeg = phaseDeg,
            coherence = coherenceArray,
        )
    }

    @Test
    fun `reflection delays and levels are read from a known synthetic impulse`() {
        val n = 8192
        val impulse = DoubleArray(n)
        impulse[0] = 1.0
        impulse[48] = 0.5 // 1.000 ms at 48 kHz, -6.0206 dB
        impulse[144] = 0.25 // 3.000 ms, -12.0412 dB
        val result = ImpulseMath.capture(spectrumFromImpulse(impulse))
        assertNotNull(result)
        result!!
        assertEquals(0, result.arrivalIndex)
        assertEquals(0f, result.arrivalMillis, 0.001f)
        assertEquals(n, result.fftSize)
        assertEquals(1f, result.reliableFraction, 0.001f)
        assertEquals(2, result.reflections.size)
        assertEquals(1f, result.reflections[0].relativeMillis, 0.03f)
        assertEquals(-6.0206f, result.reflections[0].levelDb, 0.15f)
        assertEquals(343f * 0.001f, result.reflections[0].extraDistanceMeters, 0.02f)
        assertEquals(3f, result.reflections[1].relativeMillis, 0.03f)
        assertEquals(-12.0412f, result.reflections[1].levelDb, 0.15f)
        assertEquals(343f * 0.003f, result.reflections[1].extraDistanceMeters, 0.03f)
    }

    @Test
    fun `known causal delay appears at the expected impulse index`() {
        val n = 2048
        val impulse = DoubleArray(n)
        impulse[137] = 1.0
        val result = ImpulseMath.capture(spectrumFromImpulse(impulse))!!
        assertEquals(137, result.arrivalIndex)
        assertEquals(137 * 1000f / 48_000f, result.arrivalMillis, 0.001f)
        assertTrue(result.reflections.isEmpty())
    }

    @Test
    fun `exponential decay gives a known RT60 estimate`() {
        val n = 8192
        val sampleRate = 48_000
        val expectedT60 = 0.12
        val tauSeconds = expectedT60 / ln(1000.0)
        // Band-limited, zero-mean decaying carrier (2 kHz under a 0.12 s T60 envelope). Its DC
        // and Nyquist coefficients are negligible, matching the stored H1 frame's missing edges.
        val impulse = DoubleArray(n) { index ->
            val seconds = index.toDouble() / sampleRate
            exp(-seconds / tauSeconds) * kotlin.math.cos(2.0 * Math.PI * 2000.0 * seconds)
        }
        val result = ImpulseMath.capture(spectrumFromImpulse(impulse, sampleRate))!!
        // With a centered energy window the first carrier lobe at t=0 is halved by the window
        // boundary, so the immediate next peak (0.5 ms) is the first full-energy arrival.
        assertTrue(result.arrivalIndex <= 48)
        assertEquals(1f, result.reliableFraction, 0.001f)
        val edt = result.edtSeconds
        val t20 = result.t20Seconds
        val t30 = result.t30Seconds
        assertNotNull(edt)
        assertNotNull(t20)
        assertNotNull(t30)
        assertEquals(expectedT60.toFloat(), edt!!, 0.025f)
        assertEquals(expectedT60.toFloat(), t20!!, 0.015f)
        assertEquals(expectedT60.toFloat(), t30!!, 0.015f)
        assertEquals(expectedT60.toFloat(), result.rt60Seconds!!, 0.015f)
        assertTrue(result.impulse[0] > 0.9f)
        assertTrue(result.etcDb[result.arrivalIndex] > -0.01f)
        assertTrue(result.etcDb[n - 1] < -60f)
    }

    @Test
    fun `low coherence bins are gated and a mono frame cannot make an IR`() {
        val n = 4096
        val impulse = DoubleArray(n)
        impulse[0] = 1.0
        val coherent = spectrumFromImpulse(impulse)
        assertNotNull(ImpulseMath.capture(coherent))
        val incoherent = spectrumFromImpulse(impulse, coherence = { 0.2f })
        assertNull(ImpulseMath.capture(incoherent))
        val mono = spectrumFromImpulse(impulse, channelCount = 1)
        assertNull(ImpulseMath.capture(mono))
    }

    @Test
    fun `coherence gate excludes bad bins from the reconstruction`() {
        val n = 4096
        val impulse = DoubleArray(n)
        impulse[0] = 1.0
        val partiallyBad = spectrumFromImpulse(
            impulse,
            coherence = { bin -> if (bin < 20) 0.1f else 0.9f },
        )
        val result = ImpulseMath.capture(partiallyBad, coherenceGate = 0.5f)
        assertNotNull(result)
        assertTrue(result!!.reliableFraction < 1f)
        assertTrue(result.reliableFraction > 0.8f)
        assertTrue(result.impulse.any { abs(it) > 0.001f })
    }
}
