package com.spectra.model

/** The three realtime modules that can be shown on the Live Glass main page. */
enum class DashboardModule {
    RTA,
    SPL,
    SPECTRO,
}

/**
 * Visibility settings for the main dashboard modules. All three default to visible so a fresh
 * launch immediately shows the live RTA, SPL and Spectro views once microphone permission exists.
 * Hiding a module is display-only: input remains live for the modules that are still visible.
 */
data class DashboardSettings(
    val rtaEnabled: Boolean = true,
    val splEnabled: Boolean = true,
    val spectroEnabled: Boolean = true,
) {
    fun isEnabled(module: DashboardModule): Boolean = when (module) {
        DashboardModule.RTA -> rtaEnabled
        DashboardModule.SPL -> splEnabled
        DashboardModule.SPECTRO -> spectroEnabled
    }

    fun with(module: DashboardModule, enabled: Boolean): DashboardSettings = when (module) {
        DashboardModule.RTA -> copy(rtaEnabled = enabled)
        DashboardModule.SPL -> copy(splEnabled = enabled)
        DashboardModule.SPECTRO -> copy(spectroEnabled = enabled)
    }

    val enabledCount: Int
        get() = listOf(rtaEnabled, splEnabled, spectroEnabled).count { it }

    companion object {
        val Default = DashboardSettings()
    }
}

/**
 * One dashboard SPL reading in dB SPL. If a valid Phase 3 calibration exists its offset is used
 * and [calibrated] is true. Without calibration, the dashboard still provides an immediate
 * **uncalibrated phone-microphone estimate** using a fixed, clearly disclosed reference offset;
 * it is never written as a calibration and never used by the calibrated SPL workspace.
 */
data class DashboardSplValue(
    val levelDbSpl: Float,
    val maxDbSpl: Float?,
    val weighting: SplWeighting,
    val timeWeighting: SplTimeWeighting,
    val calibrated: Boolean,
    val offsetDb: Float,
) {
    val isEstimate: Boolean get() = !calibrated

    val descriptor: String
        get() = "SPL ${weighting.name} ${if (timeWeighting == SplTimeWeighting.FAST) "Fast" else "Slow"}"

    val fraction: Float
        get() = ((levelDbSpl - DashboardSpl.GAUGE_MIN_DB) /
            (DashboardSpl.GAUGE_MAX_DB - DashboardSpl.GAUGE_MIN_DB)).coerceIn(0f, 1f)
}

object DashboardSpl {
    /**
     * Reference used only for the live uncalibrated estimate: 0 dBFS is presented as 120 dB SPL.
     * This is a conventional phone-mic rough scale, not a traceable calibration or a claim of
     * accuracy. A valid user calibration replaces it for the dashboard reading.
     */
    const val ESTIMATE_OFFSET_DB = 120f
    const val GAUGE_MIN_DB = 30f
    const val GAUGE_MAX_DB = 120f

    /** Presentation-only colour bands on the dashboard gauge, in dB on that gauge. */
    const val GAUGE_YELLOW_ABOVE_DB = 85f
    const val GAUGE_RED_ABOVE_DB = 105f

    /**
     * Resolve the visible dashboard SPL value. Returns null while the detector has no usable live
     * reading (no frame, stopped sample clock, finite-value failure or a reading at the floor).
     */
    fun from(
        frame: SplReading?,
        settings: SplSettings,
        calibration: SplCalibration?,
    ): DashboardSplValue? {
        if (frame == null || frame.sampleCount <= 0L) return null
        val levels = frame.levelsFor(settings.weighting) ?: return null
        val raw = when (settings.timeWeighting) {
            SplTimeWeighting.FAST -> levels.fastDbFs
            SplTimeWeighting.SLOW -> levels.slowDbFs
        }
        val rawMax = when (settings.timeWeighting) {
            SplTimeWeighting.FAST -> levels.fastMaxDbFs
            SplTimeWeighting.SLOW -> levels.slowMaxDbFs
        }
        if (!raw.isFinite() || raw <= frame.floorDbFs + 0.05f) return null
        val validCalibration = calibration?.takeIf { it.isValid }
        val offset = validCalibration?.offsetDb ?: ESTIMATE_OFFSET_DB
        if (!offset.isFinite()) return null
        val level = raw + offset
        if (!level.isFinite()) return null
        return DashboardSplValue(
            levelDbSpl = level,
            maxDbSpl = (rawMax + offset).takeIf { it.isFinite() },
            weighting = settings.weighting,
            timeWeighting = settings.timeWeighting,
            calibrated = validCalibration != null,
            offsetDb = offset,
        )
    }
}
