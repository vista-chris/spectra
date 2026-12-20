package com.spectra.app.feature.spl

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.SpectraUiState
import com.spectra.app.ui.components.EngineStatusPill
import com.spectra.app.ui.components.InputActionButton
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.ui.format.formatDbFs
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SegmentOption
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraButtonStyle
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.components.SpectraHairline
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraSegmentedControl
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.EngineStatus
import com.spectra.model.SplCalibration
import com.spectra.model.SplReading
import com.spectra.model.SplRun
import com.spectra.model.SplSettings
import com.spectra.model.SplTimeWeighting
import com.spectra.model.SplWeighting

/**
 * Phase 3 SPL route. The native detector runs in relative dBFS for Z/A/C; this route applies an
 * explicit persisted calibration offset only when a valid reference exists. There is no fake dB
 * SPL: an uncalibrated or below-floor value is shown as an em dash.
 */
@Composable
fun SplRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val reading by viewModel.splReading.collectAsStateWithLifecycle()
    val settings = preferences.spl
    val calibration = preferences.splCalibration
    val runs = preferences.splRuns

    var showCalibrationDialog by rememberSaveable { mutableStateOf(false) }
    val liveReading = reading?.takeIf { uiState.engine.isRunning }
    val liveZFastDbFs = liveReading?.levelsFor(SplWeighting.Z)?.fastDbFs
    val floorDbFs = liveReading?.floorDbFs ?: -120f

    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "spl-top-bar") {
            SpectraTopAppBar(
                title = stringResource(R.string.module_spl_title),
                onBack = onBack,
                backContentDescription = backContentDescription,
            )
        }
        item(key = "spl-hero") {
            SplHeroCard(
                engine = uiState.engine,
                liveReading = liveReading,
                settings = settings,
                calibration = calibration,
                permissionGranted = uiState.microphonePermissionGranted,
                permissionDenied = uiState.microphonePermissionDenied,
                onStartOrRequestInput = onStartOrRequestInput,
                onStopInput = onStopInput,
                onOpenAppSettings = onOpenAppSettings,
                onReset = { viewModel.resetSplMeasurement() },
                onSaveRun = { viewModel.saveSplRun() },
            )
        }
        item(key = "spl-calibration") {
            SplCalibrationCard(
                calibration = calibration,
                liveReading = liveReading,
                engineRunning = uiState.engine.isRunning,
                onCalibrate = { showCalibrationDialog = true },
                onClearCalibration = { viewModel.clearSplCalibration() },
            )
        }
        item(key = "spl-controls-label") {
            SectionLabel(text = stringResource(R.string.spl_controls_heading))
        }
        item(key = "spl-controls") {
            SplControlsCard(
                settings = settings,
                weightingFit = liveReading?.weightingFit,
                onWeighting = { value ->
                    viewModel.updateSplSettings { it.copy(weighting = value) }
                },
                onTimeWeighting = { value ->
                    viewModel.updateSplSettings { it.copy(timeWeighting = value) }
                },
            )
        }
        item(key = "spl-history") {
            SplHistorySection(
                runs = runs,
                onClearHistory = { viewModel.clearSplRuns() },
            )
        }
    }

    if (showCalibrationDialog) {
        SplCalibrationDialog(
            calibration = calibration,
            measuredZFastDbFs = if (uiState.engine.isRunning) liveZFastDbFs else null,
            floorDbFs = floorDbFs,
            onDismiss = { showCalibrationDialog = false },
            onSave = { calibratorLevel, note ->
                if (viewModel.saveSplCalibration(calibratorLevel, note)) {
                    showCalibrationDialog = false
                    true
                } else {
                    false
                }
            },
        )
    }
}

