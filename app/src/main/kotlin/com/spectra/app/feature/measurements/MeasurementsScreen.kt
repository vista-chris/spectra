package com.spectra.app.feature.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectra.app.R
import com.spectra.app.model.Instrument
import com.spectra.app.ui.components.SpectraPage
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraHairline
import com.spectra.designsystem.theme.SpectraTheme

/**
 * Analyze / Measurements — deliberately flat and quiet like the Signal Generator and Settings
 * redesigns. No phase story, progress, badges, marketing copy or cards: just four real workspaces.
 */
@Composable
fun MeasurementsScreen(
    onOpenInstrument: (Instrument) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SpectraPage {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = stringResource(R.string.measurements_overline))
                Spacer(Modifier.height(9.dp))
                Text(
                    text = stringResource(R.string.measurements_title),
                    color = scheme.onBackground,
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
        items(
            items = Instrument.measurements,
            key = { instrument -> instrument.key },
        ) { instrument ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("measurement-row-${instrument.key}")
                        .clickable(role = Role.Button) { onOpenInstrument(instrument) }
                        .padding(vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(instrument.titleRes),
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                            ),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = stringResource(instrument.descriptionRes),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                        )
                    }
                    Text(
                        text = "→",
                        color = SpectraTheme.colors.primary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                SpectraHairline(color = scheme.outlineVariant.copy(alpha = 0.55f))
            }
        }
    }
}
