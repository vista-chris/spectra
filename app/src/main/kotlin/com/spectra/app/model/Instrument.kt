package com.spectra.app.model

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.spectra.app.R
import com.spectra.designsystem.theme.SpectraTheme

enum class AccentToken {
    BLUE,
    GREEN,
    VIOLET,
    AMBER,
    CYAN,
}

@Composable
fun AccentToken.color(): Color = when (this) {
    AccentToken.BLUE -> SpectraTheme.accents.blue
    AccentToken.GREEN -> SpectraTheme.accents.green
    AccentToken.VIOLET -> SpectraTheme.accents.violet
    AccentToken.AMBER -> SpectraTheme.accents.amber
    AccentToken.CYAN -> SpectraTheme.accents.cyan
}

/**
 * Instruments visible in the Phase 1 product map. Their descriptions are intentional, honest
 * previews of later phases: no screen here fabricates measurements or signal-generator output.
 */
enum class Instrument(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val shortTitleRes: Int,
    @StringRes val quickRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val foundationRes: Int,
    @ArrayRes val capabilitiesRes: Int,
    val phase: Int,
    val accent: AccentToken,
) {
    RTA(
        key = "rta",
        titleRes = R.string.module_rta_title,
        shortTitleRes = R.string.module_rta_short,
        quickRes = R.string.quick_rta,
        descriptionRes = R.string.module_rta_description,
        foundationRes = R.string.module_rta_foundation,
        capabilitiesRes = R.array.rta_capabilities,
        phase = 2,
        accent = AccentToken.BLUE,
    ),
    SPL(
        key = "spl",
        titleRes = R.string.module_spl_title,
        shortTitleRes = R.string.module_spl_short,
        quickRes = R.string.quick_spl,
        descriptionRes = R.string.module_spl_description,
        foundationRes = R.string.module_spl_foundation,
        capabilitiesRes = R.array.spl_capabilities,
        phase = 3,
        accent = AccentToken.GREEN,
    ),
    TRANSFER(
        key = "transfer",
        titleRes = R.string.module_transfer_title,
        shortTitleRes = R.string.module_transfer_short,
        quickRes = R.string.quick_transfer,
        descriptionRes = R.string.module_transfer_description,
        foundationRes = R.string.module_transfer_foundation,
        capabilitiesRes = R.array.transfer_capabilities,
        phase = 5,
        accent = AccentToken.VIOLET,
    ),
    IMPULSE(
        key = "impulse",
        titleRes = R.string.module_impulse_title,
        shortTitleRes = R.string.module_impulse_short,
        quickRes = R.string.quick_impulse,
        descriptionRes = R.string.module_impulse_description,
        foundationRes = R.string.module_impulse_foundation,
        capabilitiesRes = R.array.impulse_capabilities,
        phase = 6,
        accent = AccentToken.AMBER,
    ),
    GENERATOR(
        key = "generator",
        titleRes = R.string.module_generator_title,
        shortTitleRes = R.string.module_generator_short,
        quickRes = R.string.quick_generator,
        descriptionRes = R.string.module_generator_description,
        foundationRes = R.string.module_generator_foundation,
        capabilitiesRes = R.array.generator_capabilities,
        phase = 4,
        accent = AccentToken.CYAN,
    ),
    ;

    val isMeasurement: Boolean get() = this != GENERATOR
    val isAvailable: Boolean get() = this == RTA || this == SPL || this == GENERATOR || this == TRANSFER || this == IMPULSE
    val isUpNext: Boolean get() = false

    companion object {
        val measurements: List<Instrument> = entries.filter { it.isMeasurement }

        fun fromKey(key: String?): Instrument? = entries.firstOrNull { it.key == key }
    }
}

@Composable
fun Instrument.accentColor(): Color = accent.color()
