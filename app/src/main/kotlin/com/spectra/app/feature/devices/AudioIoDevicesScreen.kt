package com.spectra.app.feature.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.SpectraUiState
import com.spectra.app.ui.components.EngineStatusPill
import com.spectra.app.ui.components.InputActionButton
import com.spectra.app.ui.components.Reveal
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.ui.format.formatChannelCounts
import com.spectra.app.ui.format.formatSampleRateHz
import com.spectra.app.ui.format.formatSampleRates
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.components.SpectraHairline
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.AudioDevice
import com.spectra.model.AudioDeviceKind
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus

@Composable
fun DevicesRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DevicesScreen(
        state = state,
        onBack = onBack,
        backContentDescription = backContentDescription,
        onRefresh = viewModel::refreshDevices,
        onStartOrRequestInput = onStartOrRequestInput,
        onStopInput = onStopInput,
        onOpenAppSettings = onOpenAppSettings,
    )
}

@Composable
fun DevicesScreen(
    state: SpectraUiState,
    onBack: () -> Unit,
    backContentDescription: String,
    onRefresh: () -> Unit,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SpectraPage(contentMaxWidth = 920.dp, revealItems = false) {
        item(key = "top-bar") {
            SpectraTopAppBar(
                title = stringResource(R.string.devices_title),
                subtitle = stringResource(R.string.devices_subtitle),
                onBack = onBack,
                backContentDescription = backContentDescription,
                actions = {
                    SpectraTextAction(
                        text = stringResource(R.string.action_refresh),
                        onClick = onRefresh,
                    )
                },
            )
        }
        item(key = "stream") {
            Reveal(index = 0) {
                ActiveStreamCard(
                    engine = state.engine,
                    state = state,
                    onStartOrRequestInput = onStartOrRequestInput,
                    onStopInput = onStopInput,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }
        item(key = "inputs-heading") {
            DeviceSectionHeading(
                title = stringResource(R.string.devices_inputs_heading),
                count = state.routes.inputs.size,
            )
        }
        if (state.routes.inputs.isEmpty()) {
            item(key = "inputs-empty") {
                EmptyDeviceCard(text = stringResource(R.string.devices_no_inputs))
            }
        } else {
            itemsIndexed(
                items = state.routes.inputs,
                key = { _, device -> "input-${device.key}" },
            ) { index, device ->
                Reveal(index = index + 1) {
                    AudioDeviceCard(
                        device = device,
                        inUse = state.engine.isRunning && state.engine.deviceId == device.id,
                    )
                }
            }
        }
        item(key = "outputs-heading") {
            DeviceSectionHeading(
                title = stringResource(R.string.devices_outputs_heading),
                count = state.routes.outputs.size,
            )
        }
        if (state.routes.outputs.isEmpty()) {
            item(key = "outputs-empty") {
                EmptyDeviceCard(text = stringResource(R.string.devices_no_outputs))
            }
        } else {
            itemsIndexed(
                items = state.routes.outputs,
                key = { _, device -> "output-${device.key}" },
            ) { index, device ->
                Reveal(index = index + 1) {
                    AudioDeviceCard(device = device, inUse = false)
                }
            }
        }
        item(key = "notes") {
            Reveal(index = 4) { DeviceNotesCard() }
        }
    }
}

@Composable
private fun ActiveStreamCard(
    engine: EngineStatus,
    state: SpectraUiState,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = SpectraTheme.colors
    val accents = SpectraTheme.accents
    val activeDevice = state.routes.activeInput(engine.deviceId)
    val borderColor = when {
        engine.isRunning -> colors.primary.copy(alpha = 0.36f)
        engine.phase == EnginePhase.ERROR -> accents.red.copy(alpha = 0.28f)
        else -> scheme.outlineVariant
    }
    SpectraCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = borderColor,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(
                    text = stringResource(R.string.devices_active_heading),
                    modifier = Modifier.weight(1f),
                )
                EngineStatusPill(engine = engine)
            }
            Spacer(Modifier.height(13.dp))

            when (engine.phase) {
                EnginePhase.RUNNING -> {
                    SectionLabel(text = stringResource(R.string.devices_routed_label))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = activeDevice?.name
                            ?: stringResource(R.string.devices_routed_unknown),
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(14.dp))
                    StreamMetrics(engine = engine)
                }

                EnginePhase.IDLE -> StreamMessage(
                    title = stringResource(R.string.devices_active_idle_title),
                    body = stringResource(R.string.devices_active_idle_body),
                )

                EnginePhase.STARTING -> StreamMessage(
                    title = stringResource(R.string.devices_active_starting_title),
                    body = stringResource(R.string.devices_active_starting_body),
                )

                EnginePhase.UNAVAILABLE -> {
                    StreamMessage(
                        title = stringResource(R.string.engine_unavailable_title),
                        body = stringResource(R.string.devices_active_unavailable_body),
                    )
                    Spacer(Modifier.height(10.dp))
                    SpectraInlineNotice(
                        text = stringResource(R.string.engine_unavailable_body),
                        tone = NoticeTone.Error,
                    )
                }

                EnginePhase.ERROR -> {
                    val generic = stringResource(R.string.engine_error_generic)
                    val detail = engine.errorDetail?.takeIf { it.isNotBlank() }?.let {
                        " " + stringResource(R.string.engine_error_detail_suffix, it)
                    }.orEmpty()
                    StreamMessage(
                        title = stringResource(R.string.devices_active_error_title),
                        body = generic,
                    )
                    Spacer(Modifier.height(10.dp))
                    SpectraInlineNotice(text = generic + detail, tone = NoticeTone.Error)
                }
            }

            if (!state.microphonePermissionGranted && state.microphonePermissionDenied) {
                Spacer(Modifier.height(10.dp))
                SpectraInlineNotice(
                    text = stringResource(R.string.engine_permission_denied),
                    tone = NoticeTone.Warning,
                )
            }

            Spacer(Modifier.height(13.dp))
            InputActionButton(
                engine = engine,
                permissionGranted = state.microphonePermissionGranted,
                permissionDenied = state.microphonePermissionDenied,
                onStartOrRequest = onStartOrRequestInput,
                onStop = onStopInput,
                onOpenAppSettings = onOpenAppSettings,
            )
        }
    }
}

