package com.spectra.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraTheme

/** Eight short rails; filled phases explain where the product currently stands. */
@Composable
fun PhaseProgress(
    currentPhase: Int,
    modifier: Modifier = Modifier,
    totalPhases: Int = 8,
    contentDescription: String = "",
) {
    val active = SpectraTheme.accents.blue
    val inactive = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = currentPhase.coerceIn(0, totalPhases).toFloat(),
                    range = 0f..totalPhases.toFloat(),
                )
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(totalPhases) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (index < currentPhase) active else inactive),
            )
        }
    }
}
