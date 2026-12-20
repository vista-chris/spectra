package com.spectra.app.feature.instrument

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spectra.app.R
import com.spectra.app.model.Instrument
import com.spectra.app.model.accentColor
import com.spectra.app.ui.components.InstrumentArt
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.Reveal
import com.spectra.app.ui.components.SpectraPage
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType

/**
 * Honest preview for a later-phase instrument. It explains scope and the existing foundation
 * without offering disabled fake controls or fabricated traces.
 */
@Composable
fun InstrumentOverviewScreen(
    instrument: Instrument,
    onBack: () -> Unit,
    backContentDescription: String,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = instrument.accentColor()
    val capabilities = stringArrayResource(instrument.capabilitiesRes)
    val phaseLabel = stringResource(R.string.phase_badge, instrument.phase)
    val timingLabel = stringResource(
        if (instrument.phase == 2) R.string.phase_up_next else R.string.phase_planned,
    )
    val artShape = RoundedCornerShape(16.dp)

    SpectraPage(contentMaxWidth = 920.dp, revealItems = false) {
        item(key = "top-bar") {
            SpectraTopAppBar(
                title = stringResource(instrument.titleRes),
                onBack = onBack,
                backContentDescription = backContentDescription,
            )
        }
        item(key = "hero") {
            Reveal(index = 0) {
                SpectraCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = accent.copy(alpha = 0.24f),
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SpectraBadge(
                                text = phaseLabel,
                                tint = accent,
                                container = accent.copy(
                                    alpha = if (SpectraTheme.colors.isDark) 0.13f else 0.08f,
                                ),
                                borderColor = accent.copy(alpha = 0.24f),
                            )
                            Text(
                                text = timingLabel,
                                color = scheme.onSurfaceVariant,
                                style = SpectraType.meta,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(instrument.descriptionRes),
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(18.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(188.dp)
                                .clip(artShape)
                                .background(scheme.background)
                                .border(1.dp, scheme.outlineVariant, artShape)
                                .padding(14.dp),
                        ) {
                            InstrumentArt(
                                instrument = instrument,
                                modifier = Modifier.fillMaxSize(),
                                accent = accent,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.overview_art_caption),
                            color = scheme.onSurfaceVariant,
                            style = SpectraType.meta,
                        )
                    }
                }
            }
        }
        item(key = "not-available") {
            Reveal(index = 1) {
                SpectraCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.overview_not_available_title),
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.overview_not_available_body),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        item(key = "capabilities") {
            Reveal(index = 2) {
                Column {
                    SectionLabel(text = stringResource(R.string.overview_planned_heading))
                    Spacer(Modifier.height(10.dp))
                    SpectraCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            capabilities.forEach { capability ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                    Spacer(Modifier.width(11.dp))
                                    Text(
                                        text = capability,
                                        modifier = Modifier.weight(1f),
                                        color = scheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    R.string.overview_scope_caption,
                                    instrument.phase,
                                ),
                                color = scheme.onSurfaceVariant,
                                style = SpectraType.meta,
                            )
                        }
                    }
                }
            }
        }
        item(key = "foundation") {
            Reveal(index = 3) {
                Column {
                    SectionLabel(text = stringResource(R.string.overview_foundation_heading))
                    Spacer(Modifier.height(10.dp))
                    SpectraCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Column {
                            SpectraBadge(
                                text = stringResource(R.string.measurements_phase_badge),
                                tint = SpectraTheme.colors.primary,
                                container = SpectraTheme.colors.primary.copy(
                                    alpha = if (SpectraTheme.colors.isDark) 0.13f else 0.08f,
                                ),
                                borderColor = SpectraTheme.colors.primary.copy(alpha = 0.24f),
                            )
                            Spacer(Modifier.height(11.dp))
                            Text(
                                text = stringResource(instrument.foundationRes),
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(13.dp))
                            PhaseProgress(
                currentPhase = 7,
                                totalPhases = 8,
                                contentDescription = stringResource(
                                    R.string.phase_progress_content_description,
                    7,
                                    8,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
