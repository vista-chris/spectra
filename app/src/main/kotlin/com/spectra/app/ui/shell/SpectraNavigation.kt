package com.spectra.app.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectra.app.BuildConfig
import com.spectra.app.R
import com.spectra.app.navigation.TopLevelDestination
import com.spectra.app.navigation.icon
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraMark
import com.spectra.designsystem.components.pressScale
import com.spectra.designsystem.theme.SpectraEaseInOut
import com.spectra.designsystem.theme.SpectraMotionTokens
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType

/**
 * Phone/compact navigation: a rounded dock with a single sliding selection surface. The indicator
 * is the only moving object; icon/label colour crossfades finish faster.
 */
@Composable
fun SpectraBottomBar(
    current: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = TopLevelDestination.entries
    val motion = SpectraTheme.motion
    val colors = SpectraTheme.colors
    val scheme = MaterialTheme.colorScheme
    val selectedIndex = destinations.indexOf(current).coerceAtLeast(0)
    val outerShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    val itemShape = RoundedCornerShape(17.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(colors.surface)
            .border(1.dp, colors.border, outerShape)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val rowHeight = 58.dp
            val itemWidthPx = constraints.maxWidth / destinations.size.toFloat()
            val targetOffset = with(density) { (itemWidthPx * selectedIndex).toDp() }
            val indicatorOffset by animateDpAsState(
                targetValue = targetOffset,
                animationSpec = motion.tween(
                    SpectraMotionTokens.Standard,
                    easing = SpectraEaseInOut,
                ),
                label = "bottomNavIndicator",
            )

            Box(modifier = Modifier.fillMaxWidth().height(rowHeight)) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .fillMaxWidth(1f / destinations.size)
                        .height(rowHeight)
                        .padding(horizontal = 2.dp)
                        .clip(itemShape)
                        .background(
                            colors.primary.copy(
                                alpha = if (colors.isDark) 0.14f else 0.09f,
                            ),
                        )
                        .border(1.dp, colors.primary.copy(alpha = 0.20f), itemShape),
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    destinations.forEach { destination ->
                        val selected = destination == current
                        val interaction = remember(destination) { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (selected) colors.primary else scheme.onSurfaceVariant,
                            animationSpec = motion.tween(SpectraMotionTokens.Fast),
                            label = "navItemTint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !motion.reduceMotion) 1.05f else 1f,
                            animationSpec = motion.tween(SpectraMotionTokens.Fast),
                            label = "navIconScale",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .pressScale(interaction)
                                .clip(itemShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    interactionSource = interaction,
                                    indication = LocalIndication.current,
                                    onClick = {
                                        if (!selected) {
                                            onHaptic()
                                            onSelect(destination)
                                        }
                                    },
                                )
                                .padding(top = 5.dp, bottom = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = destination.icon(),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                                tint = tint,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(destination.labelRes),
                                color = tint,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tablet/desktop navigation rail. At medium widths labels sit below compact icons; at expanded
 * widths it becomes a labelled side rail and anchors the wider content canvas.
 */
@Composable
fun SpectraNavigationRail(
    current: TopLevelDestination?,
    expanded: Boolean,
    onSelect: (TopLevelDestination) -> Unit,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SpectraTheme.motion
    val colors = SpectraTheme.colors
    val scheme = MaterialTheme.colorScheme
    val railWidth = if (expanded) 232.dp else 86.dp
    val horizontalPadding = if (expanded) 14.dp else 8.dp

    Column(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(colors.surface)
            .drawBehind {
                drawLine(
                    color = colors.border,
                    start = Offset(size.width - 1.dp.toPx(), 0f),
                    end = Offset(size.width - 1.dp.toPx(), size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(horizontal = horizontalPadding)
            .padding(top = 18.dp, bottom = 14.dp),
        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (expanded) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpectraMark(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp,
                    )
                    Text(
                        text = stringResource(R.string.brand_descriptor),
                        color = scheme.onSurfaceVariant,
                        style = SpectraType.overline.copy(fontSize = 8.5.sp, letterSpacing = 0.8.sp),
                        maxLines = 1,
                    )
                }
            }
        } else {
            SpectraMark(size = 38.dp)
        }

        Spacer(Modifier.height(26.dp))
        if (expanded) {
            SectionLabel(
                text = stringResource(R.string.rail_workspace),
                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(1.dp)
                    .background(colors.border),
            )
            Spacer(Modifier.height(12.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == current
                val interaction = remember(destination) { MutableInteractionSource() }
                val shape = RoundedCornerShape(15.dp)
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.primary else scheme.onSurfaceVariant,
                    animationSpec = motion.tween(SpectraMotionTokens.Fast),
                    label = "railItemTint",
                )
                val container by animateColorAsState(
                    targetValue = if (selected) {
                        colors.primary.copy(alpha = if (colors.isDark) 0.14f else 0.09f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = motion.tween(SpectraMotionTokens.Standard),
                    label = "railItemContainer",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !motion.reduceMotion) 1.06f else 1f,
                    animationSpec = motion.tween(SpectraMotionTokens.Fast),
                    label = "railIconScale",
                )
                val itemBase = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (expanded) 50.dp else 58.dp)
                    .pressScale(interaction)
                    .clip(shape)
                    .background(container)
                    .border(
                        width = 1.dp,
                        color = if (selected) colors.primary.copy(alpha = 0.22f) else Color.Transparent,
                        shape = shape,
                    )
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = {
                            if (!selected) {
                                onHaptic()
                                onSelect(destination)
                            }
                        },
                    )
                    .padding(
                        horizontal = if (expanded) 12.dp else 4.dp,
                        vertical = if (expanded) 8.dp else 7.dp,
                    )

                if (expanded) {
                    Row(
                        modifier = itemBase,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = destination.icon(),
                            contentDescription = null,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            tint = tint,
                        )
                        Spacer(Modifier.width(11.dp))
                        Text(
                            text = stringResource(destination.railLabelRes),
                            color = tint,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Column(
                        modifier = itemBase,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = destination.icon(),
                            contentDescription = null,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            tint = tint,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(destination.labelRes),
                            color = tint,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))
        if (expanded) {
            Column(modifier = Modifier.padding(start = 10.dp, bottom = 2.dp)) {
                SectionLabel(text = stringResource(R.string.rail_foundation))
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
            }
        } else {
            Text(
                text = "0.1",
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
        }
    }
}
