package com.spectra.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraEaseOut
import com.spectra.designsystem.theme.SpectraMotionTokens
import com.spectra.designsystem.theme.SpectraTheme
import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * A layout-stable entrance for dashboard/feature groups. Only opacity and a small translation
 * animate (graphics layer, no measurement-size changes); stagger delays are capped and disappear
 * with system reduced motion. Content remains immediately interactive.
 */
@Composable
fun Reveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val motion = SpectraTheme.motion
    val delayMillis = if (motion.reduceMotion) {
        0L
    } else {
        min(index, SpectraMotionTokens.StaggerMaxIndex).toLong() * SpectraMotionTokens.StaggerStep
    }
    var revealed by remember { mutableStateOf(motion.reduceMotion) }
    LaunchedEffect(index, motion.reduceMotion) {
        if (!revealed) {
            delay(delayMillis)
            revealed = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = motion.tween(SpectraMotionTokens.Standard, easing = SpectraEaseOut),
        label = "revealAlpha",
    )
    val offsetY by animateDpAsState(
        targetValue = if (revealed || motion.reduceMotion) 0.dp else 10.dp,
        animationSpec = motion.tween(
            SpectraMotionTokens.PageEnter,
            easing = SpectraEaseOut,
        ),
        label = "revealOffset",
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY.toPx()
        },
        content = { content() },
    )
}
