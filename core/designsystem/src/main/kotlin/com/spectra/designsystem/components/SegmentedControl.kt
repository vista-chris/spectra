package com.spectra.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraEaseOut
import com.spectra.designsystem.theme.SpectraShapes
import com.spectra.designsystem.theme.SpectraTheme

@Immutable
data class SegmentOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * Equal-width segmented choice with an animated surface highlight. Selection semantics are exposed
 * as a radio group. Use for small, mutually exclusive settings (e.g. appearance).
 */
@Composable
fun <T> SpectraSegmentedControl(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val motion = SpectraTheme.motion
    val scheme = MaterialTheme.colorScheme
    val outerShape = SpectraShapes.medium
    val innerShape = RoundedCornerShape(11.dp)
    val colorAnimation = motion.tween<Color>(170, easing = SpectraEaseOut)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(scheme.surfaceVariant)
            .border(1.dp, scheme.outlineVariant, outerShape)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            val interactionSource = remember(option.value) { MutableInteractionSource() }
            val background by animateColorAsState(
                targetValue = if (isSelected) scheme.surface else Color.Transparent,
                animationSpec = colorAnimation,
                label = "segmentBackground",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                animationSpec = colorAnimation,
                label = "segmentContent",
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) scheme.outline else Color.Transparent,
                animationSpec = colorAnimation,
                label = "segmentBorder",
            )
            val itemModifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 38.dp)
                .pressScale(interactionSource, enabled && !isSelected)
                .clip(innerShape)
                .background(background)
                .border(1.dp, borderColor, innerShape)
                .selectable(
                    selected = isSelected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = { onSelected(option.value) },
                )
                .padding(horizontal = 6.dp, vertical = 7.dp)

            Row(
                modifier = itemModifier,
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = contentColor,
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = option.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