@Composable
private fun SplHeroCard(
    engine: EngineStatus,
    liveReading: SplReading?,
    settings: SplSettings,
    calibration: SplCalibration?,
    permissionGranted: Boolean,
    permissionDenied: Boolean,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onReset: () -> Unit,
    onSaveRun: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accents = SpectraTheme.accents
    val hasCalibration = calibration?.isValid == true
    val levels = liveReading?.levelsFor(settings.weighting)
    val floor = liveReading?.floorDbFs ?: -120f
    val rawCurrent = when (settings.timeWeighting) {
        SplTimeWeighting.FAST -> levels?.fastDbFs
        SplTimeWeighting.SLOW -> levels?.slowDbFs
    }
    val rawMax = when (settings.timeWeighting) {
        SplTimeWeighting.FAST -> levels?.fastMaxDbFs
        SplTimeWeighting.SLOW -> levels?.slowMaxDbFs
    }
    val rawMin = when (settings.timeWeighting) {
        SplTimeWeighting.FAST -> levels?.fastMinDbFs
        SplTimeWeighting.SLOW -> levels?.slowMinDbFs
    }
    val currentSpl = rawCurrent?.let { SplMath.splDb(it, floor, calibration) }
    val maxSpl = rawMax?.let { SplMath.splDb(it, floor, calibration) }
    val minSpl = rawMin?.let { SplMath.splDb(it, floor, calibration) }
    val peakSpl = levels?.peakDbFs?.let { SplMath.splDb(it, floor, calibration) }
    val leqSpl = levels?.leqDbFs?.let { SplMath.splDb(it, floor, calibration) }
    val weightingLabel = settings.weighting.name
    val timeLabel = stringResource(
        when (settings.timeWeighting) {
            SplTimeWeighting.FAST -> R.string.spl_time_fast
            SplTimeWeighting.SLOW -> R.string.spl_time_slow
        },
    )
    val modeLabel = stringResource(
        if (hasCalibration) R.string.spl_mode_calibrated else R.string.spl_uncalibrated_mode,
        weightingLabel,
        timeLabel,
    )
    val canSaveRun = hasCalibration &&
        liveReading != null &&
        levels != null &&
        liveReading.elapsedMillis > 0L &&
        levels.peakDbFs > floor + 0.05f
    val unit = if (hasCalibration) stringResource(R.string.spl_unit_db_spl) else null

    Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel(text = stringResource(R.string.spl_hero_eyebrow))
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = modeLabel,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpectraBadge(
                    text = stringResource(
                        if (hasCalibration) R.string.spl_calibrated_badge
                        else R.string.spl_uncalibrated_badge,
                    ),
                    tint = if (hasCalibration) accents.green else accents.amber,
                    container = (if (hasCalibration) accents.green else accents.amber)
                        .copy(alpha = if (SpectraTheme.colors.isDark) 0.12f else 0.08f),
                    borderColor = (if (hasCalibration) accents.green else accents.amber)
                        .copy(alpha = 0.22f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = currentSpl?.let { SplMath.formatLevel(it) }
                        ?: stringResource(R.string.value_unavailable),
                    color = if (currentSpl != null) scheme.onSurface else scheme.onSurfaceVariant,
                    style = SpectraType.numberHero,
                )
                if (unit != null) {
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = unit,
                        modifier = Modifier.padding(bottom = 5.dp),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }

            val showIdleState = !engine.isRunning && engine.phase != EnginePhase.STARTING
            when {
                engine.phase == EnginePhase.STARTING -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.spl_starting_title),
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.spl_starting_body),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    InputActionButton(
                        engine = engine,
                        permissionGranted = permissionGranted,
                        permissionDenied = permissionDenied,
                        onStartOrRequest = onStartOrRequestInput,
                        onStop = onStopInput,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }
                showIdleState -> {
                    Spacer(Modifier.height(8.dp))
                    val (title, body) = when {
                        engine.phase == EnginePhase.UNAVAILABLE ->
                            stringResource(R.string.engine_unavailable_title) to
                                stringResource(R.string.engine_unavailable_body)
                        engine.phase == EnginePhase.ERROR ->
                            stringResource(R.string.engine_error_title) to
                                stringResource(R.string.engine_error_generic)
                        !permissionGranted && permissionDenied ->
                            stringResource(R.string.spl_off_title) to
                                stringResource(R.string.engine_permission_denied)
                        else -> stringResource(R.string.spl_off_title) to
                            stringResource(R.string.spl_off_body)
                    }
                    Text(text = title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(3.dp))
                    Text(text = body, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    InputActionButton(
                        engine = engine,
                        permissionGranted = permissionGranted,
                        permissionDenied = permissionDenied,
                        onStartOrRequest = onStartOrRequestInput,
                        onStop = onStopInput,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }
                liveReading == null -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.spl_waiting_title),
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.spl_waiting_body),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                hasCalibration && currentSpl == null -> {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.spl_below_floor),
                        color = accents.amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (engine.isRunning) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpectraTextAction(
                        text = stringResource(R.string.spl_reset),
                        onClick = onReset,
                        enabled = liveReading != null,
                    )
                    SpectraTextAction(
                        text = stringResource(R.string.spl_save_run),
                        onClick = onSaveRun,
                        enabled = canSaveRun,
                    )
                    SpectraTextAction(
                        text = stringResource(R.string.action_stop_input),
                        onClick = onStopInput,
                    )
                }
            }

            if (levels != null && liveReading != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.spl_metric_elapsed).uppercase(),
                        color = scheme.onSurfaceVariant,
                        style = SpectraType.overline,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = SplMath.formatElapsed(liveReading.elapsedMillis),
                        color = scheme.onSurface,
                        style = SpectraType.numberMedium,
                    )
                }
                Spacer(Modifier.height(2.dp))
                SpectraHairline()
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SplMetricCell(
                        label = stringResource(R.string.spl_metric_max),
                        value = maxSpl?.let { SplMath.formatLevel(it) }
                            ?: stringResource(R.string.value_unavailable),
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                    SplMetricCell(
                        label = stringResource(R.string.spl_metric_min),
                        value = minSpl?.let { SplMath.formatLevel(it) }
                            ?: stringResource(R.string.value_unavailable),
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SplMetricCell(
                        label = stringResource(R.string.spl_metric_peak),
                        value = peakSpl?.let { SplMath.formatLevel(it) }
                            ?: stringResource(R.string.value_unavailable),
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                    SplMetricCell(
                        label = stringResource(R.string.spl_metric_leq),
                        value = leqSpl?.let { SplMath.formatLevel(it) }
                            ?: stringResource(R.string.value_unavailable),
                        unit = unit,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
    }
}

@Composable
private fun SplMetricCell(
    label: String,
    value: String,
    unit: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        SectionLabel(text = label)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = scheme.onSurface,
                style = SpectraType.numberMedium,
            )
            if (unit != null) {
                Spacer(Modifier.width(5.dp))
                Text(
                    text = unit,
                    modifier = Modifier.padding(bottom = 2.dp),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
            }
        }
    }
}

