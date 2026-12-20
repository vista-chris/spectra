package com.spectra.app.feature.generator

import com.spectra.model.GeneratorLimits
import com.spectra.model.GeneratorSettings
import com.spectra.model.GeneratorWaveform
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Presentation and safe-control math for the Phase 4 signal generator. */
object GeneratorMath {
    private val logFrequencyRange =
        ln(GeneratorLimits.MAX_FREQUENCY_HZ / GeneratorLimits.MIN_FREQUENCY_HZ)

    fun requiresHighLevelConfirmation(settings: GeneratorSettings): Boolean =
        GeneratorLimits.requiresHighLevelConfirmation(settings)

    /** Parse a user-entered decimal number, accepting a comma as a decimal separator. */
    fun parseNumber(text: String): Float? =
        text.trim()
            .replace(',', '.')
            .replace('−', '-')
            .toFloatOrNull()
            ?.takeIf { it.isFinite() }

    /** Plain editable representation used to seed numeric text fields. */
    fun editableNumber(value: Float): String {
        if (!value.isFinite()) return ""
        return if (value == value.toInt().toFloat()) {
            value.toInt().toString()
        } else {
            trimTrailingZeros(String.format(Locale.US, "%.2f", value))
        }
    }

    /** Display frequency with a quiet kHz form for larger values: 20 Hz, 1 kHz, 1.25 kHz. */
    fun formatFrequencyHz(value: Float?): String {
        if (value == null || !value.isFinite() || value < 0f) return "—"
        if (value >= 1000f) return "${trimTrailingZeros(String.format(Locale.US, "%.2f", value / 1000f))} kHz"
        return if (value == value.toInt().toFloat()) {
            "${value.toInt()} Hz"
        } else {
            "${trimTrailingZeros(String.format(Locale.US, "%.1f", value))} Hz"
        }
    }

    fun formatLevelDbFs(value: Float?): String {
        if (value == null || !value.isFinite()) return "—"
        return String.format(Locale.US, "%.1f", value).replace('-', '−')
    }

    fun formatDurationSeconds(value: Float?): String {
        if (value == null || !value.isFinite() || value < 0f) return "—"
        val rounded = if (value == value.toInt().toFloat()) value.toInt().toString()
        else trimTrailingZeros(String.format(Locale.US, "%.2f", value))
        return "$rounded s"
    }

    /** Log ruler position: 0 at 20 Hz, 1 at 20 kHz. */
    fun frequencyToRulerFraction(frequencyHz: Float): Float {
        val clamped = frequencyHz.coerceIn(
            GeneratorLimits.MIN_FREQUENCY_HZ,
            GeneratorLimits.MAX_FREQUENCY_HZ,
        )
        return (ln(clamped / GeneratorLimits.MIN_FREQUENCY_HZ) / logFrequencyRange)
            .coerceIn(0f, 1f)
    }

    /** Frequency at a ruler position, quantized to a practical readout step. */
    fun frequencyAtRulerFraction(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        val raw = GeneratorLimits.MIN_FREQUENCY_HZ *
            exp(logFrequencyRange * clamped)
        return snapRulerFrequency(raw)
    }

    /** Restrained steps: 1 Hz below 1 kHz, 10 Hz below 10 kHz, 100 Hz above. */
    fun snapRulerFrequency(frequencyHz: Float): Float {
        val clamped = frequencyHz.coerceIn(
            GeneratorLimits.MIN_FREQUENCY_HZ,
            GeneratorLimits.MAX_FREQUENCY_HZ,
        )
        val step = when {
            clamped >= 10_000f -> 100f
            clamped >= 1_000f -> 10f
            else -> 1f
        }
        return ((clamped / step).roundToInt() * step)
            .coerceIn(GeneratorLimits.MIN_FREQUENCY_HZ, GeneratorLimits.MAX_FREQUENCY_HZ)
    }

    /** A short description of the configured waveform; strings for headings live in resources. */
    fun waveformSummary(settings: GeneratorSettings): String = when (settings.waveform) {
        GeneratorWaveform.SINE -> "${formatFrequencyHz(settings.frequencyHz)} sine"
        GeneratorWaveform.WHITE_NOISE -> "White noise"
        GeneratorWaveform.PINK_NOISE -> "Pink noise"
        GeneratorWaveform.SWEEP -> {
            val curve = if (settings.sweepCurve == com.spectra.model.SweepCurve.LOGARITHMIC) "log" else "linear"
            "${formatFrequencyHz(settings.sweepStartHz)} → ${formatFrequencyHz(settings.sweepEndHz)} $curve sweep"
        }
    }

    private fun trimTrailingZeros(formatted: String): String {
        if (!formatted.contains('.')) return formatted
        return formatted.trimEnd('0').trimEnd('.')
    }
}
