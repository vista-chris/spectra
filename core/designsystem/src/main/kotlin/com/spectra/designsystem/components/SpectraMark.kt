package com.spectra.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraAccentStrong

/**
 * SPECTRA's compact five-bar "prism" mark. Bars are drawn from the same rounded geometry as the
 * launcher icon; it is intentionally not a data visualization.
 */
@Composable
fun SpectraMark(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    containerColor: Color = SpectraAccentStrong,
    contentColor: Color = Color(0xFF241A08),
) {
    Canvas(modifier = modifier.size(size)) {
        val canvasWidth = this.size.width
        val canvasHeight = this.size.height
        drawRoundRect(
            color = containerColor,
            cornerRadius = CornerRadius(canvasWidth * 0.28f, canvasWidth * 0.28f),
        )

        val heights = floatArrayOf(0.28f, 0.50f, 0.76f, 0.56f, 0.36f)
        val alphas = floatArrayOf(0.66f, 0.86f, 1f, 0.86f, 0.66f)
        val barWidth = canvasWidth * 0.088f
        val gap = canvasWidth * 0.055f
        val totalWidth = heights.size * barWidth + (heights.size - 1) * gap
        val startX = (canvasWidth - totalWidth) / 2f
        val maxBarHeight = canvasHeight * 0.60f
        val centerY = canvasHeight / 2f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        heights.forEachIndexed { index, fraction ->
            val barHeight = maxBarHeight * fraction
            drawRoundRect(
                color = contentColor.copy(alpha = alphas[index]),
                topLeft = Offset(
                    x = startX + index * (barWidth + gap),
                    y = centerY - barHeight / 2f,
                ),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}
