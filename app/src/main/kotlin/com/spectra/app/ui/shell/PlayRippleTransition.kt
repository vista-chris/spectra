package com.spectra.app.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraTheme
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Expanding accent ripples born at the center Play button. They spread outward across the page
 * while a canvas-coloured veil lifts to reveal the Signal Generator underneath. Transient
 * spatial feedback only; reduced motion skips it in SpectraApp.
 */
@Composable
fun PlayRippleTransition(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val accent = SpectraTheme.colors.primary
    val canvasColor = SpectraTheme.colors.canvas
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("nav-ripple-transition")
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Swallow taps only while the short ripple veil is in front of the app.
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change -> change.consume() }
                        if (event.changes.none { change -> change.pressed }) break
                    }
                }
            },
    ) {
        val p = progress.coerceIn(0f, 1f)
        // Veil starts on the dashboard and clears completely to the generator page.
        drawRect(color = canvasColor.copy(alpha = 0.34f * (1f - p).pow(1.45f)))

        // The compact dock's Play center sits ~45 dp above the bottom of the padded root box.
        val origin = Offset(size.width / 2f, size.height - 45.dp.toPx())
        // Use the farthest viewport corner so the largest ripple leaves the page entirely.
        val reach = sqrt(
            size.width * size.width + (size.height * 0.6f) * (size.height * 0.6f),
        )
        // A soft accent bloom travels briefly at the launch point.
        val bloomRadius = (34.dp.toPx() + 120.dp.toPx() * p)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.30f * (1f - p)), accent.copy(alpha = 0f)),
                center = origin,
                radius = bloomRadius,
            ),
            radius = bloomRadius,
            center = origin,
        )

        // Three staggered concentric rings: launch together, expand outward, fade individually.
        val ringCount = 3
        for (index in 0 until ringCount) {
            val local = ((p - index * 0.11f) / (1f - index * 0.11f)).coerceIn(0f, 1f)
            if (p <= index * 0.11f) continue
            val expansion = 1f - (1f - local).pow(2.15f)
            val radius = reach * expansion
            val ringAlpha = (1f - local).pow(1.15f) * (0.72f - index * 0.12f)
            val strokeWidth = (3.6f - index * 0.65f - local * 1.25f).coerceAtLeast(1.1f).dp.toPx()
            drawCircle(
                color = accent.copy(alpha = ringAlpha),
                radius = radius,
                center = origin,
                style = Stroke(width = strokeWidth),
            )
        }
    }
}
