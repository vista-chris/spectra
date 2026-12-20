package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorModelTest {
    @Test
    fun `defaults are valid and describe a safe sine`() {
        val settings = GeneratorSettings.Default
        assertTrue(GeneratorLimits.isValid(settings))
        assertEquals(GeneratorWaveform.SINE, settings.waveform)
        assertEquals(SweepCurve.LOGARITHMIC, settings.sweepCurve)
        assertEquals(1000f, settings.frequencyHz)
        assertEquals(-20f, settings.levelDbFsRms)
        assertNull(settings.outputDeviceId)
        assertFalse(settings.requiresHighLevelConfirmation)
        assertEquals(-4f, settings.maxLevelDbFs)
    }

    @Test
    fun `settings validation covers frequency sweep duration level and waveform`() {
        val base = GeneratorSettings.Default
        assertTrue(GeneratorLimits.isValid(base.copy(frequencyHz = 20f)))
        assertTrue(GeneratorLimits.isValid(base.copy(frequencyHz = 20000f)))
        assertFalse(GeneratorLimits.isValid(base.copy(frequencyHz = 19.99f)))
        assertFalse(GeneratorLimits.isValid(base.copy(frequencyHz = 20000.1f)))
        assertFalse(GeneratorLimits.isValid(base.copy(frequencyHz = Float.NaN)))
        assertFalse(GeneratorLimits.isValid(base.copy(sweepStartHz = 1000f, sweepEndHz = 1000f)))
        assertFalse(GeneratorLimits.isValid(base.copy(sweepEndHz = 20001f)))
        assertFalse(GeneratorLimits.isValid(base.copy(sweepDurationSeconds = 0.099f)))
        assertTrue(GeneratorLimits.isValid(base.copy(sweepDurationSeconds = 60f)))
        assertFalse(GeneratorLimits.isValid(base.copy(sweepDurationSeconds = 60.01f)))
        assertTrue(GeneratorLimits.isValid(base.copy(levelDbFsRms = -80f)))
        assertFalse(GeneratorLimits.isValid(base.copy(levelDbFsRms = -80.01f)))
        assertFalse(GeneratorLimits.isValid(base.copy(levelDbFsRms = Float.POSITIVE_INFINITY)))
        assertFalse(GeneratorLimits.isValid(base.copy(outputDeviceId = 0)))
        assertTrue(GeneratorLimits.isValid(base.copy(outputDeviceId = 9)))
    }

    @Test
    fun `tone and noise ceilings differ and noise levels are capped`() {
        assertEquals(-4f, GeneratorLimits.maxLevelDbFs(GeneratorWaveform.SINE))
        assertEquals(-4f, GeneratorLimits.maxLevelDbFs(GeneratorWaveform.SWEEP))
        assertEquals(-18f, GeneratorLimits.maxLevelDbFs(GeneratorWaveform.WHITE_NOISE))
        assertEquals(-18f, GeneratorLimits.maxLevelDbFs(GeneratorWaveform.PINK_NOISE))
        val loudTone = GeneratorSettings.Default.copy(levelDbFsRms = -3.99f)
        assertFalse(GeneratorLimits.isValid(loudTone))
        val loudNoise = GeneratorSettings.Default.copy(
            waveform = GeneratorWaveform.PINK_NOISE,
            levelDbFsRms = -17.99f,
        )
        assertFalse(GeneratorLimits.isValid(loudNoise))
        assertTrue(GeneratorLimits.isValid(loudNoise.copy(levelDbFsRms = -18f)))
        assertFalse(GeneratorLimits.requiresHighLevelConfirmation(loudNoise.copy(levelDbFsRms = -18f)))
        assertTrue(GeneratorLimits.requiresHighLevelConfirmation(
            GeneratorSettings.Default.copy(levelDbFsRms = -6f),
        ))
        assertFalse(GeneratorLimits.requiresHighLevelConfirmation(
            GeneratorSettings.Default.copy(levelDbFsRms = -6.01f),
        ))
    }

    @Test
    fun `waveform change clamps the level but preserves other valid controls`() {
        val tone = GeneratorSettings.Default.copy(
            frequencyHz = 440f,
            levelDbFsRms = -8f,
            outputDeviceId = 7,
        )
        val noise = GeneratorLimits.withWaveform(tone, GeneratorWaveform.WHITE_NOISE)
        assertEquals(GeneratorWaveform.WHITE_NOISE, noise.waveform)
        assertEquals(-18f, noise.levelDbFsRms)
        assertEquals(440f, noise.frequencyHz)
        assertEquals(7, noise.outputDeviceId)
        assertTrue(GeneratorLimits.isValid(noise))
        val sweep = GeneratorLimits.withWaveform(noise, GeneratorWaveform.SWEEP)
        assertEquals(GeneratorWaveform.SWEEP, sweep.waveform)
        assertEquals(-18f, sweep.levelDbFsRms)
        assertTrue(GeneratorLimits.isValid(sweep))
    }

    @Test
    fun `normalization clamps ranges and repairs impossible sweep bounds`() {
        val wild = GeneratorSettings(
            waveform = GeneratorWaveform.SINE,
            frequencyHz = 1f,
            sweepStartHz = 20000f,
            sweepEndHz = 20f,
            sweepDurationSeconds = 200f,
            levelDbFsRms = 10f,
            outputDeviceId = -3,
        )
        val normalized = GeneratorLimits.normalized(wild)
        assertTrue(GeneratorLimits.isValid(normalized))
        assertEquals(20f, normalized.frequencyHz)
        assertEquals(20f, normalized.sweepStartHz)
        assertEquals(20000f, normalized.sweepEndHz)
        assertEquals(60f, normalized.sweepDurationSeconds)
        assertEquals(-4f, normalized.levelDbFsRms)
        assertNull(normalized.outputDeviceId)
        val noise = GeneratorLimits.normalized(wild.copy(waveform = GeneratorWaveform.PINK_NOISE))
        assertEquals(-18f, noise.levelDbFsRms)
    }

    @Test
    fun `waveform and curve codes map to native values`() {
        assertEquals(0, GeneratorWaveform.SINE.code)
        assertEquals(1, GeneratorWaveform.WHITE_NOISE.code)
        assertEquals(2, GeneratorWaveform.PINK_NOISE.code)
        assertEquals(3, GeneratorWaveform.SWEEP.code)
        assertEquals(GeneratorWaveform.PINK_NOISE, GeneratorWaveform.fromCode(2))
        assertNull(GeneratorWaveform.fromCode(88))
        assertEquals(0, SweepCurve.LINEAR.code)
        assertEquals(1, SweepCurve.LOGARITHMIC.code)
        assertTrue(GeneratorWaveform.WHITE_NOISE.isNoise)
        assertTrue(GeneratorWaveform.PINK_NOISE.isNoise)
        assertFalse(GeneratorWaveform.SINE.isNoise)
    }
}
