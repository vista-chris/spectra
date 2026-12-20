package com.spectra.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.BuildConfig
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.ui.components.EngineStatusPill
import com.spectra.app.ui.components.Reveal
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.ui.components.SpectraPageHeader
import com.spectra.app.ui.format.formatCount
import com.spectra.app.ui.format.formatChannelCounts
import com.spectra.app.ui.format.formatSampleRateHz
import com.spectra.app.ui.format.formatSampleRates
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SegmentOption
import com.spectra.designsystem.components.FormSelectOption
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SpectraFormSelector
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraSegmentedControl
import com.spectra.designsystem.components.SpectraSwitch
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus
import com.spectra.model.AudioDevice
import com.spectra.model.AudioDeviceKind
import com.spectra.model.AudioRouteSnapshot
import com.spectra.model.MicrophoneSelection
import com.spectra.model.ThemeMode
import com.spectra.model.UserPreferences

@Composable
fun SettingsRoute(
    viewModel: MainViewModel,
    onOpenDevices: () -> Unit,
    onHaptic: () -> Unit,
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val generatorStatus by viewModel.generatorStatus.collectAsStateWithLifecycle()
    SettingsScreen(
        preferences = preferences,
        engine = state.engine,
        routes = state.routes,
        generatorActive = generatorStatus.isActive,
        reducedMotion = SpectraTheme.motion.reduceMotion,
        onThemeModeChange = viewModel::setThemeMode,
        onHapticsEnabledChange = viewModel::setHapticsEnabled,
        onMicrophoneDeviceSelected = viewModel::setMicrophoneDeviceId,
        onGeneratorOutputDeviceSelected = { deviceId ->
            viewModel.updateGeneratorSettings { it.copy(outputDeviceId = deviceId) }
        },
        onOpenDevices = onOpenDevices,
        onHaptic = onHaptic,
    )
}

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    engine: EngineStatus,
    routes: AudioRouteSnapshot,
    generatorActive: Boolean,
    reducedMotion: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onMicrophoneDeviceSelected: (Int?) -> Unit,
    onGeneratorOutputDeviceSelected: (Int?) -> Unit,
    onOpenDevices: () -> Unit,
    onHaptic: () -> Unit,
) {
    SpectraPage(revealItems = false) {
        item(key = "header") {
            SpectraPageHeader(
                overline = stringResource(R.string.settings_overline),
                title = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
            )
        }
        item(key = "appearance") {
            Reveal(index = 0) {
                SettingsSection(label = stringResource(R.string.settings_appearance_heading)) {
                    AppearanceCard(
                        themeMode = preferences.themeMode,
                        onThemeModeChange = { mode ->
                            if (mode != preferences.themeMode) {
                                onHaptic()
                                onThemeModeChange(mode)
                            }
                        },
                    )
                }
            }
        }
        item(key = "interaction") {
            Reveal(index = 1) {
                SettingsSection(label = stringResource(R.string.settings_interaction_heading)) {
                    InteractionCard(
                        hapticsEnabled = preferences.hapticsEnabled,
                        reducedMotion = reducedMotion,
                        onHapticsEnabledChange = { enabled ->
                            onHaptic()
                            onHapticsEnabledChange(enabled)
                        },
                    )
                }
            }
        }
        item(key = "audio") {
            Reveal(index = 2) {
                SettingsSection(label = stringResource(R.string.settings_audio_heading)) {
                    AudioSettingsCard(
                        engine = engine,
                        onOpenDevices = onOpenDevices,
                    )
                }
            }
        }
        item(key = "microphone") {
            Reveal(index = 3) {
                SettingsSection(label = stringResource(R.string.settings_microphone_heading)) {
                    MicrophoneSettingsCard(
                        preferences = preferences,
                        routes = routes,
                        onMicrophoneDeviceSelected = onMicrophoneDeviceSelected,
                    )
                }
            }
        }
        item(key = "generator-output") {
            Reveal(index = 4) {
                SettingsSection(label = stringResource(R.string.settings_generator_output_heading)) {
                    GeneratorOutputSettingsCard(
                        preferences = preferences,
                        routes = routes,
                        generatorActive = generatorActive,
                        onGeneratorOutputDeviceSelected = onGeneratorOutputDeviceSelected,
                    )
                }
            }
        }
        item(key = "about") {
            Reveal(index = 5) {
                SettingsSection(label = stringResource(R.string.settings_about_heading)) {
                    AboutCard(engine = engine)
                }
            }
        }
        item(key = "footer") {
            Text(
                text = stringResource(R.string.settings_footer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                style = SpectraType.meta,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SettingsSection(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
    ) {
        SectionLabel(text = label)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val options = listOf(
        SegmentOption(
            value = ThemeMode.DARK,
            label = stringResource(R.string.settings_theme_dark),
        ),
        SegmentOption(
            value = ThemeMode.LIGHT,
            label = stringResource(R.string.settings_theme_light),
        ),
        SegmentOption(
            value = ThemeMode.SYSTEM,
            label = stringResource(R.string.settings_theme_system),
        ),
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_theme_title),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(12.dp))
        SpectraSegmentedControl(
            options = options,
            selected = themeMode,
            onSelected = onThemeModeChange,
        )
        Spacer(Modifier.height(11.dp))
        Text(
            text = stringResource(R.string.settings_theme_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun InteractionCard(
    hapticsEnabled: Boolean,
    reducedMotion: Boolean,
    onHapticsEnabledChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_haptics_title),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.settings_haptics_body),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(14.dp))
            SpectraSwitch(
                checked = hapticsEnabled,
                onCheckedChange = onHapticsEnabledChange,
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_motion_title),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(
                        if (reducedMotion) {
                            R.string.settings_motion_on_body
                        } else {
                            R.string.settings_motion_off_body
                        },
                    ),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(12.dp))
            SpectraBadge(
                text = stringResource(
                    if (reducedMotion) R.string.settings_motion_on else R.string.settings_motion_off,
                ),
                tint = if (reducedMotion) scheme.primary else scheme.onSurfaceVariant,
                container = scheme.surfaceVariant,
                borderColor = scheme.outlineVariant,
            )
        }
    }
}

@Composable
private fun AudioSettingsCard(
    engine: EngineStatus,
    onOpenDevices: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val monitorSummary = when (engine.phase) {
        EnginePhase.RUNNING -> stringResource(
            R.string.settings_monitor_live,
            formatSampleRateHz(engine.sampleRateHz),
            "${engine.channelCount} ch",
        )
        EnginePhase.STARTING -> stringResource(R.string.tools_input_starting)
        EnginePhase.ERROR -> stringResource(R.string.tools_input_error)
        else -> stringResource(R.string.settings_monitor_idle)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_monitor_title),
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = monitorSummary,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SpectraTextAction(
                text = stringResource(R.string.action_audio_io),
                onClick = onOpenDevices,
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.settings_calibration_title),
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(5.dp))
        SpectraBadge(
            text = stringResource(R.string.settings_calibration_badge),
            tint = SpectraTheme.accents.amber,
            container = SpectraTheme.accents.amber.copy(
                alpha = if (SpectraTheme.colors.isDark) 0.12f else 0.08f,
            ),
            borderColor = SpectraTheme.accents.amber.copy(alpha = 0.22f),
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = stringResource(R.string.settings_calibration_body),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun MicrophoneSettingsCard(
    preferences: UserPreferences,
    routes: AudioRouteSnapshot,
    onMicrophoneDeviceSelected: (Int?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Keep the microphone form focused on real capture endpoints; Android also lists telephony
    // and generic routed sources that are not useful manual mic choices.
    val inputs = routes.inputs.filter {
        it.isBuiltInMicrophone || it.kind == AudioDeviceKind.USB ||
            it.kind == AudioDeviceKind.WIRED || it.kind == AudioDeviceKind.BLUETOOTH ||
            it.kind == AudioDeviceKind.LINE
    }
    val preferredId = preferences.microphoneDeviceId
    val selectedDevice = preferredId?.let { id -> inputs.firstOrNull { it.id == id } }
    val autoId = MicrophoneSelection.automaticDeviceId(inputs)
    val autoDevice = inputs.firstOrNull { it.id == autoId }
    val autoLabel = if (autoDevice != null) {
        stringResource(R.string.settings_microphone_auto, autoDevice.name)
    } else {
        stringResource(R.string.settings_microphone_auto_default)
    }
    val options = buildList {
        add(FormSelectOption<Int?>(null, autoLabel, null))
        inputs.forEach { device ->
            add(FormSelectOption<Int?>(device.id, device.name, audioDeviceDetail(device)))
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_microphone_title),
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = stringResource(R.string.settings_microphone_body),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(14.dp))
        if (preferredId != null && selectedDevice == null) {
            SpectraInlineNotice(
                text = stringResource(R.string.settings_microphone_missing),
                tone = NoticeTone.Warning,
            )
            Spacer(Modifier.height(9.dp))
        }
        SpectraFormSelector(
            label = stringResource(R.string.settings_microphone_selector_label),
            selectedLabel = selectedDevice?.name ?: autoLabel,
            options = options,
            onSelected = onMicrophoneDeviceSelected,
            helper = stringResource(R.string.settings_microphone_helper) + "\n" +
                stringResource(R.string.settings_microphone_reconnect),
            testTag = "settings-microphone-selector",
            optionTestTag = { id -> "settings-microphone-option-${id ?: "auto"}" },
        )
    }
}

@Composable
private fun GeneratorOutputSettingsCard(
    preferences: UserPreferences,
    routes: AudioRouteSnapshot,
    generatorActive: Boolean,
    onGeneratorOutputDeviceSelected: (Int?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val selectedId = preferences.generator.outputDeviceId
    val selectedDevice = selectedId?.let { id -> routes.outputs.firstOrNull { it.id == id } }
    val selectedLabel = when {
        selectedId == null -> stringResource(R.string.settings_generator_output_system_default)
        selectedDevice != null -> selectedDevice.name
        else -> stringResource(R.string.generator_route_unknown_device, selectedId)
    }
    val options = buildList {
        add(
            FormSelectOption<Int?>(
                value = null,
                label = stringResource(R.string.settings_generator_output_system_default),
                detail = stringResource(R.string.settings_generator_output_system_default_detail),
            ),
        )
        routes.outputs.forEach { device ->
            add(FormSelectOption<Int?>(device.id, device.name, audioDeviceDetail(device)))
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_generator_output_title),
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(12.dp))
        if (selectedId != null && selectedDevice == null) {
            SpectraInlineNotice(
                text = stringResource(R.string.settings_generator_output_missing),
                tone = NoticeTone.Warning,
            )
            Spacer(Modifier.height(9.dp))
        }
        SpectraFormSelector(
            label = stringResource(R.string.settings_generator_output_label),
            selectedLabel = selectedLabel,
            options = options,
            onSelected = onGeneratorOutputDeviceSelected,
            enabled = !generatorActive,
            helper = if (generatorActive) {
                stringResource(R.string.settings_generator_output_locked)
            } else {
                stringResource(R.string.settings_generator_output_helper)
            },
            testTag = "settings-generator-output-selector",
            optionTestTag = { id ->
                "settings-generator-output-option-${id ?: "system"}"
            },
        )
        if (routes.outputs.isEmpty()) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = stringResource(R.string.settings_generator_output_none),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun audioDeviceDetail(device: AudioDevice): String = listOf(
    deviceKindLabel(device.kind),
    formatChannelCounts(device.channelCounts),
    formatSampleRates(device.sampleRates),
).joinToString(" · ")

private fun deviceKindLabel(kind: AudioDeviceKind): String = when (kind) {
    AudioDeviceKind.BUILT_IN -> "Built-in"
    AudioDeviceKind.USB -> "USB"
    AudioDeviceKind.BLUETOOTH -> "Bluetooth"
    AudioDeviceKind.WIRED -> "Wired"
    AudioDeviceKind.HDMI -> "HDMI"
    AudioDeviceKind.TELEPHONY -> "Telephony"
    AudioDeviceKind.LINE -> "Line"
    AudioDeviceKind.OTHER -> "Other"
}

@Composable
private fun AboutCard(engine: EngineStatus) {
    val scheme = MaterialTheme.colorScheme
    val live = engine.isRunning
    Column(modifier = Modifier.fillMaxWidth()) {
        InfoRow(label = stringResource(R.string.settings_version), value = BuildConfig.VERSION_NAME)
        InfoRow(label = stringResource(R.string.settings_engine_core), value = engine.engineVersion)
        InfoRow(
            label = stringResource(R.string.settings_oboe),
            value = engine.oboeVersion.takeUnless { it == "unknown" } ?: "—",
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.settings_session_state),
                modifier = Modifier.weight(1f),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            EngineStatusPill(engine = engine)
        }
        Spacer(Modifier.height(6.dp))
        InfoRow(
            label = stringResource(R.string.settings_frames),
            value = if (live) formatCount(engine.framesCaptured) else "—",
        )
        InfoRow(
            label = stringResource(R.string.settings_xruns),
            value = if (live) engine.xRuns.toString() else "—",
        )
        InfoRow(
            label = stringResource(R.string.settings_restarts),
            value = if (live) engine.restarts.toString() else "—",
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = scheme.onSurface,
            style = SpectraType.numberSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
