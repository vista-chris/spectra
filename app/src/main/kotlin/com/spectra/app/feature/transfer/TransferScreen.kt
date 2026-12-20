package com.spectra.app.feature.transfer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.SpectraUiState
import com.spectra.app.feature.rta.RtaMath
import com.spectra.app.feature.sessions.SessionPickerDialog
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.SpectraPage
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SegmentOption
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraButtonStyle
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraSegmentedControl
import com.spectra.designsystem.components.SpectraSwitch
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.theme.JetBrainsMonoFontFamily
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.TransferAveraging
import com.spectra.model.TransferSettings
import com.spectra.model.TransferSpectrum
import com.spectra.model.TransferTrace
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun TransferRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val spectrum by viewModel.transferSpectrum.collectAsStateWithLifecycle()
    val traces by viewModel.transferTraces.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val settings = preferences.transfer.normalized
    var selectedHz by rememberSaveable { mutableStateOf(1_000f) }
    var pendingSave by remember { mutableStateOf<TransferSpectrum?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { viewModel.startTransferCapture() }
    DisposableEffect(viewModel) {
        onDispose { viewModel.restoreMonoAfterTransfer() }
    }

    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "transfer-top-bar") {
            SpectraTopAppBar(
                title = stringResource(R.string.module_transfer_title),
                onBack = onBack,
                backContentDescription = backContentDescription,
            )
        }
        item(key = "transfer-deck") {
            TransferDeck(
                uiState = uiState,
                settings = settings,
                spectrum = spectrum,
                traces = traces,
                selectedHz = selectedHz,
                onSelectHz = { selectedHz = it },
                onRetry = viewModel::startTransferCapture,
                onUpdateSettings = viewModel::updateTransferSettings,
                onResetAverage = viewModel::resetTransferAverage,
                onCaptureTrace = viewModel::captureTransferTrace,
                onClearTraces = viewModel::clearTransferTraces,
                onRequestSave = { pendingSave = it },
            )
        }
        item(key = "transfer-footer") {
            Column {
                Text(
                    text = stringResource(R.string.transfer_footer),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                PhaseProgress(
                    currentPhase = 7,
                    totalPhases = 8,
                    contentDescription = stringResource(
                        R.string.phase_progress_content_description,
                        7,
                        8,
                    ),
                )
            }
        }
    }

    if (pendingSave != null) {
        val spectrumToSave = pendingSave
        SessionPickerDialog(
            sessions = sessions,
            onDismiss = { pendingSave = null },
            onPick = { sessionId ->
                pendingSave = null
                if (spectrumToSave != null) {
                    scope.launch {
                        viewModel.saveTransferTrace(sessionId, spectrumToSave, traceTitle())
                    }
                }
            },
            onCreate = { name ->
                pendingSave = null
                if (spectrumToSave != null) {
                    scope.launch {
                        val id = viewModel.createSession(name)
                        viewModel.saveTransferTrace(id, spectrumToSave, traceTitle())
                    }
                }
            },
        )
    }
}

