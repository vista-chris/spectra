package com.spectra.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraAccentStrong
import com.spectra.designsystem.theme.SpectraEaseOut
import com.spectra.designsystem.theme.SpectraMotionTokens
import com.spectra.designsystem.theme.SpectraTheme

/**
 * Tactile press feedback. The press scale is transform-only (graphics layer) and is disabled when
 * the system asks for reduced motion. Pair with the same [interactionSource] as clickable.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = SpectraTheme.motion
    val target = if (pressed && enabled && !motion.reduceMotion) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = motion.tween(
            millis = SpectraMotionTokens.Press,
            easing = SpectraEaseOut,
        ),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

enum class SpectraButtonStyle {
    Primary,
    Secondary,
    Ghost,
}

@Composable
fun SpectraButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: SpectraButtonStyle = SpectraButtonStyle.Primary,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 10.dp,
) {
    val colors = SpectraTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isEnabled = enabled && !loading

    val background = when (style) {
        SpectraButtonStyle.Primary -> colors.primaryStrong
        SpectraButtonStyle.Secondary -> scheme.surfaceVariant
        SpectraButtonStyle.Ghost -> Color.Transparent
    }
    val contentColor = when (style) {
        SpectraButtonStyle.Primary -> colors.onPrimary
        SpectraButtonStyle.Secondary -> scheme.onSurface
        SpectraButtonStyle.Ghost -> scheme.primary
    }.let { if (enabled || loading) it else it.copy(alpha = 0.45f) }
    val borderColor = when (style) {
        SpectraButtonStyle.Primary -> Color.Transparent
        SpectraButtonStyle.Secondary -> scheme.outlineVariant
        SpectraButtonStyle.Ghost -> Color.Transparent
    }

    val container = modifier
        .heightIn(min = 46.dp)
        .pressScale(interactionSource, isEnabled)
        .clip(shape)
        .background(background)
        .border(1.dp, borderColor, shape)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = isEnabled,
            role = Role.Button,
            onClick = onClick,
        )
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)

    Row(
        modifier = container,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = contentColor,
                strokeWidth = 2.dp,
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor,
            )
        }
        if (loading || icon != null) {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor,
            )
        }
    }
}

@Composable
fun SpectraTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedColor = if (enabled) contentColor else contentColor.copy(alpha = 0.45f)
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .pressScale(interactionSource, enabled)
            .clip(RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = resolvedColor,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = resolvedColor,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(5.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = resolvedColor,
            )
        }
    }
}

@Composable
fun SpectraIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedTint = if (enabled) tint else tint.copy(alpha = 0.4f)
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource, enabled)
            .clip(CircleShape)
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.55f))
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = resolvedTint,
        )
    }
}
