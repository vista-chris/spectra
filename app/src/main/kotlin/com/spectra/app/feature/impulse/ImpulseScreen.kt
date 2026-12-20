package com.spectra.app.feature.impulse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.feature.sessions.SessionPickerDialog
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraButtonStyle
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.theme.JetBrainsMonoFontFamily
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.TransferSpectrum
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImpulseRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val spectrum by viewModel.transferSpectrum.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    var result by remember { mutableStateOf<ImpulseResult?>(null) }
    var previousResult by remember { mutableStateOf<ImpulseResult?>(null) }
    var pendingSave by remember { mutableStateOf<ImpulseResult?>(null) }
    var computing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { viewModel.startTransferCapture() }
    DisposableEffect(viewModel) {
        onDispose { viewModel.restoreMonoAfterTransfer() }
    }

    val capture: () -> Unit = {
        val live = spectrum
        if (live != null && !computing) {
            scope.launch {
                computing = true
                val captured = withContext(Dispatchers.Default) {
                    runCatching { ImpulseMath.capture(live) }.getOrNull()
                }
                if (captured != null) {
                    previousResult = result
                    result = captured
                }
                computing = false
            }
        }
    }

    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "impulse-top-bar") {
            SpectraTopAppBar(
                title = stringResource(R.string.module_impulse_title),
                onBack = onBack,
                backContentDescription = backContentDescription,
            )
        }
        item(key = "impulse-deck") {
            ImpulseDeck(
                uiState = uiState,
                live = spectrum,
                result = result,
                previous = previousResult,
                computing = computing,
                onCapture = capture,
                onClear = {
                    result = null
                    previousResult = null
                },
                onRetry = viewModel::startTransferCapture,
                onRequestSave = { pendingSave = it },
            )
        }
        item(key = "impulse-footer") {
            Column {
                Text(
                    text = stringResource(R.string.impulse_footer),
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
        val resultToSave = pendingSave
        SessionPickerDialog(
            sessions = sessions,
            onDismiss = { pendingSave = null },
            onPick = { sessionId ->
                pendingSave = null
                if (resultToSave != null) {
                    scope.launch {
                        viewModel.saveImpulseTrace(sessionId, resultToSave, impulseTitle())
                    }
                }
            },
            onCreate = { name ->
                pendingSave = null
                if (resultToSave != null) {
                    scope.launch {
                        val id = viewModel.createSession(name)
                        viewModel.saveImpulseTrace(id, resultToSave, impulseTitle())
                    }
                }
            },
        )
    }
}

@Composable
private fun ImpulseDeck(
    uiState: SpectraUiState,
    live: TransferSpectrum?,
    result: ImpulseResult?,
    previous: ImpulseResult?,
    computing: Boolean,
    onCapture: () -> Unit,
    onClear: () -> Unit,
    onRetry: () -> Unit,
    onRequestSave: (ImpulseResult) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val engine = uiState.engine
    val stereoReady = engine.isRunning && engine.channelCount >= 2

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            SectionLabel(text = stringResource(R.string.impulse_overline))
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(
                    when {
                        !stereoReady -> R.string.impulse_waiting_title
                        result != null -> R.string.impulse_result_title
                        else -> R.string.impulse_ready_title
                    },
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
                    else -> stringResource(R.string.transfer_idle_body)
                },
                tone = NoticeTone.Warning,
            )
            SpectraButton(
                text = stringResource(R.string.transfer_retry),
                onClick = onRetry,
                style = SpectraButtonStyle.Secondary,
            )
        } else if (result != null) {
            val suspiciousDuplicate = live?.let(::looksLikeDuplicatedMono) ?: false
            Text(
                text = stringResource(
                    R.string.impulse_source_summary,
                    fftLabel(result.fftSize),
                    result.windowMillis,
                    result.sampleRateHz / 1_000f,
                    result.coherenceGate,
                    (result.reliableFraction * 100f).roundToInt(),
                ),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (suspiciousDuplicate) {
                SpectraInlineNotice(
                    text = stringResource(R.string.transfer_identical_channels_body),
                    tone = NoticeTone.Warning,
                )
            }
            if (result.reliableFraction < 0.5f) {
                SpectraInlineNotice(
                    text = stringResource(R.string.impulse_low_coherence),
                    tone = NoticeTone.Warning,
                )
            }
            ImpulseSummary(result)
            if (previous != null) {
                Text(
                    text = stringResource(R.string.impulse_previous_legend),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
            }
            ImpulseChart(result = result, previous = previous, modifier = Modifier.fillMaxWidth())
            DecayFitRow(result)
            Reflections(result)
            SpectraButton(
                text = stringResource(R.string.impulse_save_to_session),
                onClick = { onRequestSave(result) },
                style = SpectraButtonStyle.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SpectraButton(
                    text = stringResource(R.string.impulse_recapture),
                    onClick = onCapture,
                    enabled = live != null && !computing,
                    loading = computing,
                    modifier = Modifier.weight(1f),
                )
                SpectraButton(
                    text = stringResource(R.string.impulse_clear),
                    onClick = onClear,
                    style = SpectraButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        } else if (live == null) {
            SpectraInlineNotice(
                text = stringResource(R.string.impulse_waiting_h1),
                tone = NoticeTone.Warning,
            )
        } else {
            Text(
                text = stringResource(R.string.impulse_intro),
                color = scheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    R.string.impulse_source_summary,
                    fftLabel(live.fftSize),
                    live.fftSize * 1000f / live.sampleRateHz,
                    live.sampleRateHz / 1_000f,
                    ImpulseMath.DEFAULT_COHERENCE_GATE,
                    (reliableFraction(live, ImpulseMath.DEFAULT_COHERENCE_GATE) * 100f).roundToInt(),
                ),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (looksLikeDuplicatedMono(live)) {
                SpectraInlineNotice(
                    text = stringResource(R.string.transfer_identical_channels_body),
                    tone = NoticeTone.Warning,
                )
            }
            SpectraButton(
                text = stringResource(R.string.impulse_capture),
                onClick = onCapture,
                enabled = !computing,
                loading = computing,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun impulseTitle(): String =
    "Impulse IR · " + SimpleDateFormat("MMM d HH:mm", Locale.US).format(Date())

@Composable
private fun ImpulseSummary(result: ImpulseResult) {
    val scheme = MaterialTheme.colorScheme
    val rt60 = result.rt60Seconds
    val rt60Label = when {
        result.t30Seconds != null -> stringResource(R.string.impulse_rt60_t30)
        result.t20Seconds != null -> stringResource(R.string.impulse_rt60_t20)
        result.edtSeconds != null -> stringResource(R.string.impulse_rt60_edt)
        else -> stringResource(R.string.impulse_rt60_none)
    }
    val rtColor = when {
        result.t30Seconds != null -> SpectraTheme.accents.green
        rt60 != null -> SpectraTheme.accents.amber
        else -> scheme.onSurfaceVariant
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(text = stringResource(R.string.impulse_arrival_label))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.impulse_arrival_value, result.arrivalMillis),
                color = scheme.onSurface,
                style = SpectraType.numberHero.copy(fontSize = 30.sp, lineHeight = 34.sp),
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.impulse_arrival_support, result.arrivalIndex),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            SectionLabel(text = stringResource(R.string.impulse_rt60_label))
            Spacer(Modifier.height(4.dp))
            Text(
                text = rt60?.let { stringResource(R.string.impulse_rt60_value, it) }
                    ?: stringResource(R.string.impulse_not_available),
                color = rtColor,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
            Text(
                text = rt60Label,
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun DecayFitRow(result: ImpulseResult) {
    val scheme = MaterialTheme.colorScheme
    SectionLabel(text = stringResource(R.string.impulse_decay_label))
    Row(modifier = Modifier.fillMaxWidth()) {
        DecayValue(stringResource(R.string.impulse_edt), result.edtSeconds, Modifier.weight(1f))
        DecayValue(stringResource(R.string.impulse_t20), result.t20Seconds, Modifier.weight(1f))
        DecayValue(stringResource(R.string.impulse_t30), result.t30Seconds, Modifier.weight(1f))
    }
    Text(
        text = stringResource(R.string.impulse_not_available) +
            " = threshold not reached inside this IR window.",
        color = scheme.onSurfaceVariant,
        style = SpectraType.meta,
    )
}

@Composable
private fun DecayValue(label: String, seconds: Float?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(text = label, color = scheme.onSurfaceVariant, style = SpectraType.meta)
        Text(
            text = seconds?.let { formatSeconds(it) }
                ?: stringResource(R.string.impulse_not_available),
            color = if (seconds != null) scheme.onSurface else scheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Reflections(result: ImpulseResult) {
    val scheme = MaterialTheme.colorScheme
    SectionLabel(text = stringResource(R.string.impulse_reflections_label))
    if (result.reflections.isEmpty()) {
        Text(
            text = stringResource(R.string.impulse_reflections_empty),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    } else {
        result.reflections.forEachIndexed { index, reflection ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Text(
                    text = stringResource(R.string.impulse_reflection_time, reflection.relativeMillis),
                    color = scheme.onSurface,
                    style = SpectralMonoText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.impulse_reflection_level, reflection.levelDb)
                        .replace('-', '−'),
                    color = SpectraTheme.accents.amber,
                    style = SpectralMonoText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.impulse_reflection_distance,
                        reflection.extraDistanceMeters,
                    ),
                    color = scheme.onSurfaceVariant,
                    style = SpectralMonoText,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text(
            text = stringResource(R.string.impulse_reflection_help),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private val SpectralMonoText: TextStyle
    @Composable get() = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface,
    )

private fun formatSeconds(seconds: Float): String =
    String.format(Locale.US, "%.3f s", seconds)

private fun fftLabel(fftSize: Int): String = when (fftSize) {
    2048 -> "2K"
    4096 -> "4K"
    8192 -> "8K"
    16384 -> "16K"
    else -> "${fftSize / 1024}K"
}

private fun reliableFraction(spectrum: TransferSpectrum, gate: Float): Float {
    if (spectrum.binCount == 0) return 0f
    var total = 0
    var reliable = 0
    for (index in 0 until spectrum.binCount) {
        val hz = spectrum.frequencyAt(index)
        if (hz < 20f || hz > minOf(20_000f, spectrum.sampleRateHz * 0.49f)) continue
        total++
        if (spectrum.coherence[index] >= gate) reliable++
    }
    return if (total == 0) 0f else reliable.toFloat() / total
}

private fun looksLikeDuplicatedMono(spectrum: TransferSpectrum): Boolean {
    if (spectrum.binCount == 0 || spectrum.delaySamples != 0 || spectrum.delayConfidence < 0.995f) {
        return false
    }
    var checked = 0
    var matched = 0
    for (index in 0 until spectrum.binCount) {
        val hz = spectrum.frequencyAt(index)
        if (hz < 20f || hz > minOf(20_000f, spectrum.sampleRateHz * 0.49f)) continue
        checked++
        if (abs(spectrum.magnitudeDb[index]) <= 0.05f && spectrum.coherence[index] >= 0.995f) {
            matched++
        }
    }
    return checked >= 32 && matched >= checked * 0.95f
}

@Composable
private fun ImpulseChart(
    result: ImpulseResult,
    previous: ImpulseResult?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val violet = SpectraTheme.accents.violet
    val green = SpectraTheme.accents.green
    val amber = SpectraTheme.accents.amber
    val grid = scheme.outlineVariant
    val axisColor = scheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val description = stringResource(R.string.impulse_graph_description)
    val axisStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 9.sp,
        color = axisColor.copy(alpha = 0.85f),
    )

    Canvas(
        modifier = modifier
            .height(360.dp)
            .testTag("impulse-ir-graph")
            .semantics { contentDescription = description },
    ) {
        val left = 46.dp.toPx()
        val right = size.width - 14.dp.toPx()
        val irTop = 10.dp.toPx()
        val irHeight = 112.dp.toPx()
        val etcTop = irTop + irHeight + 36.dp.toPx()
        val etcHeight = 118.dp.toPx()
        val n = result.impulse.size
        if (n < 2 || right <= left) return@Canvas
        var maxAbs = 1.0e-9f
        for (value in result.impulse) maxAbs = max(maxAbs, abs(value))

        fun xForIndex(index: Int): Float = left + index.toFloat() / (n - 1) * (right - left)
        fun yForIr(value: Float): Float =
            irTop + (1f - (value / maxAbs * 0.5f + 0.5f).coerceIn(0f, 1f)) * irHeight
        fun yForEtc(db: Float): Float =
            etcTop + (-db / 60f).coerceIn(0f, 1f) * etcHeight

        fun label(text: String, x: Float, y: Float, alignRight: Boolean = false) {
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

        val timeTicks = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        for (tick in timeTicks) {
            val x = left + tick * (right - left)
            drawLine(
                color = grid.copy(alpha = 0.25f),
                start = Offset(x, irTop),
                end = Offset(x, etcTop + etcHeight),
                strokeWidth = 1.dp.toPx(),
            )
            val ms = result.windowMillis * tick
            val text = when (tick) {
                0f -> "0"
                1f -> "${ms.roundToInt()} ms"
                else -> ms.roundToInt().toString()
            }
            val measured = textMeasurer.measure(text, axisStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = text,
                topLeft = Offset(
                    (x - measured.size.width / 2f).coerceIn(left, right - measured.size.width),
                    etcTop + etcHeight + 7.dp.toPx(),
                ),
                style = axisStyle,
            )
        }

        drawLine(
            color = grid.copy(alpha = 0.55f),
            start = Offset(left, yForIr(0f)),
            end = Offset(right, yForIr(0f)),
            strokeWidth = 1.dp.toPx(),
        )
        listOf(0f, -20f, -40f, -60f).forEach { db ->
            val y = yForEtc(db)
            drawLine(
                color = grid.copy(alpha = if (db == 0f) 0.55f else 0.3f),
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = 1.dp.toPx(),
            )
            label(if (db == 0f) "0" else "${db.toInt()}", left - 6.dp.toPx(), y, alignRight = true)
        }
        label("0", left - 6.dp.toPx(), yForIr(0f), alignRight = true)
        label("IMPULSE", left, irTop - 4.dp.toPx())
        label("ETC dB", left, etcTop - 15.dp.toPx())

        if (previous != null && previous.impulse.size >= 2) {
            val previousN = previous.impulse.size
            var previousMax = 1.0e-9f
            for (value in previous.impulse) previousMax = max(previousMax, abs(value))
            fun previousX(index: Int): Float =
                left + index.toFloat() / (previousN - 1) * (right - left)
            fun previousIrY(value: Float): Float =
                irTop + (1f - (value / previousMax * 0.5f + 0.5f).coerceIn(0f, 1f)) * irHeight
            fun previousEtcY(db: Float): Float =
                etcTop + (-db / 60f).coerceIn(0f, 1f) * etcHeight
            val previousStep = (previousN / 1000).coerceAtLeast(1)
            val overlay = scheme.onSurface.copy(alpha = 0.36f)
            var prior = -1
            var pIndex = 0
            while (pIndex < previousN) {
                if (prior >= 0) {
                    drawLine(
                        color = overlay,
                        start = Offset(previousX(prior), previousIrY(previous.impulse[prior])),
                        end = Offset(previousX(pIndex), previousIrY(previous.impulse[pIndex])),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = overlay,
                        start = Offset(previousX(prior), previousEtcY(previous.etcDb[prior])),
                        end = Offset(previousX(pIndex), previousEtcY(previous.etcDb[pIndex])),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                prior = pIndex
                pIndex += previousStep
            }
        }

        val step = (n / 1200).coerceAtLeast(1)
        var previousIndex = -1
        var index = 0
        while (index < n) {
            if (previousIndex >= 0) {
                drawLine(
                    color = violet,
                    start = Offset(xForIndex(previousIndex), yForIr(result.impulse[previousIndex])),
                    end = Offset(xForIndex(index), yForIr(result.impulse[index])),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = green,
                    start = Offset(xForIndex(previousIndex), yForEtc(result.etcDb[previousIndex])),
                    end = Offset(xForIndex(index), yForEtc(result.etcDb[index])),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            previousIndex = index
            index += step
        }
        if (previousIndex != n - 1) {
            drawLine(
                color = violet,
                start = Offset(xForIndex(previousIndex), yForIr(result.impulse[previousIndex])),
                end = Offset(xForIndex(n - 1), yForIr(result.impulse[n - 1])),
                strokeWidth = 1.1.dp.toPx(),
            )
            drawLine(
                color = green,
                start = Offset(xForIndex(previousIndex), yForEtc(result.etcDb[previousIndex])),
                end = Offset(xForIndex(n - 1), yForEtc(result.etcDb[n - 1])),
                strokeWidth = 1.4.dp.toPx(),
            )
        }

        val arrivalX = xForIndex(result.arrivalIndex.coerceIn(0, n - 1))
        drawLine(
            color = amber,
            start = Offset(arrivalX, irTop),
            end = Offset(arrivalX, etcTop + etcHeight),
            strokeWidth = 1.2.dp.toPx(),
        )
        for (reflection in result.reflections) {
            val reflectionIndex = result.arrivalIndex +
                (reflection.relativeMillis / 1000f * result.sampleRateHz).roundToInt()
            if (reflectionIndex !in 0 until n) continue
            val x = xForIndex(reflectionIndex)
            drawLine(
                color = amber.copy(alpha = 0.4f),
                start = Offset(x, irTop),
                end = Offset(x, etcTop + etcHeight),
                strokeWidth = 1.dp.toPx(),
            )
            drawCircle(
                color = amber,
                radius = 2.6.dp.toPx(),
                center = Offset(x, yForEtc(result.etcDb[reflectionIndex])),
            )
        }
        drawCircle(color = amber, radius = 3.dp.toPx(), center = Offset(arrivalX, yForIr(result.impulse[result.arrivalIndex])))
    }
}
