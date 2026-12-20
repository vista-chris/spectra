package com.spectra.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraEaseOut
import com.spectra.designsystem.theme.SpectraMotionTokens
import com.spectra.designsystem.theme.SpectraShapes
import com.spectra.designsystem.theme.SpectraTheme

@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    pulsing: Boolean = false,
) {
    val motion = SpectraTheme.motion
    val transition = rememberInfiniteTransition(label = "statusPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (motion.reduceMotion) 1 else SpectraMotionTokens.Pulse,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "statusPulseAlpha",
    )
    val haloAlpha = if (pulsing && !motion.reduceMotion) pulse else 0.22f

    Box(
        modifier = modifier
            .size(10.dp)
            .drawBehind {
                drawCircle(color = color.copy(alpha = 0.16f), radius = size.minDimension / 2f)
                drawCircle(
                    color = color.copy(alpha = haloAlpha),
                    radius = size.minDimension * 0.30f,
                )
            },
    )
}

@Composable
fun SpectraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val motion = SpectraTheme.motion
    val colors = SpectraTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = motion.tween(180, easing = SpectraEaseOut),
        label = "switchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.primary else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = motion.tween(160),
        label = "switchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motion.tween(160),
        label = "switchThumbColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = motion.tween(160),
        label = "switchBorder",
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 30.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .clip(shape)
            .background(if (enabled) trackColor else trackColor.copy(alpha = 0.45f))
            .border(1.dp, borderColor, shape)
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (enabled) thumbColor else thumbColor.copy(alpha = 0.55f)),
        )
    }
}

enum class NoticeTone {
    Info,
    Success,
    Warning,
    Error,
}

@Composable
fun SpectraInlineNotice(
    text: String,
    modifier: Modifier = Modifier,
    tone: NoticeTone = NoticeTone.Info,
    icon: ImageVector? = null,
) {
    val colors = SpectraTheme.colors
    val accents = SpectraTheme.accents
    val accent = when (tone) {
        NoticeTone.Info -> accents.blue
        NoticeTone.Success -> accents.green
        NoticeTone.Warning -> accents.amber
        NoticeTone.Error -> accents.red
    }
    val shape = RoundedCornerShape(14.dp)
    val container = accent.copy(alpha = if (colors.isDark) 0.10f else 0.07f)
    val border = accent.copy(alpha = if (colors.isDark) 0.22f else 0.20f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .border(1.dp, border, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp),
                tint = accent,
            )
            Spacer(Modifier.width(9.dp))
        }
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
