package com.spectra.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spectra.app.R
import com.spectra.app.model.Instrument
import com.spectra.app.model.accentColor
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType

/**
 * Shared instrument list row. Available instruments open their real workspace; future phases open
 * an honest overview and are clearly marked Planned/Up next.
 */
@Composable
fun InstrumentSummaryCard(
    instrument: Instrument,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = instrument.accentColor()
    val phaseLabel = stringResource(R.string.phase_badge, instrument.phase)
    val timingLabel = stringResource(
        when {
            instrument.isAvailable -> R.string.phase_available
            instrument.isUpNext -> R.string.phase_up_next
            else -> R.string.phase_planned
        },
    )
    SpectraCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(instrument.titleRes),
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                SpectraBadge(
                    text = phaseLabel,
                    tint = accent,
                    container = accent.copy(
                        alpha = if (SpectraTheme.colors.isDark) 0.12f else 0.08f,
                    ),
                    borderColor = accent.copy(alpha = 0.22f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timingLabel,
                    color = if (instrument.isAvailable) accent else scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = stringResource(instrument.quickRes),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