@Composable
private fun SplCalibrationCard(
    calibration: SplCalibration?,
    liveReading: SplReading?,
    engineRunning: Boolean,
    onCalibrate: () -> Unit,
    onClearCalibration: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accents = SpectraTheme.accents
    val active = calibration?.takeIf { it.isValid }
    val live = engineRunning && liveReading != null
    val zFast = liveReading?.levelsFor(SplWeighting.Z)?.fastDbFs
    val floor = liveReading?.floorDbFs ?: -120f
    val referenceUsable = live &&
        zFast != null &&
        zFast >= SplCalibration.MIN_MEASURED_DBFS &&
        zFast > floor + 0.05f

    Column(modifier = Modifier.fillMaxWidth()) {
            SectionLabel(text = stringResource(R.string.spl_calibration_heading))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (active != null) R.string.spl_calibration_active_title
                    else R.string.spl_calibration_required_title,
                ),
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            if (active != null) {
                Text(
                    text = stringResource(
                        R.string.spl_calibration_reference_line,
                        SplMath.formatLevel(active.calibratorLevelDbSpl),
                        formatDbFs(active.measuredLevelDbFs),
                    ),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.spl_calibration_offset_label).uppercase(),
                        color = scheme.onSurfaceVariant,
                        style = SpectraType.overline,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.spl_calibration_offset_value,
                            formatDbFs(active.offsetDb),
                        ),
                        color = accents.green,
                        style = SpectraType.numberMedium,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.spl_calibration_set_at,
                        SplMath.formatTimestamp(active.calibratedAtEpochMillis),
                    ),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (active.note.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.spl_calibration_note, active.note),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.spl_calibration_required_body),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            SpectraHairline()
            Spacer(Modifier.height(11.dp))
            SectionLabel(text = stringResource(R.string.spl_calibration_live_reference))
            Spacer(Modifier.height(4.dp))
            if (zFast != null && liveReading != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatDbFs(zFast),
                        color = if (referenceUsable) scheme.onSurface else accents.amber,
                        style = SpectraType.numberLarge,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.engine_dbfs_unit),
                        modifier = Modifier.padding(bottom = 3.dp),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!referenceUsable) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(
                            R.string.spl_calibration_floor_warning,
                            formatDbFs(SplCalibration.MIN_MEASURED_DBFS),
                        ),
                        color = accents.amber,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.spl_calibration_need_live),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(11.dp))
            if (active != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpectraButton(
                        text = stringResource(R.string.spl_edit_calibration),
                        onClick = onCalibrate,
                        style = SpectraButtonStyle.Secondary,
                        enabled = referenceUsable,
                    )
                    Spacer(Modifier.weight(1f))
                    SpectraTextAction(
                        text = stringResource(R.string.spl_clear_calibration),
                        onClick = onClearCalibration,
                    )
                }
            } else {
                SpectraButton(
                    text = stringResource(R.string.spl_calibrate),
                    onClick = onCalibrate,
                    enabled = referenceUsable,
                )
            }
    }
}

