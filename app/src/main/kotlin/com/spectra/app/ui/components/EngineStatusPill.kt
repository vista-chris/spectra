package com.spectra.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spectra.app.R
import com.spectra.designsystem.components.StatusDot
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus

@Composable
fun EngineStatusPill(
    engine: EngineStatus,
    modifier: Modifier = Modifier,
) {
    val accents = SpectraTheme.accents
    // The design no longer uses status badges for the two steady states. Only transient or
    // attention states keep an inline pill so CONNECTING / CHECK INPUT / UNAVAILABLE stay visible.
    if (engine.phase == EnginePhase.RUNNING || engine.phase == EnginePhase.IDLE) return
    val (labelRes, tone) = when (engine.phase) {
        EnginePhase.STARTING -> R.string.status_connecting to accents.amber
        EnginePhase.ERROR -> R.string.status_check_input to accents.red
        EnginePhase.UNAVAILABLE -> R.string.status_unavailable to accents.red
        else -> return
    }
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(tone.copy(alpha = if (SpectraTheme.colors.isDark) 0.10f else 0.07f))
            .border(1.dp, tone.copy(alpha = 0.22f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color = tone, pulsing = engine.isRunning)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(labelRes),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}
