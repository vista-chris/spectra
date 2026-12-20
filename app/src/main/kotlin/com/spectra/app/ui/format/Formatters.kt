package com.spectra.app.ui.format

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Formats a dBFS value with a true minus sign and an explicit — for "no reading". */
fun formatDbFs(value: Float?): String {
    if (value == null || value.isNaN()) return "—"
    if (value <= -119.5f) return "−∞"
    val formatted = String.format(Locale.US, "%.1f", value)
    return when {
        value > 0.05f -> "+$formatted"
        formatted.startsWith("-") -> "−${formatted.removePrefix("-")}"
        else -> formatted
    }
}

/** Formats a stream sample rate for numeric readouts, e.g. 48.0 kHz / 44.1 kHz. */
fun formatSampleRateHz(sampleRateHz: Int?): String {
    if (sampleRateHz == null || sampleRateHz <= 0) return "—"
    val khz = sampleRateHz / 1000.0
    return String.format(Locale.US, "%.1f kHz", khz)
}

/** Compact list format for device-reported rates, e.g. "44.1 / 48 / 96 kHz". */
fun formatSampleRates(sampleRates: List<Int>): String {
    val rates = sampleRates.filter { it > 0 }.distinct().sorted()
    if (rates.isEmpty()) return "Not reported"
    fun compact(hz: Int): String {
        val tenths = (hz * 10.0 / 1000.0).roundToInt()
        return if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
    }
    return "${rates.joinToString(" / ") { compact(it) }} kHz"
}

fun formatChannelCounts(channelCounts: List<Int>): String {
    val counts = channelCounts.filter { it > 0 }.distinct().sorted()
    if (counts.isEmpty()) return "Not reported"
    return "${counts.joinToString(" / ")} ch"
}

fun formatCount(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value)