@Composable
private fun SplControlsCard(
    settings: SplSettings,
    weightingFit: Boolean?,
    onWeighting: (SplWeighting) -> Unit,
    onTimeWeighting: (SplTimeWeighting) -> Unit,
) {
    val weightingOptions = listOf(
        SegmentOption(SplWeighting.Z, "Z"),
        SegmentOption(SplWeighting.A, "A"),
        SegmentOption(SplWeighting.C, "C"),
    )
    val timeOptions = listOf(
        SegmentOption(SplTimeWeighting.FAST, stringResource(R.string.spl_time_fast)),
        SegmentOption(SplTimeWeighting.SLOW, stringResource(R.string.spl_time_slow)),
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SplControlBlock(label = stringResource(R.string.spl_weighting_label)) {
            SpectraSegmentedControl(
                options = weightingOptions,
                selected = settings.weighting,
                onSelected = onWeighting,
            )
        }
        SplControlBlock(label = stringResource(R.string.spl_time_weighting_label)) {
            SpectraSegmentedControl(
                options = timeOptions,
                selected = settings.timeWeighting,
                onSelected = onTimeWeighting,
            )
        }
        if (weightingFit == false) {
            SpectraInlineNotice(
                text = stringResource(R.string.spl_weighting_fallback_note),
                tone = NoticeTone.Warning,
            )
        }
    }
}

@Composable
private fun SplControlBlock(
    label: String,
    content: @Composable () -> Unit,
) {
    Column {
        SectionLabel(text = label)
        Spacer(Modifier.height(7.dp))
        content()
    }
}

@Composable
private fun SplHistorySection(
    runs: List<SplRun>,
    onClearHistory: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(
                text = stringResource(R.string.spl_history_heading),
                modifier = Modifier.weight(1f),
            )
            if (runs.isNotEmpty()) {
                SpectraTextAction(
                    text = stringResource(R.string.spl_history_clear),
                    onClick = onClearHistory,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            if (runs.isEmpty()) {
                Text(
                    text = stringResource(R.string.spl_history_empty),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    runs.forEachIndexed { index, run ->
                        SplRunRow(run)
                        if (index != runs.lastIndex) SpectraHairline()
                    }
                }
        }
    }
}
}