@Composable
private fun StreamMessage(title: String, body: String) {
    Column {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun StreamMetrics(engine: EngineStatus) {
    val scheme = MaterialTheme.colorScheme
    val metrics = listOf(
        stringResource(R.string.devices_metric_rate) to
            formatSampleRateHz(engine.sampleRateHz),
        stringResource(R.string.devices_metric_callback) to
            stringResource(
                R.string.devices_frames_value,
                engine.callbackFrames.takeIf { it > 0 } ?: engine.framesPerBurst,
            ),
        stringResource(R.string.devices_metric_burst) to
            stringResource(R.string.devices_frames_value, engine.framesPerBurst),
        stringResource(R.string.devices_metric_mode) to stringResource(
            if (engine.exclusive) R.string.devices_mode_exclusive else R.string.devices_mode_shared,
        ),
        stringResource(R.string.devices_metric_xruns) to engine.xRuns.toString(),
        stringResource(R.string.devices_metric_restarts) to engine.restarts.toString(),
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 300.dp) 2 else 3
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            metrics.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { (label, value) ->
                        MetricCell(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = SpectraType.overline.copy(fontSize = 9.5.sp, letterSpacing = 0.8.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            style = SpectraType.numberMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DeviceSectionHeading(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(
            text = title,
            modifier = Modifier.weight(1f),
        )
        SpectraBadge(
            text = pluralStringResource(R.plurals.devices_connected_count, count, count),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceVariant,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun AudioDeviceCard(device: AudioDevice, inUse: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val accents = SpectraTheme.accents
    val kindLabel = stringResource(deviceKindLabel(device.kind))
    val connected = stringResource(R.string.devices_status_connected)
    val channels = if (device.channelCounts.isEmpty()) {
        stringResource(R.string.devices_not_reported)
    } else {
        formatChannelCounts(device.channelCounts)
    }
    val sampleRates = if (device.sampleRates.isEmpty()) {
        stringResource(R.string.devices_not_reported)
    } else {
        formatSampleRates(device.sampleRates)
    }
    SpectraCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        borderColor = if (inUse) accents.green.copy(alpha = 0.34f) else scheme.outlineVariant,
    ) {
        Column {
            Text(
                text = device.name,
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpectraBadge(
                    text = "$kindLabel · $connected",
                    tint = scheme.onSurfaceVariant,
                    container = scheme.surfaceVariant,
                    borderColor = scheme.outlineVariant,
                )
                if (inUse) {
                    SpectraBadge(
                        text = stringResource(R.string.devices_in_use),
                        tint = accents.green,
                        container = accents.green.copy(
                            alpha = if (SpectraTheme.colors.isDark) 0.12f else 0.08f,
                        ),
                        borderColor = accents.green.copy(alpha = 0.24f),
                    )
                }
            }
            Spacer(Modifier.height(13.dp))
            SpectraHairline()
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel(text = stringResource(R.string.devices_channels))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = channels,
                        color = scheme.onSurface,
                        style = SpectraType.numberSmall,
                        maxLines = 2,
                    )
                }
                Column(modifier = Modifier.weight(1.35f)) {
                    SectionLabel(text = stringResource(R.string.devices_sample_rates))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sampleRates,
                        color = scheme.onSurface,
                        style = SpectraType.numberSmall,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

private fun deviceKindLabel(kind: AudioDeviceKind): Int = when (kind) {
    AudioDeviceKind.BUILT_IN -> R.string.kind_builtin
    AudioDeviceKind.USB -> R.string.kind_usb
    AudioDeviceKind.BLUETOOTH -> R.string.kind_bluetooth
    AudioDeviceKind.WIRED -> R.string.kind_wired
    AudioDeviceKind.HDMI -> R.string.kind_hdmi
    AudioDeviceKind.TELEPHONY -> R.string.kind_telephony
    AudioDeviceKind.LINE -> R.string.kind_line
    AudioDeviceKind.OTHER -> R.string.kind_other
}

@Composable
private fun EmptyDeviceCard(text: String) {
    SpectraCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DeviceNotesCard() {
    val scheme = MaterialTheme.colorScheme
    SpectraCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column {
            SectionLabel(text = stringResource(R.string.devices_note_heading))
            Spacer(Modifier.height(5.dp))
            Text(
                text = stringResource(R.string.devices_note_body),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            SpectraHairline()
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.devices_route_note),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
