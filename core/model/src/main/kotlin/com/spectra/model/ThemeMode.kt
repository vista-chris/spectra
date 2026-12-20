package com.spectra.model

/**
 * Appearance preference. SPECTRA is dark-first; [DARK] is deliberately the fallback for
 * missing or unknown persisted values.
 */
enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light"),
    ;

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: DARK
    }
}