@Composable
private fun SplRunRow(run: SplRun) {
    val scheme = MaterialTheme.colorScheme
    val peakLabel = stringResource(R.string.spl_metric_peak)
    val maxLabel = stringResource(R.string.spl_metric_max)
    Column {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = "${SplMath.leqLabel(run.weighting)} · " +
                    "${SplMath.formatLevel(run.leqDbSpl)} dB SPL",
                modifier = Modifier.weight(1f),
                color = scheme.onSurface,
                style = SpectraType.numberMedium,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = SplMath.formatTimestamp(run.timestampMillis),
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = "$peakLabel ${SplMath.formatLevel(run.peakDbSpl)} · " +
                "$maxLabel ${SplMath.formatLevel(run.maxLevelDbSpl)} dB SPL",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(2.dp))
        val timeLabel = stringResource(
            when (run.timeWeighting) {
                SplTimeWeighting.FAST -> R.string.spl_time_fast
                SplTimeWeighting.SLOW -> R.string.spl_time_slow
            },
        )
        Text(
            text = "${run.weighting.name}-weighted · $timeLabel · " +
                SplMath.formatElapsed(run.durationMillis),
            color = scheme.onSurfaceVariant,
            style = SpectraType.meta,
        )
    }
}

@Composable
private fun SplCalibrationDialog(
    calibration: SplCalibration?,
    measuredZFastDbFs: Float?,
    floorDbFs: Float,
    onDismiss: () -> Unit,
    onSave: (Float, String) -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val accents = SpectraTheme.accents
    val initialCalibrator = calibration?.calibratorLevelDbSpl?.let { SplMath.formatLevel(it) } ?: "94.0"
    var calibratorText by rememberSaveable { mutableStateOf(initialCalibrator) }
    var noteText by rememberSaveable { mutableStateOf(calibration?.note ?: "") }
    var saveFailed by remember { mutableStateOf(false) }
    val calibrator = calibratorText.trim().replace(',', '.').toFloatOrNull()
    val calibratorValid = calibrator != null && calibrator.isFinite() &&
        calibrator in SplCalibration.MIN_CALIBRATOR_DB..SplCalibration.MAX_CALIBRATOR_DB
    val showCalibratorError = calibratorText.isNotBlank() && !calibratorValid
    val measured = measuredZFastDbFs?.takeIf { it.isFinite() }
    val measuredUsable = measured != null &&
        measured >= SplCalibration.MIN_MEASURED_DBFS &&
        measured > floorDbFs + 0.05f
    val canSave = calibratorValid && measuredUsable

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surface,
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                ) {
                    Text(
                        text = stringResource(R.string.spl_dialog_title),
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = stringResource(R.string.spl_dialog_intro),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(14.dp))
                    SectionLabel(text = stringResource(R.string.spl_dialog_measured_label))
                    Spacer(Modifier.height(4.dp))
                    if (measured != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = formatDbFs(measured),
                                color = if (measuredUsable) scheme.onSurface else accents.amber,
                                style = SpectraType.numberLarge,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.engine_dbfs_unit),
                                modifier = Modifier.padding(bottom = 3.dp),
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (!measuredUsable) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.spl_dialog_floor_error),
                                color = accents.amber,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.spl_dialog_measuring),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = calibratorText,
                        onValueChange = {
                            calibratorText = it.take(8)
                            saveFailed = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.spl_dialog_cal_level_label)) },
                        singleLine = true,
                        isError = showCalibratorError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        supportingText = {
                            if (showCalibratorError) {
                                Text(stringResource(R.string.spl_dialog_cal_level_error))
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it.take(SplCalibration.MAX_NOTE_LENGTH) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.spl_dialog_note_label)) },
                        placeholder = { Text(stringResource(R.string.spl_dialog_note_placeholder)) },
                        singleLine = true,
                    )
                    if (saveFailed) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.spl_dialog_failed),
                            color = accents.red,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        SpectraTextAction(
                            text = stringResource(R.string.spl_dialog_cancel),
                            onClick = onDismiss,
                        )
                        Spacer(Modifier.width(8.dp))
                        SpectraButton(
                            text = stringResource(R.string.spl_dialog_save),
                            onClick = {
                                val level = calibrator
                                if (level == null || !canSave || !onSave(level, noteText)) {
                                    saveFailed = true
                                }
                            },
                            enabled = canSave,
                        )
                    }
                }
            }
        }
    }
}