@Composable
private fun TransferDeck(
    uiState: SpectraUiState,
    settings: TransferSettings,
    spectrum: TransferSpectrum?,
    traces: List<TransferTrace>,
    selectedHz: Float,
    onSelectHz: (Float) -> Unit,
    onRetry: () -> Unit,
    onUpdateSettings: (((TransferSettings) -> TransferSettings) -> Unit),
    onResetAverage: () -> Unit,
    onCaptureTrace: () -> Unit,
    onClearTraces: () -> Unit,
    onRequestSave: (TransferSpectrum) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val engine = uiState.engine
    val stereoReady = engine.isRunning && engine.channelCount >= 2
    val live = if (stereoReady) spectrum else null
    val captured = traces.lastOrNull()?.spectrum

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            SectionLabel(text = stringResource(R.string.transfer_overline))
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(
                    if (stereoReady) R.string.transfer_live_title else R.string.transfer_waiting_title,
                ),
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
        }

        if (!stereoReady) {
            SpectraInlineNotice(
                text = when {
                    !uiState.microphonePermissionGranted -> stringResource(R.string.transfer_permission_body)
                    engine.phase == EnginePhase.STARTING -> stringResource(R.string.transfer_starting_body)
                    engine.phase == EnginePhase.ERROR ->
                        stringResource(R.string.transfer_engine_error_body) +
                            (engine.errorDetail?.let { "\n$it" } ?: "")
                    engine.isRunning && engine.channelCount < 2 ->
                        stringResource(R.string.transfer_mono_body, engine.channelCount)
                    engine.phase == EnginePhase.UNAVAILABLE ->
                        engine.errorDetail ?: stringResource(R.string.transfer_engine_error_body)
                    else -> stringResource(R.string.transfer_idle_body)
                },
                tone = NoticeTone.Warning,
            )
            SpectraButton(
                text = stringResource(R.string.transfer_retry),
                onClick = onRetry,
                style = SpectraButtonStyle.Secondary,
            )
        } else if (live == null) {
            SpectraInlineNotice(
                text = stringResource(R.string.transfer_starting_body),
                tone = NoticeTone.Warning,
            )
        } else {
            Text(
                text = stringResource(
                    R.string.transfer_stream_hint,
                    live.sampleRateHz / 1_000f,
                    fftLabel(live.fftSize),
                ),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            val suspiciousDuplicate = looksLikeMonoDuplication(live)
            TransferSummary(live = live, suspiciousDuplicate = suspiciousDuplicate)
            if (suspiciousDuplicate) {
                SpectraInlineNotice(
                    text = stringResource(R.string.transfer_identical_channels_body),
                    tone = NoticeTone.Warning,
                )
            }
            if (captured != null) {
                Text(
                    text = stringResource(R.string.transfer_captured_legend),
                    color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                    style = SpectraType.meta,
                )
            }
            TransferGraph(
                live = live,
                captured = captured,
                selectedHz = selectedHz,
                onSelectHz = onSelectHz,
                modifier = Modifier.fillMaxWidth(),
            )
            TransferReadout(live = live, selectedHz = selectedHz)
        }

        SectionLabel(text = stringResource(R.string.transfer_fft_label))
        SpectraSegmentedControl(
            options = fftOptions(),
            selected = settings.fftSize,
            onSelected = { fftSize -> onUpdateSettings { it.copy(fftSize = fftSize) } },
        )

        SectionLabel(text = stringResource(R.string.transfer_averaging_label))
        SpectraSegmentedControl(
            options = listOf(
                SegmentOption(TransferAveraging.FAST, stringResource(R.string.transfer_averaging_fast)),
                SegmentOption(TransferAveraging.SLOW, stringResource(R.string.transfer_averaging_slow)),
            ),
            selected = settings.averaging,
            onSelected = { averaging -> onUpdateSettings { it.copy(averaging = averaging) } },
        )
        Text(
            text = stringResource(R.string.transfer_averaging_hint),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.transfer_align_label),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.transfer_align_hint),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(10.dp))
            SpectraSwitch(
                checked = settings.alignmentEnabled,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(alignmentEnabled = enabled) }
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpectraButton(
                text = stringResource(R.string.transfer_reset_average),
                onClick = onResetAverage,
                style = SpectraButtonStyle.Secondary,
                enabled = stereoReady,
                modifier = Modifier.weight(1f),
            )
            SpectraButton(
                text = stringResource(R.string.transfer_capture_trace),
                onClick = onCaptureTrace,
                enabled = live != null,
                modifier = Modifier.weight(1f),
            )
        }

        SectionLabel(text = stringResource(R.string.transfer_traces_label))
        if (traces.isEmpty()) {
            Text(
                text = stringResource(R.string.transfer_no_traces),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val newest = traces.last()
            Text(
                text = stringResource(
                    R.string.transfer_traces_summary,
                    traces.size,
                    formatDelay(newest.spectrum.delayMs),
                    newest.spectrum.delaySamples,
                ),
                color = scheme.onSurface,
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                SpectraTextAction(
                    text = stringResource(R.string.transfer_clear_traces),
                    onClick = onClearTraces,
                )
            }
            SpectraButton(
                text = stringResource(R.string.transfer_save_to_session),
                onClick = { onRequestSave(newest.spectrum) },
                style = SpectraButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun traceTitle(): String =
    "Transfer H1 · " + SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())

@Composable
private fun fftOptions(): List<SegmentOption<Int>> = listOf(
    SegmentOption(2048, stringResource(R.string.transfer_fft_2k)),
    SegmentOption(4096, stringResource(R.string.transfer_fft_4k)),
    SegmentOption(8192, stringResource(R.string.transfer_fft_8k)),
    SegmentOption(16384, stringResource(R.string.transfer_fft_16k)),
)

private fun fftLabel(fftSize: Int): String = when (fftSize) {
    2048 -> "2K"
    4096 -> "4K"
    8192 -> "8K"
    16384 -> "16K"
    else -> "${fftSize / 1024}K"
}

private fun formatDelay(delayMs: Float): String {
    val formatted = String.format(Locale.US, "%+.3f", delayMs).replace('-', '−')
    return formatted
}

private fun formatPhase(deg: Float): String =
    String.format(Locale.US, "%+.1f", deg).replace('-', '−')

private fun formatMagnitude(db: Float): String =
    String.format(Locale.US, "%+.2f", db).replace('-', '−')

private fun usableFraction(spectrum: TransferSpectrum): Float {
    if (spectrum.binCount == 0) return 0f
    var total = 0
    var usable = 0
    for (index in 0 until spectrum.binCount) {
        val frequency = spectrum.frequencyAt(index)
        if (frequency < 20f || frequency > minOf(20000f, spectrum.sampleRateHz * 0.49f)) continue
        total++
        if (spectrum.coherence[index] >= 0.75f) usable++
    }
    return if (total == 0) 0f else usable.toFloat() / total
}

/**
 * A built-in stereo capture can simply duplicate one mono microphone into both channels. That is
 * not independent dual-channel data. Exact unity gain, unit coherence and zero delay everywhere
 * is not proof of duplication, but it is a strong warning that the user must verify the channels.
 */
private fun looksLikeMonoDuplication(spectrum: TransferSpectrum): Boolean {
    if (spectrum.binCount == 0 || spectrum.delaySamples != 0 || spectrum.delayConfidence < 0.995f) {
        return false
    }
    var checked = 0
    var identicallyMatched = 0
    for (index in 0 until spectrum.binCount) {
        val hz = spectrum.frequencyAt(index)
        if (hz < 20f || hz > minOf(20_000f, spectrum.sampleRateHz * 0.49f)) continue
        checked++
        if (abs(spectrum.magnitudeDb[index]) <= 0.05f && spectrum.coherence[index] >= 0.995f) {
            identicallyMatched++
        }
    }
    return checked >= 32 && identicallyMatched >= checked * 0.95f
}

@Composable
private fun TransferSummary(live: TransferSpectrum, suspiciousDuplicate: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fraction = usableFraction(live)
    val qualityColor = when {
        suspiciousDuplicate -> SpectraTheme.accents.amber
        fraction >= 0.55f -> SpectraTheme.accents.green
        fraction >= 0.25f -> SpectraTheme.accents.amber
        else -> scheme.onSurfaceVariant
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(text = stringResource(R.string.transfer_delay_label))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.transfer_delay_value, formatDelay(live.delayMs)),
                color = scheme.onSurface,
                style = SpectraType.numberHero.copy(fontSize = 30.sp, lineHeight = 34.sp),
                maxLines = 1,
            )
            Text(
                text = stringResource(
                    R.string.transfer_delay_support,
                    live.delaySamples,
                    (live.delayConfidence.coerceIn(0f, 1f) * 100f).toInt(),
                ),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = if (live.alignmentEnabled) {
                    stringResource(R.string.transfer_delay_aligned, live.delaySamples)
                } else {
                    stringResource(R.string.transfer_delay_positive)
                },
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(text = stringResource(R.string.transfer_coherence_label))
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    suspiciousDuplicate -> stringResource(R.string.transfer_quality_duplicate)
                    fraction >= 0.55f -> stringResource(R.string.transfer_quality_usable)
                    fraction >= 0.25f -> stringResource(R.string.transfer_quality_caution)
                    else -> stringResource(R.string.transfer_quality_unreliable)
                },
                color = qualityColor,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(
                    R.string.transfer_coherence_summary,
                    (fraction * 100f).toInt(),
                ),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TransferReadout(live: TransferSpectrum, selectedHz: Float) {
    val readout = live.readoutNear(selectedHz) ?: return
    val scheme = MaterialTheme.colorScheme
    val unreliable = readout.coherence < 0.5f
    Text(
        text = if (unreliable) {
            stringResource(R.string.transfer_readout_unreliable, RtaMath.formatFrequencyHz(readout.frequencyHz))
        } else {
            stringResource(
                R.string.transfer_readout,
                RtaMath.formatFrequencyHz(readout.frequencyHz),
                formatMagnitude(readout.magnitudeDb),
                formatPhase(readout.phaseDeg),
                readout.coherence,
            )
        },
        color = if (unreliable) scheme.onSurfaceVariant else scheme.onSurface,
        style = SpectraType.meta,
    )
}

@Composable
private fun TransferGraph(
    live: TransferSpectrum,
    captured: TransferSpectrum?,
    selectedHz: Float,
    onSelectHz: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val violet = SpectraTheme.accents.violet
    val amber = SpectraTheme.accents.amber
    val green = SpectraTheme.accents.green
    val grey = scheme.onSurfaceVariant
    val axisColor = scheme.onSurfaceVariant
    val gridColor = scheme.outlineVariant
    val textMeasurer = rememberTextMeasurer()
    val description = stringResource(R.string.transfer_graph_description)
    val axisStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 9.sp,
        color = axisColor.copy(alpha = 0.85f),
    )

    val gesture = Modifier
        .pointerInput(Unit) {
            detectTapGestures { position ->
                val left = 46.dp.toPx()
                val right = size.width - 14.dp.toPx()
                val fraction = ((position.x - left) / (right - left)).coerceIn(0f, 1f)
                onSelectHz(20f * 1_000f.pow(fraction))
            }
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
                change.consume()
                val left = 46.dp.toPx()
                val right = size.width - 14.dp.toPx()
                val fraction = ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
                onSelectHz(20f * 1_000f.pow(fraction))
            }
        }

    Canvas(
        modifier = modifier
            .height(410.dp)
            .testTag("transfer-graph")
            .semantics { contentDescription = description }
            .then(gesture),
    ) {
        val left = 46.dp.toPx()
        val right = size.width - 14.dp.toPx()
        val magTop = 6.dp.toPx()
        val magHeight = 128.dp.toPx()
        val phaseTop = magTop + magHeight + 30.dp.toPx()
        val phaseHeight = 100.dp.toPx()
        val coherenceTop = phaseTop + phaseHeight + 30.dp.toPx()
        val coherenceHeight = 62.dp.toPx()

        fun xForFrequency(hz: Float): Float {
            val fraction = (ln(hz.coerceIn(20f, 20_000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)
            return left + fraction * (right - left)
        }

        fun yForMagnitude(db: Float): Float =
            magTop + ((20f - db.coerceIn(-60f, 20f)) / 80f) * magHeight

        fun yForPhase(deg: Float): Float =
            phaseTop + ((180f - deg.coerceIn(-180f, 180f)) / 360f) * phaseHeight

        fun yForCoherence(value: Float): Float =
            coherenceTop + (1f - value.coerceIn(0f, 1f)) * coherenceHeight

        fun xForBin(spacing: Float, index: Int): Float = xForFrequency((index + 1) * spacing)

        fun drawAxisText(text: String, x: Float, y: Float, alignRight: Boolean = false) {
            val measured = textMeasurer.measure(text, axisStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = text,
                topLeft = Offset(
                    if (alignRight) x - measured.size.width else x,
                    y - measured.size.height / 2f,
                ),
                style = axisStyle,
            )
        }

        for (hz in listOf(20f, 100f, 1_000f, 10_000f, 20_000f)) {
            val x = xForFrequency(hz)
            drawLine(
                color = gridColor.copy(alpha = 0.28f),
                start = Offset(x, magTop),
                end = Offset(x, coherenceTop + coherenceHeight),
                strokeWidth = 1.dp.toPx(),
            )
            val label = when (hz) {
                20f -> "20"
                100f -> "100"
                1_000f -> "1k"
                10_000f -> "10k"
                else -> "20k"
            }
            val measured = textMeasurer.measure(label, axisStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = label,
                topLeft = Offset(
                    (x - measured.size.width / 2f).coerceIn(left, right - measured.size.width),
                    coherenceTop + coherenceHeight + 6.dp.toPx(),
                ),
                style = axisStyle,
            )
        }

        listOf(20f, 0f, -20f, -40f, -60f).forEach { db ->
            val y = yForMagnitude(db)
            drawLine(
                color = gridColor.copy(alpha = 0.30f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            drawAxisText(if (db == 0f) "0" else "${db.toInt()}", left - 6.dp.toPx(), y, alignRight = true)
        }
        listOf(180f, 0f, -180f).forEach { degree ->
            val y = yForPhase(degree)
            drawLine(
                color = gridColor.copy(alpha = 0.30f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            drawAxisText(
                if (degree == 0f) "0°" else "${degree.toInt()}°".replace('-', '−'),
                left - 6.dp.toPx(),
                y,
                alignRight = true,
            )
        }
        listOf(1f, 0.5f, 0f).forEach { value ->
            val y = yForCoherence(value)
            drawLine(
                color = gridColor.copy(alpha = 0.30f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            drawAxisText(
                if (value == 1f) "1" else if (value == 0.5f) ".5" else "0",
                left - 6.dp.toPx(),
                y,
                alignRight = true,
            )
        }
        drawLine(
            color = amber.copy(alpha = 0.42f),
            start = Offset(left, yForCoherence(0.5f)),
            end = Offset(right, yForCoherence(0.5f)),
            strokeWidth = 1.dp.toPx(),
        )

        val step = (live.binCount / 900).coerceAtLeast(1)
        fun qualityColor(value: Float): Color = when {
            value >= 0.75f -> violet
            value >= 0.5f -> amber
            else -> grey.copy(alpha = 0.55f)
        }
        fun coherenceColor(value: Float): Color = when {
            value >= 0.75f -> green
            value >= 0.5f -> amber
            else -> grey.copy(alpha = 0.55f)
        }

        var previousX = Float.NaN
        var previousMag = Float.NaN
        var previousPhase = Float.NaN
        var previousPhaseDeg = Float.NaN
        var previousCoherence = Float.NaN
        var previousQuality = -1
        var index = 0
        while (index < live.binCount) {
            val hz = live.frequencyAt(index)
            if (hz < 20f || hz > 20_000f) {
                index += step
                continue
            }
            val x = xForBin(live.binSpacingHz, index)
            val quality = when {
                live.coherence[index] >= 0.75f -> 2
                live.coherence[index] >= 0.5f -> 1
                else -> 0
            }
            val magnitude = live.magnitudeDb[index]
            val phase = live.phaseDeg[index]
            val coherence = live.coherence[index]
            if (magnitude.isFinite() && phase.isFinite() && coherence.isFinite()) {
                val yMag = yForMagnitude(magnitude)
                val yPhase = yForPhase(phase)
                val yCoherence = yForCoherence(coherence)
                if (!previousX.isNaN() && previousQuality == quality) {
                    drawLine(
                        color = qualityColor(coherence),
                        start = Offset(previousX, previousMag),
                        end = Offset(x, yMag),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    if (abs(phase - previousPhaseDeg) <= 180f) {
                        drawLine(
                            color = qualityColor(coherence),
                            start = Offset(previousX, previousPhase),
                            end = Offset(x, yPhase),
                            strokeWidth = 1.4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    drawLine(
                        color = coherenceColor(coherence),
                        start = Offset(previousX, previousCoherence),
                        end = Offset(x, yCoherence),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                previousX = x
                previousMag = yMag
                previousPhase = yPhase
                previousPhaseDeg = phase
                previousCoherence = yCoherence
                previousQuality = quality
            }
            index += step
        }

        if (captured != null && captured.binCount > 0) {
            val capturedStep = (captured.binCount / 500).coerceAtLeast(1)
            var priorX = Float.NaN
            var priorMag = Float.NaN
            var priorPhase = Float.NaN
            var priorPhaseDeg = Float.NaN
            var capturedIndex = 0
            while (capturedIndex < captured.binCount) {
                val hz = captured.frequencyAt(capturedIndex)
                if (hz in 20f..20_000f) {
                    val x = xForBin(captured.binSpacingHz, capturedIndex)
                    val magnitude = captured.magnitudeDb[capturedIndex]
                    val phase = captured.phaseDeg[capturedIndex]
                    if (magnitude.isFinite() && phase.isFinite()) {
                        val yMag = yForMagnitude(magnitude)
                        val yPhase = yForPhase(phase)
                        if (!priorX.isNaN()) {
                            val color = scheme.onSurface.copy(alpha = 0.34f)
                            drawLine(color, Offset(priorX, priorMag), Offset(x, yMag), 1.dp.toPx(), cap = StrokeCap.Round)
                            if (abs(phase - priorPhaseDeg) <= 180f) {
                                drawLine(color, Offset(priorX, priorPhase), Offset(x, yPhase), 1.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                        priorX = x
                        priorMag = yMag
                        priorPhase = yPhase
                        priorPhaseDeg = phase
                    }
                }
                capturedIndex += capturedStep
            }
        }

        val selectedX = xForFrequency(selectedHz)
        drawLine(
            color = scheme.onSurface.copy(alpha = 0.42f),
            start = Offset(selectedX, magTop),
            end = Offset(selectedX, coherenceTop + coherenceHeight),
            strokeWidth = 1.dp.toPx(),
        )

        drawAxisText("MAGNITUDE dB", left, magTop - 2.dp.toPx(), alignRight = false)
        drawAxisText("PHASE", left, phaseTop - 14.dp.toPx())
        drawAxisText("COHERENCE", left, coherenceTop - 14.dp.toPx())
    }
}
