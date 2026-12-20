package com.spectra.model

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val hapticsEnabled: Boolean = true,
    val rta: RtaSettings = RtaSettings.Default,
    val spl: SplSettings = SplSettings.Default,
    val splCalibration: SplCalibration? = null,
    val splRuns: List<SplRun> = emptyList(),
    val generator: GeneratorSettings = GeneratorSettings.Default,
    val dashboard: DashboardSettings = DashboardSettings.Default,
    /** Null means automatic: prefer the top built-in mic when the phone reports several. */
    val microphoneDeviceId: Int? = null,
    val transfer: TransferSettings = TransferSettings.Default,
)
