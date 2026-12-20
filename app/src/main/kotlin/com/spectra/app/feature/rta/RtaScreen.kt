package com.spectra.app.feature.rta

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.SpectraUiState
import com.spectra.app.ui.components.InputActionButton
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.ui.format.formatDbFs
import com.spectra.app.ui.format.formatSampleRateHz
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SegmentOption
import com.spectra.designsystem.components.SpectraBadge
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.components.SpectraHairline
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraSegmentedControl
import com.spectra.designsystem.components.SpectraSwitch
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.components.StatusDot
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.RTA_FFT_SIZES
import com.spectra.model.RtaAveraging
import com.spectra.model.RtaBandResolution
import com.spectra.model.RtaSettings
import com.spectra.model.RtaSpectrum
import com.spectra.model.RtaView
import com.spectra.model.RtaWeighting
import kotlin.math.roundToInt

/**
 * Phase 2 Real-Time Analyzer route. It owns only presentation state (freeze snapshot, cursor,
 * display range); analysis settings persist through the existing preference store and are applied
 * to the running native FFT graph without reopening the input stream.
 */
@Composable
fun RtaRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val liveFrame by viewModel.rtaSpectrum.collectAsStateWithLifecycle()
    val settings = preferences.rta

    LaunchedEffect(settings) { viewModel.configureRta(settings) }

    var frozen by remember { mutableStateOf(false) }
    var frozenFrame by remember { mutableStateOf<RtaSpectrum?>(null) }
    var cursorFrequency by rememberSaveable { mutableStateOf<Float?>(null) }
    var rangeDb by rememberSaveable { mutableIntStateOf(90) }

    val displayFrame = if (frozen) frozenFrame else liveFrame
    val showChart = displayFrame != null && (frozen || uiState.engine.isRunning)
    val toggleFreeze: () -> Unit = {
        if (frozen) {
            frozen = false
            frozenFrame = null
        } else if (liveFrame != null) {
            frozenFrame = liveFrame
            frozen = true
        }
    }
    val update: ((RtaSettings) -> RtaSettings) -> Unit = { transform ->
        viewModel.updateRtaSettings(transform)
    }

    BoxWithConstraints {
            val chartHeight = if (maxWidth >= 600.dp) 320.dp else 272.dp
            SpectraPage(contentMaxWidth = 1000.dp) {
            item(key = "top-bar") {
                SpectraTopAppBar(
                    title = stringResource(R.string.module_rta_title),
                    onBack = onBack,
                    backContentDescription = backContentDescription,
                )
            }
            item(key = "graph") {
                RtaGraphCard(
                    uiState = uiState,
                    displayFrame = if (showChart) displayFrame else null,
                    view = settings.view,
                    weighting = displayFrame?.weighting ?: settings.weighting,
                    frozen = frozen,
                    rangeDb = rangeDb,
                    chartHeight = chartHeight,
                    cursorFrequency = cursorFrequency,
                    onCursorFrequency = { cursorFrequency = it },
                    onToggleFreeze = toggleFreeze,
                    onStartOrRequestInput = onStartOrRequestInput,
                    onStopInput = onStopInput,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
            item(key = "analysis-label") {
                SectionLabel(text = stringResource(R.string.rta_controls_heading))
            }
            item(key = "view-controls") {
                RtaViewControls(
                    view = settings.view,
                    rangeDb = rangeDb,
                    onView = { newView -> update { it.copy(view = newView) } },
                    onRange = { rangeDb = it },
                )
            }
            item(key = "analysis-controls") {
                RtaAnalysisControls(
                    settings = settings,
                    engineRunning = uiState.engine.isRunning,
                    onWeighting = { value -> update { it.copy(weighting = value) } },
                    onAveraging = { value -> update { it.copy(averaging = value) } },
                    onFftSize = { value -> update { it.copy(fftSize = value) } },
                    onBands = { value -> update { it.copy(bands = value) } },
                    onPeakHold = { value -> update { it.copy(peakHold = value) } },
                    onResetPeakHold = { viewModel.resetRtaPeakHold() },
                )
            }
        }
        }
}

@Composable
private fun RtaGraphCard(
    uiState: SpectraUiState,
    displayFrame: RtaSpectrum?,
    view: RtaView,
    weighting: RtaWeighting,
    frozen: Boolean,
    rangeDb: Int,
    chartHeight: Dp,
    cursorFrequency: Float?,
    onCursorFrequency: (Float?) -> Unit,
    onToggleFreeze: () -> Unit,
    onStartOrRequestInput: () -> Unit,
    onStopInput: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val engine = uiState.engine
    val chartIsShown = displayFrame != null
    val peak = displayFrame?.let { RtaMath.peak(it, view) }
    val cursor = displayFrame?.let { frame ->
        cursorFrequency?.let { RtaMath.cursorAt(frame, view, it) }
    }
    val bandFraction = displayFrame?.bandFraction ?: RTA_DEFAULT_FRACTION
    val graphTitle = when {
        view == RtaView.BANDS && weighting == RtaWeighting.Z ->
            stringResource(R.string.rta_graph_title_bands, bandFractionLabel(bandFraction))
        view == RtaView.BANDS ->
            stringResource(
                R.string.rta_graph_title_bands_weighted,
                weighting.name,
                bandFractionLabel(bandFraction),
            )
        weighting == RtaWeighting.Z -> stringResource(R.string.rta_graph_title_fft)
        else -> stringResource(R.string.rta_graph_title_fft_weighted, weighting.name)
    }

    val placeholder = when {
        engine.phase == EnginePhase.UNAVAILABLE -> Pair(
            stringResource(R.string.engine_unavailable_title),
            stringResource(R.string.engine_unavailable_body),
        )
        engine.phase == EnginePhase.ERROR -> Pair(
            stringResource(R.string.engine_error_title),
            stringResource(R.string.engine_error_generic),
        )
        !uiState.microphonePermissionGranted && uiState.microphonePermissionDenied -> Pair(
            stringResource(R.string.rta_off_title),
            stringResource(R.string.engine_permission_denied),
        )
        engine.phase == EnginePhase.STARTING -> Pair(
            stringResource(R.string.engine_starting_title),
            stringResource(R.string.engine_starting_body),
        )
        engine.isRunning -> Pair(
            stringResource(R.string.rta_waiting_title),
            stringResource(R.string.rta_waiting_body),
        )
        else -> Pair(
            stringResource(R.string.rta_off_title),
            stringResource(R.string.rta_off_body),
        )
    }

    val graphDescription = buildString {
        append(
            stringResource(
                when {
                    frozen -> R.string.rta_graph_description_frozen
                    view == RtaView.BANDS -> R.string.rta_graph_description_bands
                    else -> R.string.rta_graph_description_spectrum
                },
            ),
        )
        peak?.let {
            append(" · ")
            append(stringResource(R.string.rta_peak_label).lowercase())
            append(" ")
            append(RtaMath.formatFrequencyHz(it.frequencyHz))
            append(" ")
            append(formatDbFs(it.levelDb))
            append(" dBFS")
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionLabel(text = stringResource(R.string.rta_graph_heading))
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = graphTitle,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (frozen) {
                    Spacer(Modifier.width(8.dp))
                    RtaFrozenPill()
                }
            }
            Spacer(Modifier.height(11.dp))
            if (chartIsShown && displayFrame != null) {
                RtaChart(
                    frame = displayFrame,
                    view = view,
                    rangeDb = rangeDb,
                    cursorFrequencyHz = cursorFrequency,
                    onCursorFrequency = { onCursorFrequency(it) },
                    contentDescription = graphDescription,
                    height = chartHeight,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = rtaMetaText(displayFrame, view),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (engine.isRunning || engine.phase == EnginePhase.STARTING) {
                        SpectraTextAction(
                            text = stringResource(R.string.action_stop_input),
                            onClick = onStopInput,
                        )
                    }
                    SpectraTextAction(
                        text = stringResource(
                            if (frozen) R.string.rta_action_resume else R.string.rta_action_freeze,
                        ),
                        onClick = onToggleFreeze,
                        enabled = frozen || engine.isRunning,
                    )
                }
                Spacer(Modifier.height(2.dp))
                SpectraHairline()
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(text = stringResource(R.string.rta_peak_label))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = peak?.let { pointLabel(it) } ?: stringResource(R.string.value_unavailable),
                            color = scheme.onSurface,
                            style = SpectraType.numberSmall,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel(text = stringResource(R.string.rta_cursor_label))
                            if (cursor != null) {
                                Spacer(Modifier.width(4.dp))
                                SpectraTextAction(
                                    text = stringResource(R.string.rta_action_clear_cursor),
                                    onClick = { onCursorFrequency(null) },
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = cursor?.let { pointLabel(it) }
                                ?: stringResource(R.string.rta_cursor_empty),
                            color = if (cursor != null) scheme.onSurface else scheme.onSurfaceVariant,
                            style = if (cursor != null) SpectraType.numberSmall else MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (frozen && !engine.isRunning) {
                    Spacer(Modifier.height(12.dp))
                    SpectraInlineNotice(
                        text = stringResource(R.string.rta_frozen_input_stopped),
                    )
                }
            } else {
                RtaMessagePanel(
                    height = chartHeight,
                    title = placeholder.first,
                    body = placeholder.second,
                )
                Spacer(Modifier.height(12.dp))
                InputActionButton(
                    engine = engine,
                    permissionGranted = uiState.microphonePermissionGranted,
                    permissionDenied = uiState.microphonePermissionDenied,
                    onStartOrRequest = onStartOrRequestInput,
                    onStop = onStopInput,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
    }
}

@Composable
private fun RtaFrozenPill() {
    val tone = SpectraTheme.accents.amber
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(tone.copy(alpha = if (SpectraTheme.colors.isDark) 0.10f else 0.07f))
            .border(1.dp, tone.copy(alpha = 0.22f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color = tone, pulsing = false)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.rta_status_frozen),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

/** Engine pill is local to RTA so the freeze state can sit in the same header slot. */
@Composable
private fun RtaEngineStatusPill(engine: com.spectra.model.EngineStatus) {
    val accents = SpectraTheme.accents
    if (engine.phase == EnginePhase.RUNNING || engine.phase == EnginePhase.IDLE) return
    val (labelRes, tone) = when (engine.phase) {
        EnginePhase.STARTING -> R.string.status_connecting to accents.amber
        EnginePhase.ERROR -> R.string.status_check_input to accents.red
        EnginePhase.UNAVAILABLE -> R.string.status_unavailable to accents.red
        else -> return
    }
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(tone.copy(alpha = if (SpectraTheme.colors.isDark) 0.10f else 0.07f))
            .border(1.dp, tone.copy(alpha = 0.22f), shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color = tone, pulsing = engine.isRunning)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(labelRes),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

@Composable
private fun RtaMessagePanel(height: Dp, title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().height(height).padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            modifier = Modifier.widthIn(max = 330.dp),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RtaViewControls(
    view: RtaView,
    rangeDb: Int,
    onView: (RtaView) -> Unit,
    onRange: (Int) -> Unit,
) {
    val viewOptions = listOf(
        SegmentOption(RtaView.BANDS, stringResource(R.string.rta_display_bands)),
        SegmentOption(RtaView.SPECTRUM, stringResource(R.string.rta_display_fft)),
    )
    val rangeOptions = listOf(
        SegmentOption(60, stringResource(R.string.rta_scale_60)),
        SegmentOption(90, stringResource(R.string.rta_scale_90)),
        SegmentOption(120, stringResource(R.string.rta_scale_120)),
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RtaControlBlock(label = stringResource(R.string.rta_display_label)) {
            SpectraSegmentedControl(
                options = viewOptions,
                selected = view,
                onSelected = onView,
            )
        }
        RtaControlBlock(label = stringResource(R.string.rta_scale_label)) {
            SpectraSegmentedControl(
                options = rangeOptions,
                selected = rangeDb,
                onSelected = onRange,
            )
        }
    }
}

@Composable
private fun RtaAnalysisControls(
    settings: RtaSettings,
    engineRunning: Boolean,
    onWeighting: (RtaWeighting) -> Unit,
    onAveraging: (RtaAveraging) -> Unit,
    onFftSize: (Int) -> Unit,
    onBands: (RtaBandResolution) -> Unit,
    onPeakHold: (Boolean) -> Unit,
    onResetPeakHold: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val weightingOptions = listOf(
        SegmentOption(RtaWeighting.Z, "Z"),
        SegmentOption(RtaWeighting.A, "A"),
        SegmentOption(RtaWeighting.C, "C"),
    )
    val averagingOptions = listOf(
        SegmentOption(RtaAveraging.OFF, stringResource(R.string.rta_averaging_off)),
        SegmentOption(RtaAveraging.HALF_SECOND, stringResource(R.string.rta_averaging_half)),
        SegmentOption(RtaAveraging.TWO_SECONDS, stringResource(R.string.rta_averaging_two)),
    )
    val fftOptions = listOf(
        SegmentOption(2048, stringResource(R.string.rta_fft_2k)),
        SegmentOption(4096, stringResource(R.string.rta_fft_4k)),
        SegmentOption(8192, stringResource(R.string.rta_fft_8k)),
        SegmentOption(16384, stringResource(R.string.rta_fft_16k)),
    )
    val bandOptions = listOf(
        SegmentOption(RtaBandResolution.ONE, stringResource(R.string.rta_band_1_1)),
        SegmentOption(RtaBandResolution.THIRD, stringResource(R.string.rta_band_1_3)),
        SegmentOption(RtaBandResolution.SIXTH, stringResource(R.string.rta_band_1_6)),
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
            RtaControlBlock(label = stringResource(R.string.rta_weighting_label)) {
                SpectraSegmentedControl(
                    options = weightingOptions,
                    selected = settings.weighting,
                    onSelected = onWeighting,
                )
            }
            RtaControlBlock(label = stringResource(R.string.rta_fft_label)) {
                SpectraSegmentedControl(
                    options = fftOptions,
                    selected = settings.fftSize,
                    onSelected = onFftSize,
                )
            }
            RtaControlBlock(label = stringResource(R.string.rta_averaging_label)) {
                SpectraSegmentedControl(
                    options = averagingOptions,
                    selected = settings.averaging,
                    onSelected = onAveraging,
                )
            }
            RtaControlBlock(label = stringResource(R.string.rta_bands_label)) {
                SpectraSegmentedControl(
                    options = bandOptions,
                    selected = settings.bands,
                    onSelected = onBands,
                    enabled = settings.view == RtaView.BANDS,
                )
            }
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(text = stringResource(R.string.rta_peak_hold_label))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                if (settings.peakHold) R.string.rta_peak_hold_on
                                else R.string.rta_peak_hold_off,
                            ),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SpectraTextAction(
                        text = stringResource(R.string.rta_reset_peak),
                        onClick = onResetPeakHold,
                        enabled = settings.peakHold && engineRunning,
                    )
                    Spacer(Modifier.width(4.dp))
                    SpectraSwitch(
                        checked = settings.peakHold,
                        onCheckedChange = onPeakHold,
                    )
                }
            }
    }
}

@Composable
private fun RtaControlBlock(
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
private fun rtaMetaText(frame: RtaSpectrum, view: RtaView): String {
    val rate = formatSampleRateHz(frame.sampleRateHz)
    val fft = RtaMath.fftLabel(frame.fftSize)
    return if (view == RtaView.BANDS) {
        stringResource(
            R.string.rta_meta_bands,
            rate,
            fft,
            bandFractionLabel(frame.bandFraction),
        )
    } else {
        stringResource(
            R.string.rta_meta_fft,
            rate,
            fft,
            RtaMath.formatBinSpacingHz(frame.binSpacingHz),
        )
    }
}

private fun pointLabel(point: RtaPoint): String =
    "${RtaMath.formatFrequencyHz(point.frequencyHz)}\n${formatDbFs(point.levelDb)} dBFS"

private fun bandFractionLabel(fraction: Int): String = when (fraction) {
    1 -> "1/1"
    3 -> "1/3"
    6 -> "1/6"
    else -> "1/$fraction"
}

private const val RTA_DEFAULT_FRACTION = 3
