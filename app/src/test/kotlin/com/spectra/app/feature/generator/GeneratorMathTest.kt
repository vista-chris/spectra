package com.spectra.app.feature.generator

import com.spectra.model.GeneratorSettings
import com.spectra.model.GeneratorWaveform
import com.spectra.model.SweepCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorMathTest {
    @Test
    fun `number parsing accepts decimal commas and true minus`() {
        assertEquals(94.5f, GeneratorMath.parseNumber(" 94,5 ")!!, 1e-4f)
        assertEquals(-20f, GeneratorMath.parseNumber("−20")!!, 1e-4f)
        assertEquals(1000f, GeneratorMath.parseNumber("1000")!!, 1e-4f)
        assertNull(GeneratorMath.parseNumber(""))
        assertNull(GeneratorMath.parseNumber("abc"))
        assertNull(GeneratorMath.parseNumber("Infinity"))
        assertNull(GeneratorMath.parseNumber("NaN"))
    }

    @Test
    fun `editable numbers are stable ascii input`() {
        assertEquals("1000", GeneratorMath.editableNumber(1000f))
        assertEquals("-20", GeneratorMath.editableNumber(-20f))
        assertEquals("-12.5", GeneratorMath.editableNumber(-12.5f))
        assertEquals("0.25", GeneratorMath.editableNumber(0.25f))
        assertEquals("", GeneratorMath.editableNumber(Float.NaN))
    }

    @Test
    fun `frequency display uses quiet hz and khz forms`() {
        assertEquals("20 Hz", GeneratorMath.formatFrequencyHz(20f))
        assertEquals("440 Hz", GeneratorMath.formatFrequencyHz(440f))
        assertEquals("1 kHz", GeneratorMath.formatFrequencyHz(1000f))
        assertEquals("1.25 kHz", GeneratorMath.formatFrequencyHz(1250f))
        assertEquals("20 kHz", GeneratorMath.formatFrequencyHz(20000f))
        assertEquals("—", GeneratorMath.formatFrequencyHz(null))
        assertEquals("—", GeneratorMath.formatFrequencyHz(Float.NaN))
    }

    @Test
    fun `level and duration formatting use one decimal and true minus`() {
        assertEquals("−20.0", GeneratorMath.formatLevelDbFs(-20f))
        assertEquals("−12.3", GeneratorMath.formatLevelDbFs(-12.34f))
        assertEquals("—", GeneratorMath.formatLevelDbFs(null))
        assertEquals("5 s", GeneratorMath.formatDurationSeconds(5f))
        assertEquals("0.25 s", GeneratorMath.formatDurationSeconds(0.25f))
        assertEquals("—", GeneratorMath.formatDurationSeconds(Float.NaN))
    }

    @Test
    fun `waveform summary reflects the configured waveform`() {
        val sine = GeneratorSettings.Default
        assertEquals("1 kHz sine", GeneratorMath.waveformSummary(sine))
        assertEquals(
            "White noise",
            GeneratorMath.waveformSummary(sine.copy(waveform = GeneratorWaveform.WHITE_NOISE)),
        )
        assertEquals(
            "Pink noise",
            GeneratorMath.waveformSummary(sine.copy(waveform = GeneratorWaveform.PINK_NOISE)),
        )
        val sweep = sine.copy(
            waveform = GeneratorWaveform.SWEEP,
            sweepStartHz = 20f,
            sweepEndHz = 20000f,
            sweepCurve = SweepCurve.LINEAR,
        )
        assertEquals("20 Hz → 20 kHz linear sweep", GeneratorMath.waveformSummary(sweep))
        assertEquals(
            "20 Hz → 20 kHz log sweep",
            GeneratorMath.waveformSummary(sweep.copy(sweepCurve = SweepCurve.LOGARITHMIC)),
        )
    }

    @Test
    fun `high level confirmation mirrors the model threshold`() {
        val settings = GeneratorSettings.Default
        assertFalse(GeneratorMath.requiresHighLevelConfirmation(settings))
        assertTrue(GeneratorMath.requiresHighLevelConfirmation(settings.copy(levelDbFsRms = -6f)))
        assertTrue(GeneratorMath.requiresHighLevelConfirmation(settings.copy(levelDbFsRms = -4f)))
        assertFalse(GeneratorMath.requiresHighLevelConfirmation(settings.copy(levelDbFsRms = -6.1f)))
    }

    @Test
    fun `frequency ruler uses a log scale from 20 Hz to 20 kHz`() {
        assertEquals(0f, GeneratorMath.frequencyToRulerFraction(20f), 1e-5f)
        assertEquals(1f, GeneratorMath.frequencyToRulerFraction(20_000f), 1e-5f)
        assertEquals(2f / 3f, GeneratorMath.frequencyToRulerFraction(2_000f), 0.001f)
        assertEquals(20f, GeneratorMath.frequencyAtRulerFraction(0f), 0.001f)
        assertEquals(20_000f, GeneratorMath.frequencyAtRulerFraction(1f), 0.001f)
        assertEquals(2_000f, GeneratorMath.frequencyAtRulerFraction(2f / 3f), 0.001f)
        assertEquals(
            GeneratorMath.frequencyToRulerFraction(1_000f),
            GeneratorMath.frequencyToRulerFraction(
                GeneratorMath.frequencyAtRulerFraction(
                    GeneratorMath.frequencyToRulerFraction(1_000f),
                ),
            ),
            0.001f,
        )
    }

    @Test
    fun `ruler frequency snap uses practical readout steps`() {
        assertEquals(20f, GeneratorMath.snapRulerFrequency(19f), 0.001f)
        assertEquals(20_000f, GeneratorMath.snapRulerFrequency(21_000f), 0.001f)
        assertEquals(999f, GeneratorMath.snapRulerFrequency(999.4f), 0.001f)
        assertEquals(1_000f, GeneratorMath.snapRulerFrequency(999.6f), 0.001f)
        assertEquals(1_010f, GeneratorMath.snapRulerFrequency(1_006f), 0.001f)
        assertEquals(9_990f, GeneratorMath.snapRulerFrequency(9_986f), 0.001f)
        assertEquals(19_900f, GeneratorMath.snapRulerFrequency(19_871f), 0.001f)
    }
}
