package com.spectra.designsystem.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/** Strong ease-out for entrances and feedback; movement uses strong ease-in-out. */
val SpectraEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val SpectraEaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

/**
 * Deliberately small motion vocabulary. Durations are tuned for a professional tool: crisp press
 * feedback, quick state changes, and slightly longer spatial navigation. When the OS animator
 * duration scale is zero, movement and delays become instant while comprehension fades may remain.
 */
@Immutable
data class SpectraMotion(
    val reduceMotion: Boolean = false,
) {
    fun duration(millis: Int): Int = if (reduceMotion) 0 else millis

    fun slideFraction(fraction: Float): Float = if (reduceMotion) 0f else fraction

    fun <T> tween(
        millis: Int,
        delayMillis: Int = 0,
        easing: Easing = SpectraEaseOut,
    ): TweenSpec<T> = tween(
        durationMillis = duration(millis),
        delayMillis = if (reduceMotion) 0 else delayMillis,
        easing = easing,
    )

    val pressScale: Float get() = if (reduceMotion) 1f else 0.97f
}

object SpectraMotionTokens {
    const val Press = 90
    const val Fast = 150
    const val Standard = 200
    const val PageEnter = 260
    const val PageExit = 160
    const val Wave = 300
    const val StaggerStep = 32
    const val StaggerMaxIndex = 5
    const val Pulse = 1_400
}

val LocalSpectraMotion = staticCompositionLocalOf { SpectraMotion() }

/**
 * Mirrors Android's "Remove animations" / animator duration scale. Updates live if the user
 * changes the system setting while SPECTRA is open.
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(readReducedMotion(context)) }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readReducedMotion(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private fun readReducedMotion(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
} catch (_: Settings.SettingNotFoundException) {
    false
}
