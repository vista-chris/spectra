package com.spectra.app.feature.spl

import com.spectra.model.SplCalibration
import com.spectra.model.SplWeighting
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure presentation math for SPL. Nothing here invents a pressure level: a value is available only
 * when a valid calibration exists AND the native reading is above its measurement floor.
 */
object SplMath {
    fun splDb(
        levelDbFs: Float,
        floorDbFs: Float,
        calibration: SplCalibration?,
    ): Float? {
        if (calibration == null || !calibration.isValid) return null
        if (!levelDbFs.isFinite() || !floorDbFs.isFinite()) return null
        if (levelDbFs <= floorDbFs + 0.05f) return null
        return levelDbFs + calibration.offsetDb
    }

    /** Elapsed measurement time with tenths: m:ss.t, or h:mm:ss.t past one hour. */
    fun formatElapsed(elapsedMillis: Long): String {
        val safe = elapsedMillis.coerceAtLeast(0L)
        val totalTenths = safe / 100L
        val tenths = totalTenths % 10L
        val totalSeconds = totalTenths / 10L
        val seconds = totalSeconds % 60L
        val totalMinutes = totalSeconds / 60L
        val minutes = totalMinutes % 60L
        val hours = totalMinutes / 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%d:%02d.%d", minutes, seconds, tenths)
        }
    }

    /** Format a dB SPL value with one decimal, true minus and no forced leading plus. */
    fun formatLevel(value: Float?): String {
        if (value == null || !value.isFinite()) return "—"
        val rounded = if (kotlin.math.abs(value) < 0.05f) 0f else value
        return String.format(Locale.US, "%.1f", rounded).replace('-', '−')
    }

    /** LEQ subscript-style label matching the selected frequency weighting. */
    fun leqLabel(weighting: SplWeighting): String = when (weighting) {
        SplWeighting.Z -> "LZeq"
        SplWeighting.A -> "LAeq"
        SplWeighting.C -> "LCeq"
    }

    fun formatTimestamp(timestampMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.getDefault())
            .format(Instant.ofEpochMilli(timestampMillis).atZone(zone))
}
