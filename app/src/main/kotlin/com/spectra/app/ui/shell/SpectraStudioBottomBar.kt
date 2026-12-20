package com.spectra.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectra.app.R
import com.spectra.app.navigation.TopLevelDestination
import com.spectra.app.navigation.icon
import com.spectra.designsystem.icons.SpectraIcons
import com.spectra.designsystem.theme.SpectraTheme

/**
 * Reference-driven dark studio dock: a black rounded bar, four quiet tabs (Home, Analyze,
 * Sessions, Settings) and a centered play action at the SAME height as the other icons. The play
 * circle uses the active app accent colour (not a bespoke palette) and opens the real Signal
 * Generator. There is no Tools destination.
 */
@Composable
fun SpectraStudioBottomBar(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    onPlay: () -> Unit,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = TopLevelDestination.entries
    val accent = SpectraTheme.colors.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    // Blend seamlessly into the active app canvas (black in dark mode) with no border or seam.
    val barColor = SpectraTheme.colors.canvas
    val inactiveInk = Color(0xFFB7B9BD)
    val barShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val slots: List<TopLevelDestination?> = listOf(
        destinations[0],
        destinations[1],
        null,
        destinations[2],
        destinations[3],
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(82.dp)
            .background(barColor, barShape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slots.forEach { destination ->
            if (destination == null) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(66.dp)
                            .drawBehind {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val glowRadius = size.minDimension * 0.70f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.28f),
                                            accent.copy(alpha = 0.10f),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = glowRadius,
                                    ),
                                    radius = glowRadius,
                                    center = center,
                                )
                            }
                            .shadow(
                                elevation = 10.dp,
                                shape = CircleShape,
                                ambientColor = accent.copy(alpha = 0.48f),
                                spotColor = accent.copy(alpha = 0.56f),
                            )
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(role = Role.Button) {
                                onHaptic()
                                onPlay()
                            }
                            .semantics { contentDescription = "Open signal generator" }
                            .testTag("nav-generator-play"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SpectraIcons.Play,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(27.dp),
                        )
                    }
                }
            } else {
                val selected = destination == current
                val tint = if (selected) accent else inactiveInk
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("nav-item-${destination.route}")
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    onHaptic()
                                    onSelect(destination)
                                }
                            },
                        )
                        .padding(top = 16.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = destination.icon(),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(25.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(destination.labelRes),
                        color = tint,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            letterSpacing = 0.1.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
