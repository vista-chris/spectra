package com.spectra.designsystem.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spectra.designsystem.theme.SpectraTheme

/** One choice in a [SpectraFormSelector]. [detail] is quiet supporting text for that option. */
@Immutable
data class FormSelectOption<T>(
    val value: T,
    val label: String,
    val detail: String? = null,
)

/**
 * Filled form-style select field. It replaces radio-row lists: the field shows the selected value,
 * opens a dropdown of labelled choices, and exposes selection/description semantics for tests and
 * accessibility. [enabled] = false keeps the value readable while preventing route changes.
 */
@Composable
fun <T> SpectraFormSelector(
    label: String,
    selectedLabel: String,
    options: List<FormSelectOption<T>>,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    helper: String? = null,
    testTag: String? = null,
    optionTestTag: ((T) -> String?)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val description = "$label: $selectedLabel"
    Column(modifier = modifier) {
        SectionLabel(text = label)
        Spacer(Modifier.height(6.dp))
        Box {
            val rowModifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surfaceVariant.copy(alpha = if (enabled) 0.62f else 0.32f))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { expanded = true },
                )
                .semantics {
                    contentDescription = description
                    stateDescription = selectedLabel
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 13.dp, vertical = 10.dp)
            Row(
                modifier = rowModifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedLabel,
                    modifier = Modifier.weight(1f),
                    color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.58f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                val chevronColor = if (enabled) scheme.onSurfaceVariant else scheme.onSurface.copy(alpha = 0.38f)
                androidx.compose.foundation.Canvas(Modifier.size(10.dp)) {
                    val stroke = size.width * 0.16f
                    drawLine(
                        color = chevronColor,
                        start = Offset(size.width * 0.12f, size.height * 0.34f),
                        end = Offset(size.width * 0.50f, size.height * 0.72f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = chevronColor,
                        start = Offset(size.width * 0.50f, size.height * 0.72f),
                        end = Offset(size.width * 0.88f, size.height * 0.34f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(scheme.surface),
            ) {
                options.forEach { option ->
                    val tag = optionTestTag?.invoke(option.value)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = option.label,
                                    color = scheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!option.detail.isNullOrBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = option.detail,
                                        color = scheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelected(option.value)
                        },
                        enabled = enabled,
                        modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
                    )
                }
            }
        }
        if (!helper.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = helper,
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
