package com.spectra.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Shared brand palette from the SPECTRA visual direction.
val SpectraBackground = Color(0xFF09090B)
val SpectraSurface = Color(0xFF18181B)
val SpectraElevatedSurface = Color(0xFF27272A)
val SpectraBorder = Color(0xFF3F3F46)
val SpectraTextPrimary = Color(0xFFFAFAFA)
val SpectraTextSecondary = Color(0xFFA1A1AA)
// Warm CamLink-like gold accent. Interactive highlights use this family; measured audio levels
// stay on the green / yellow / red palette below.
val SpectraAccent = Color(0xFFF5B85C)
val SpectraAccentStrong = Color(0xFFE2A84A)
val SpectraAccentBright = Color(0xFFFFD596)
val SpectraSuccess = Color(0xFF22C55E)
val SpectraWarning = Color(0xFFF59E0B)
val SpectraError = Color(0xFFEF4444)

// Shared traffic-light audio palette. RTA level bars, the SPL gauge and Spectrogram intensity
// all use these same green / yellow / red anchors so louder data always reads the same way.
val SpectraAudioGreen = Color(0xFF22C55E)
val SpectraAudioYellow = Color(0xFFFACC15)
val SpectraAudioRed = Color(0xFFEF4444)

@Immutable
data class SpectraColors(
    val canvas: Color,
    val surface: Color,
    val raisedSurface: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val primary: Color,
    val primaryStrong: Color,
    val onPrimary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val isDark: Boolean,
)

internal val DarkSpectraColors = SpectraColors(
    canvas = SpectraBackground,
    surface = SpectraSurface,
    raisedSurface = SpectraElevatedSurface,
    border = SpectraBorder,
    borderStrong = Color(0xFF52525B),
    textPrimary = SpectraTextPrimary,
    textSecondary = SpectraTextSecondary,
    textTertiary = Color(0xFF71717A),
    primary = SpectraAccent,
    primaryStrong = SpectraAccentStrong,
    onPrimary = Color(0xFF22170A),
    success = SpectraSuccess,
    warning = SpectraWarning,
    error = SpectraError,
    isDark = true,
)

internal val LightSpectraColors = SpectraColors(
    canvas = Color(0xFFF6F6F7),
    surface = Color(0xFFFFFFFF),
    raisedSurface = Color(0xFFF1F1F3),
    border = Color(0xFFD4D4D8),
    borderStrong = Color(0xFFA1A1AA),
    textPrimary = Color(0xFF18181B),
    textSecondary = Color(0xFF52525B),
    textTertiary = Color(0xFF71717A),
    primary = Color(0xFF8A5A06),
    primaryStrong = Color(0xFF7A4F00),
    onPrimary = Color.White,
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    error = Color(0xFFDC2626),
    isDark = false,
)

/**
 * Accent colours for instruments and data. Kept separate from Material's semantic primary so the
 * RTA, SPL, Transfer Function, and Impulse Response views can share one coherent colour language.
 */
@Immutable
data class SpectraAccents(
    val blue: Color,
    val green: Color,
    val amber: Color,
    val violet: Color,
    val red: Color,
    val cyan: Color,
    val neutral: Color,
)

internal val DarkAccents = SpectraAccents(
    blue = SpectraAccent,
    green = SpectraSuccess,
    amber = SpectraWarning,
    violet = Color(0xFFA78BFA),
    red = SpectraError,
    cyan = Color(0xFF38BDF8),
    neutral = SpectraTextSecondary,
)

internal val LightAccents = SpectraAccents(
    blue = Color(0xFF8A5A06),
    green = Color(0xFF16A34A),
    amber = Color(0xFFD97706),
    violet = Color(0xFF7C3AED),
    red = Color(0xFFDC2626),
    cyan = Color(0xFF0891B2),
    neutral = Color(0xFF52525B),
)

internal val SpectraDarkColorScheme = darkColorScheme(
    primary = SpectraAccent,
    onPrimary = Color(0xFF22170A),
    primaryContainer = Color(0xFF3A2A10),
    onPrimaryContainer = Color(0xFFFFE2B6),
    inversePrimary = SpectraAccentBright,
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF18181B),
    secondaryContainer = SpectraElevatedSurface,
    onSecondaryContainer = SpectraTextPrimary,
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF22124D),
    tertiaryContainer = Color(0xFF3B276B),
    onTertiaryContainer = Color(0xFFEDE9FE),
    background = SpectraBackground,
    onBackground = SpectraTextPrimary,
    surface = SpectraSurface,
    onSurface = SpectraTextPrimary,
    surfaceVariant = SpectraElevatedSurface,
    onSurfaceVariant = SpectraTextSecondary,
    surfaceTint = SpectraAccent,
    inverseSurface = SpectraTextPrimary,
    inverseOnSurface = SpectraSurface,
    error = SpectraError,
    onError = Color.White,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    outline = SpectraBorder,
    outlineVariant = SpectraBorder,
    scrim = Color.Black,
    surfaceBright = SpectraElevatedSurface,
    surfaceContainer = SpectraSurface,
    surfaceContainerHigh = SpectraElevatedSurface,
    surfaceContainerHighest = SpectraElevatedSurface,
    surfaceContainerLow = SpectraSurface,
    surfaceContainerLowest = SpectraBackground,
    surfaceDim = SpectraBackground,
)

internal val SpectraLightColorScheme = lightColorScheme(
    primary = Color(0xFF8A5A06),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE9BF),
    onPrimaryContainer = Color(0xFF3B2600),
    inversePrimary = SpectraAccent,
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E4E7),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFF6D28D9),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF3B0764),
    background = Color(0xFFF6F6F7),
    onBackground = Color(0xFF18181B),
    surface = Color.White,
    onSurface = Color(0xFF18181B),
    surfaceVariant = Color(0xFFF1F1F3),
    onSurfaceVariant = Color(0xFF52525B),
    surfaceTint = Color(0xFF8A5A06),
    inverseSurface = Color(0xFF27272A),
    inverseOnSurface = Color(0xFFFAFAFA),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    outline = Color(0xFFA1A1AA),
    outlineVariant = Color(0xFFD4D4D8),
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1F1F3),
    surfaceContainerHighest = Color(0xFFE4E4E7),
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainerLowest = Color.White,
    surfaceDim = Color(0xFFE4E4E7),
)
