package com.spectra.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.spectra.model.ThemeMode

val LocalSpectraColors = staticCompositionLocalOf { DarkSpectraColors }
val LocalSpectraAccents = staticCompositionLocalOf { DarkAccents }

object SpectraShapes {
    val small = RoundedCornerShape(10.dp)
    val medium = RoundedCornerShape(14.dp)
    val large = RoundedCornerShape(20.dp)
    val extraLarge = RoundedCornerShape(26.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Theme, extended colours, accent palette and motion access for SPECTRA. */
object SpectraTheme {
    val colors: SpectraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSpectraColors.current

    val accents: SpectraAccents
        @Composable
        @ReadOnlyComposable
        get() = LocalSpectraAccents.current

    val motion: SpectraMotion
        @Composable
        @ReadOnlyComposable
        get() = LocalSpectraMotion.current

    @Composable
    operator fun invoke(
        themeMode: ThemeMode = ThemeMode.DARK,
        content: @Composable () -> Unit,
    ) {
        val darkTheme = when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
        val reducedMotion = rememberSystemReducedMotion()
        val motion = remember(reducedMotion) { SpectraMotion(reducedMotion) }
        val colors = if (darkTheme) DarkSpectraColors else LightSpectraColors
        val accents = if (darkTheme) DarkAccents else LightAccents
        val colorScheme = if (darkTheme) SpectraDarkColorScheme else SpectraLightColorScheme
        val view = LocalView.current
        val activity = LocalContextActivity()

        SideEffect {
            val window = activity?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }

        CompositionLocalProvider(
            LocalSpectraColors provides colors,
            LocalSpectraAccents provides accents,
            LocalSpectraMotion provides motion,
        ) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = SpectraTypography,
                shapes = Shapes(
                    extraSmall = SpectraShapes.small,
                    small = SpectraShapes.medium,
                    medium = SpectraShapes.medium,
                    large = SpectraShapes.large,
                    extraLarge = SpectraShapes.extraLarge,
                ),
                content = content,
            )
        }
    }
}

@Composable
private fun LocalContextActivity(): Activity? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) { context.findActivity() }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Unused default colour import anchor for consumers that build dynamic surface tokens. */
internal val Transparent = Color.Transparent
