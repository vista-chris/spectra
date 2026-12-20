package com.spectra.model

import java.util.Base64

/** Frequency weighting code shared with the native SPL detector (Z=0, A=1, C=2). */
enum class SplWeighting(val code: Int) {
    Z(0),
    A(1),
    C(2),
    ;

    companion object {
        fun fromCode(code: Int): SplWeighting? = entries.firstOrNull { it.code == code }
    }
}

enum class SplTimeWeighting {
    FAST,
    SLOW,
}

data class SplSettings(
    val weighting: SplWeighting = SplWeighting.A,
    val timeWeighting: SplTimeWeighting = SplTimeWeighting.FAST,
) {
    companion object {
        val Default = SplSettings()
    }
}

/**
 * One weighting's detector outputs in relative dBFS. [fastDbFs]/[slowDbFs] are RMS-based
 * exponential levels; [fastMaxDbFs], [fastMinDbFs], [slowMaxDbFs] and [slowMinDbFs] are extrema of
 * the corresponding time-weighted levels since reset. [peakDbFs] is the largest absolute
 * frequency-weighted sample (instantaneous peak); [leqDbFs] is the energy-equivalent level over
 * the measurement interval. SPL is never stored here: the app applies an explicit calibration.
 */
data class SplLevels(
    val fastDbFs: Float,
    val slowDbFs: Float,
    val fastMaxDbFs: Float,
    val slowMaxDbFs: Float,
    val fastMinDbFs: Float,
    val slowMinDbFs: Float,
    val peakDbFs: Float,
    val leqDbFs: Float,
)

/** Immutable decoded native SPL frame. Levels are ordered by [SplWeighting.code] (Z, A, C). */
class SplReading(
    val sequence: Long,
    val sampleRateHz: Int,
    val elapsedMillis: Long,
    val sampleCount: Long,
    val floorDbFs: Float = -120.0f,
    val weightingFit: Boolean = true,
    val levels: List<SplLevels>,
) {
    fun levelsFor(weighting: SplWeighting): SplLevels? = levels.getOrNull(weighting.code)
}

/**
 * One scalar microphone/reference calibration. The offset is derived from a real live Z-weighted
 * Fast reading: offset = calibratorLevelDbSpl - measuredLevelDbFs. It is persisted explicitly and
 * can be cleared. It is not a calibration certificate and does not make the phone a class-rated
 * sound level meter.
 */
data class SplCalibration(
    val calibratorLevelDbSpl: Float,
    val measuredLevelDbFs: Float,
    val calibratedAtEpochMillis: Long,
    val note: String = "",
) {
    val offsetDb: Float get() = calibratorLevelDbSpl - measuredLevelDbFs

    val isValid: Boolean
        get() = isSaneCalibration(calibratorLevelDbSpl, measuredLevelDbFs, calibratedAtEpochMillis)

    companion object {
        const val MIN_CALIBRATOR_DB = 40.0f
        const val MAX_CALIBRATOR_DB = 160.0f
        const val MIN_MEASURED_DBFS = -110.0f
        const val MAX_MEASURED_DBFS = 20.0f
        const val MAX_NOTE_LENGTH = 200

        /** Return a normalized valid record or null; never coerces an out-of-range reference. */
        fun validated(
            calibratorLevelDbSpl: Float,
            measuredLevelDbFs: Float,
            calibratedAtEpochMillis: Long,
            note: String = "",
        ): SplCalibration? {
            if (!isSaneCalibration(calibratorLevelDbSpl, measuredLevelDbFs, calibratedAtEpochMillis)) {
                return null
            }
            return SplCalibration(
                calibratorLevelDbSpl = calibratorLevelDbSpl,
                measuredLevelDbFs = measuredLevelDbFs,
                calibratedAtEpochMillis = calibratedAtEpochMillis,
                note = note.trim().take(MAX_NOTE_LENGTH),
            )
        }
    }
}

private fun isSaneCalibration(calibratorDb: Float, measuredDbFs: Float, atMillis: Long): Boolean =
    calibratorDb.isFinite() &&
        measuredDbFs.isFinite() &&
        calibratorDb in SplCalibration.MIN_CALIBRATOR_DB..SplCalibration.MAX_CALIBRATOR_DB &&
        measuredDbFs in SplCalibration.MIN_MEASURED_DBFS..SplCalibration.MAX_MEASURED_DBFS &&
        atMillis > 0L

/**
 * Immutable saved SPL measurement snapshot. It stores the calibration values used for the run, so
 * clearing or replacing the live calibration never rewrites history. Values are dB SPL at save
 * time and Leq uses the selected frequency weighting; Fast/Slow selection only affects max/min.
 */
data class SplRun(
    val timestampMillis: Long,
    val durationMillis: Long,
    val weighting: SplWeighting,
    val timeWeighting: SplTimeWeighting,
    val leqDbSpl: Float,
    val peakDbSpl: Float,
    val maxLevelDbSpl: Float,
    val calibration: SplCalibration,
) {
    val isValid: Boolean
        get() = timestampMillis > 0L &&
            durationMillis > 0L &&
            calibration.isValid &&
            listOf(leqDbSpl, peakDbSpl, maxLevelDbSpl).all { it.isFinite() }
}

/**
 * Bounded, versioned, newline-delimited history codec. This is a small DataStore preference until
 * the Room-backed session store arrives in Phase 7. All fields except the optional note are plain
 * numeric/enum tokens; the note is URL-base64 encoded so separators and newlines are safe.
 */
object SplRunCodec {
    const val MAX_RUNS = 20
    private const val VERSION = "v1"

    fun encode(runs: List<SplRun>): String =
        runs.asSequence()
            .filter { it.isValid }
            .take(MAX_RUNS)
            .joinToString("\n") { encodeLine(it) }

    fun decode(raw: String?): List<SplRun> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { decodeLine(it) }
            .take(MAX_RUNS)
            .toList()
    }

    private fun encodeLine(run: SplRun): String {
        val c = run.calibration
        val note = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(c.note.toByteArray(Charsets.UTF_8))
        return listOf(
            VERSION,
            run.timestampMillis.toString(),
            run.durationMillis.toString(),
            run.weighting.code.toString(),
            run.timeWeighting.name,
            run.leqDbSpl.toString(),
            run.peakDbSpl.toString(),
            run.maxLevelDbSpl.toString(),
            c.calibratorLevelDbSpl.toString(),
            c.measuredLevelDbFs.toString(),
            c.calibratedAtEpochMillis.toString(),
            note,
        ).joinToString("|")
    }

    private fun decodeLine(line: String): SplRun? {
        if (line.isBlank()) return null
        val fields = line.split('|')
        if (fields.size != 12 || fields[0] != VERSION) return null
        return runCatching {
            val timestamp = fields[1].toLong()
            val duration = fields[2].toLong()
            val weighting = SplWeighting.fromCode(fields[3].toInt()) ?: return null
            val timeWeighting = SplTimeWeighting.valueOf(fields[4])
            val note = String(Base64.getUrlDecoder().decode(fields[11]), Charsets.UTF_8)
            val calibration = SplCalibration.validated(
                calibratorLevelDbSpl = fields[8].toFloat(),
                measuredLevelDbFs = fields[9].toFloat(),
                calibratedAtEpochMillis = fields[10].toLong(),
                note = note,
            ) ?: return null
            SplRun(
                timestampMillis = timestamp,
                durationMillis = duration,
                weighting = weighting,
                timeWeighting = timeWeighting,
                leqDbSpl = fields[5].toFloat(),
                peakDbSpl = fields[6].toFloat(),
                maxLevelDbSpl = fields[7].toFloat(),
                calibration = calibration,
            ).takeIf { it.isValid }
        }.getOrNull()
    }
}

/** Return a new history list with [run] newest-first, bounded to [SplRunCodec.MAX_RUNS]. */
fun List<SplRun>.withSavedRun(run: SplRun): List<SplRun> =
    if (!run.isValid) this else (listOf(run) + this).take(SplRunCodec.MAX_RUNS)

/** Small helper for UI/model tests: calibrated SPL requires a valid record. */
fun calibrateLevelDb(levelDbFs: Float, calibration: SplCalibration?): Float? =
    calibration?.takeIf { it.isValid }?.let { levelDbFs + it.offsetDb }
