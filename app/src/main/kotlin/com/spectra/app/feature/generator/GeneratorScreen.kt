package com.spectra.app.feature.generator

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.ui.components.PhaseProgress
import com.spectra.app.ui.components.SpectraPage
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SegmentOption
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.SpectraSegmentedControl
import com.spectra.designsystem.components.SpectraSwitch
import com.spectra.designsystem.components.SpectraTopAppBar
import com.spectra.designsystem.components.pressScale
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.EnginePhase
import com.spectra.model.GeneratorLimits
import com.spectra.model.GeneratorNotice
import com.spectra.model.GeneratorOutputStatus
import com.spectra.model.GeneratorSettings
import com.spectra.model.GeneratorWaveform
import com.spectra.model.SweepCurve
import com.spectra.model.SweepCurve.LINEAR
import com.spectra.model.SweepCurve.LOGARITHMIC

/**
 * Phase 4 signal-generator route. The sine frequency is tuned with a horizontal log ruler, the
 * output level with a horizontal fader, and the prominent play/stop button is the only transport
 * action. Every reported stream fact still comes from the real Oboe output engine; the old
 * ACTUAL OUTPUT and OUTPUT ROUTING sections now live in Settings (routing) or are intentionally
 * not shown here.
 */
@Composable
fun GeneratorRoute(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    backContentDescription: String,
    onRulerTick: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val status by viewModel.generatorStatus.collectAsStateWithLifecycle()
    val notice by viewModel.generatorNotice.collectAsStateWithLifecycle()
    val settings = preferences.generator
    val selectedDeviceId = settings.outputDeviceId
    val routeAvailable = selectedDeviceId == null || uiState.routes.outputs.any { it.id == selectedDeviceId }
    val nativeAvailable = status.phase != EnginePhase.UNAVAILABLE
    var highLevelConfirmed by remember(settings) { mutableStateOf(false) }
    val canStart = !status.isActive &&
        nativeAvailable &&
        routeAvailable &&
        GeneratorLimits.isValid(settings) &&
        (!settings.requiresHighLevelConfirmation || highLevelConfirmed)
    val primaryAction: () -> Unit = {
        if (status.isActive) {
            viewModel.stopGenerator()
        } else if (canStart) {
            viewModel.startGenerator()
        }
    }
    val onUpdate: (((GeneratorSettings) -> GeneratorSettings) -> Unit) = { transform ->
        viewModel.updateGeneratorSettings(transform)
    }

    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "generator-top-bar") {
            SpectraTopAppBar(
                title = stringResource(R.string.module_generator_title),
                onBack = onBack,
                backContentDescription = backContentDescription,
            )
        }
        item(key = "generator-deck") {
            GeneratorDeck(
                settings = settings,
                status = status,
                notice = notice,
                routeAvailable = routeAvailable,
                canStart = canStart,
                highLevelConfirmed = highLevelConfirmed,
                onHighLevelConfirmedChange = { highLevelConfirmed = it },
                onPrimaryAction = primaryAction,
                onUpdate = onUpdate,
                onRulerTick = onRulerTick,
            )
        }
        item(key = "generator-footer") {
            GeneratorFooter()
        }
    }
}

@Composable
private fun GeneratorDeck(
    settings: GeneratorSettings,
    status: GeneratorOutputStatus,
    notice: GeneratorNotice?,
    routeAvailable: Boolean,
    canStart: Boolean,
    highLevelConfirmed: Boolean,
    onHighLevelConfirmedChange: (Boolean) -> Unit,
    onPrimaryAction: () -> Unit,
    onUpdate: (((GeneratorSettings) -> GeneratorSettings) -> Unit),
    onRulerTick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val editable = !status.isActive
    val waveformOptions = listOf(
        SegmentOption(GeneratorWaveform.SINE, stringResource(R.string.generator_waveform_sine)),
        SegmentOption(GeneratorWaveform.WHITE_NOISE, stringResource(R.string.generator_waveform_white)),
        SegmentOption(GeneratorWaveform.PINK_NOISE, stringResource(R.string.generator_waveform_pink)),
        SegmentOption(GeneratorWaveform.SWEEP, stringResource(R.string.generator_waveform_sweep)),
    )

    // Deliberately no SpectraCard: the generator controls sit directly on the page background.
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel(text = stringResource(R.string.generator_overline))
                Spacer(Modifier.height(3.dp))
                Text(
                    text = GeneratorMath.waveformSummary(settings),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(Modifier.width(10.dp))
            GeneratorPlayButton(
                active = status.isActive,
                enabled = if (status.isActive) true else canStart,
                onClick = onPrimaryAction,
            )
        }

        when (status.phase) {
            EnginePhase.STARTING -> Text(
                text = stringResource(R.string.generator_stream_starting),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            EnginePhase.UNAVAILABLE -> Text(
                text = stringResource(R.string.generator_stream_unavailable),
                color = scheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
            EnginePhase.ERROR -> Column {
                Text(
                    text = stringResource(R.string.generator_error_title),
                    color = scheme.error,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.generator_error_body),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                status.errorDetail?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.engine_error_detail_suffix, it),
                        color = scheme.onSurfaceVariant,
                        style = SpectraType.meta,
                    )
                }
            }
            EnginePhase.RUNNING -> if (settings.waveform == GeneratorWaveform.SINE) {
                Text(
                    text = stringResource(R.string.generator_running_hint),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            EnginePhase.IDLE -> Unit
        }

        if (!routeAvailable) {
            SpectraInlineNotice(
                text = stringResource(R.string.generator_route_missing),
                tone = NoticeTone.Warning,
            )
        }

        GeneratorControlBlock(
            label = stringResource(R.string.generator_waveform_label),
            hint = stringResource(R.string.generator_waveform_hint),
        ) {
            SpectraSegmentedControl(
                options = waveformOptions,
                selected = settings.waveform,
                onSelected = { waveform ->
                    onUpdate { current -> GeneratorLimits.withWaveform(current, waveform) }
                },
                enabled = editable,
            )
        }

        when (settings.waveform) {
            GeneratorWaveform.SINE -> GeneratorSineFrequency(
                settings = settings,
                onRulerTick = onRulerTick,
                onFrequencyChange = { frequency ->
                    onUpdate { current ->
                        if (current.waveform == GeneratorWaveform.SINE) {
                            current.copy(frequencyHz = frequency)
                        } else {
                            current
                        }
                    }
                },
            )
            GeneratorWaveform.WHITE_NOISE,
            GeneratorWaveform.PINK_NOISE,
            -> Text(
                text = stringResource(R.string.generator_noise_body),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            GeneratorWaveform.SWEEP -> GeneratorSweepEditor(
                settings = settings,
                enabled = editable,
                onUpdate = onUpdate,
            )
        }

        GeneratorLevelFader(
            settings = settings,
            enabled = editable,
            onUpdate = onUpdate,
        )

        if (settings.requiresHighLevelConfirmation && !status.isActive) {
            SpectraInlineNotice(
                text = stringResource(R.string.generator_high_level_notice),
                tone = NoticeTone.Warning,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpectraSwitch(
                    checked = highLevelConfirmed,
                    onCheckedChange = onHighLevelConfirmedChange,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.generator_high_level_confirm),
                    modifier = Modifier.weight(1f),
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (notice != null) {
            SpectraInlineNotice(
                text = stringResource(
                    when (notice) {
                        GeneratorNotice.FOCUS_DENIED -> R.string.generator_focus_denied
                        GeneratorNotice.FOCUS_LOST -> R.string.generator_focus_lost
                    },
                ),
                tone = NoticeTone.Warning,
            )
        }

        if (settings.waveform == GeneratorWaveform.SWEEP) {
            Text(
                text = stringResource(R.string.generator_invalid_not_saved),
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
        }
    }
}

@Composable
private fun GeneratorPlayButton(
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(
        if (active) R.string.generator_action_stop_output else R.string.generator_action_start_output,
    )
    val circleColor = if (enabled) scheme.primary else scheme.surfaceVariant
    val iconColor = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .testTag("generator-play-button")
                .pressScale(interaction, enabled)
                .clip(CircleShape)
                .background(circleColor)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(27.dp)) {
                if (active) {
                    drawRoundRect(
                        color = iconColor,
                        topLeft = Offset(size.width * 0.22f, size.height * 0.22f),
                        size = Size(size.width * 0.56f, size.height * 0.56f),
                        cornerRadius = CornerRadius(size.width * 0.06f),
                    )
                } else {
                    val triangle = Path().apply {
                        moveTo(size.width * 0.28f, size.height * 0.16f)
                        lineTo(size.width * 0.84f, size.height * 0.50f)
                        lineTo(size.width * 0.28f, size.height * 0.84f)
                        close()
                    }
                    drawPath(triangle, color = iconColor)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.55f),
            style = SpectraType.meta,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private val RULER_MAJOR_HZ = floatArrayOf(
    20f, 50f, 100f, 200f, 500f, 1_000f, 2_000f, 5_000f, 10_000f, 20_000f,
)

private val RULER_MINOR_HZ = floatArrayOf(
    30f, 40f, 60f, 70f, 80f, 90f, 150f, 300f, 400f, 600f, 700f, 800f, 900f,
    1_500f, 3_000f, 4_000f, 6_000f, 7_000f, 8_000f, 9_000f, 15_000f,
)

private fun rulerLabel(frequencyHz: Float): String =
    if (frequencyHz >= 1_000f) "${(frequencyHz / 1_000f).toInt()}k" else frequencyHz.toInt().toString()

private fun rulerMajorTickIndex(frequencyHz: Float): Int =
    RULER_MAJOR_HZ.indexOfLast { frequencyHz >= it }.coerceAtLeast(0)

@Composable
private fun GeneratorSineFrequency(
    settings: GeneratorSettings,
    onRulerTick: () -> Unit,
    onFrequencyChange: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val currentOnRulerTick by rememberUpdatedState(onRulerTick)
    var scrubbing by remember { mutableStateOf(false) }
    var shownHz by remember { mutableStateOf(settings.frequencyHz) }
    var lastCommittedAt by remember { mutableStateOf(0L) }
    var lastTickIndex by remember { mutableStateOf<Int?>(null) }

    // Only adopt external changes while no finger is riding the ruler. During a drag the local
    // display updates immediately and writes are throttled; the final position commits on release.
    LaunchedEffect(settings.frequencyHz) {
        if (!scrubbing) shownHz = settings.frequencyHz
    }

    fun scrub(frequencyHz: Float) {
        shownHz = frequencyHz
        val tickIndex = rulerMajorTickIndex(frequencyHz)
        if (tickIndex != lastTickIndex) {
            lastTickIndex = tickIndex
            currentOnRulerTick()
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastCommittedAt >= 70L) {
            lastCommittedAt = now
            onFrequencyChange(frequencyHz)
        }
    }

    fun commit() {
        scrubbing = false
        lastCommittedAt = 0L
        onFrequencyChange(shownHz)
    }

    Column {
        SectionLabel(text = stringResource(R.string.generator_sine_frequency_label))
        Spacer(Modifier.height(3.dp))
        Text(
            text = GeneratorMath.formatFrequencyHz(shownHz),
            color = scheme.onSurface,
            style = SpectraType.numberHero.copy(fontSize = 42.sp, lineHeight = 46.sp),
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        FrequencyRuler(
            frequencyHz = shownHz,
            onScrubStart = {
                scrubbing = true
                lastTickIndex = null
            },
            onScrub = ::scrub,
            onScrubEnd = ::commit,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.generator_ruler_hint),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun FrequencyRuler(
    frequencyHz: Float,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val tickColor = scheme.onSurfaceVariant
    val labelStyle = SpectraType.meta.copy(fontSize = 9.sp, letterSpacing = 0.2.sp)
    val label = stringResource(R.string.generator_sine_frequency_label)
    val formatted = GeneratorMath.formatFrequencyHz(frequencyHz)
    val rulerFraction = GeneratorMath.frequencyToRulerFraction(frequencyHz)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .testTag("generator-frequency-ruler")
            .semantics {
                contentDescription = "$label: $formatted. Drag to tune."
                stateDescription = formatted
                progressBarRangeInfo = ProgressBarRangeInfo(rulerFraction, 0f..1f)
                setProgress { target ->
                    onScrubStart()
                    onScrub(GeneratorMath.frequencyAtRulerFraction(target))
                    onScrubEnd()
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    val pad = 10.dp.toPx()
                    val usable = (size.width - 2f * pad).coerceAtLeast(1f)
                    val fraction = ((position.x - pad) / usable).coerceIn(0f, 1f)
                    onScrubStart()
                    onScrub(GeneratorMath.frequencyAtRulerFraction(fraction))
                    onScrubEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { position ->
                        val pad = 10.dp.toPx()
                        val usable = (size.width - 2f * pad).coerceAtLeast(1f)
                        val fraction = ((position.x - pad) / usable).coerceIn(0f, 1f)
                        onScrubStart()
                        onScrub(GeneratorMath.frequencyAtRulerFraction(fraction))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val pad = 10.dp.toPx()
                        val usable = (size.width - 2f * pad).coerceAtLeast(1f)
                        val fraction = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        onScrub(GeneratorMath.frequencyAtRulerFraction(fraction))
                    },
                    onDragEnd = { onScrubEnd() },
                    onDragCancel = { onScrubEnd() },
                )
            },
    ) {
        val usableWidth = (maxWidth - 20.dp).coerceAtLeast(1.dp)
        RULER_MAJOR_HZ.forEach { tickHz ->
            val x = 10.dp + usableWidth * GeneratorMath.frequencyToRulerFraction(tickHz)
            Text(
                text = rulerLabel(tickHz),
                modifier = Modifier
                    .offset(x = x - 15.dp, y = maxHeight - 23.dp)
                    .width(30.dp),
                color = tickColor,
                style = labelStyle,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(104.dp)) {
            val pad = 10.dp.toPx()
            val usable = (size.width - 2f * pad).coerceAtLeast(1f)
            val trackY = 22.dp.toPx()
            val baseline = size.height - 27.dp.toPx()
            val pointerX = pad + usable * GeneratorMath.frequencyToRulerFraction(frequencyHz)
            val trackColor = scheme.outlineVariant.copy(alpha = 0.72f)
            val minorColor = scheme.outlineVariant.copy(alpha = 0.78f)

            drawLine(
                color = trackColor,
                start = Offset(pad, trackY),
                end = Offset(size.width - pad, trackY),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = accent.copy(alpha = 0.72f),
                start = Offset(pad, trackY),
                end = Offset(pointerX, trackY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            RULER_MINOR_HZ.forEach { tickHz ->
                val x = pad + usable * GeneratorMath.frequencyToRulerFraction(tickHz)
                drawLine(
                    color = minorColor,
                    start = Offset(x, baseline - 6.dp.toPx()),
                    end = Offset(x, baseline),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }
            RULER_MAJOR_HZ.forEach { tickHz ->
                val x = pad + usable * GeneratorMath.frequencyToRulerFraction(tickHz)
                drawLine(
                    color = tickColor,
                    start = Offset(x, baseline - 14.dp.toPx()),
                    end = Offset(x, baseline),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawLine(
                color = accent,
                start = Offset(pointerX, trackY),
                end = Offset(pointerX, baseline),
                strokeWidth = 1.25.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = accent, radius = 5.5.dp.toPx(), center = Offset(pointerX, trackY))
            drawCircle(
                color = scheme.onPrimary,
                radius = 1.8.dp.toPx(),
                center = Offset(pointerX, trackY),
            )
        }
    }
}

@Composable
private fun GeneratorLevelFader(
    settings: GeneratorSettings,
    enabled: Boolean,
    onUpdate: (((GeneratorSettings) -> GeneratorSettings) -> Unit),
) {
    val scheme = MaterialTheme.colorScheme
    var dragValue by remember(settings.levelDbFsRms, settings.waveform) {
        mutableStateOf(settings.levelDbFsRms)
    }
    val displayed = if (enabled) dragValue else settings.levelDbFsRms
    val maxLevel = settings.maxLevelDbFs
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            SectionLabel(
                text = stringResource(R.string.generator_level_label),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = GeneratorMath.formatLevelDbFs(displayed),
                color = scheme.onSurface,
                style = SpectraType.numberHero.copy(fontSize = 30.sp, lineHeight = 34.sp),
                maxLines = 1,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.generator_unit_dbfs_rms),
                modifier = Modifier.padding(bottom = 2.dp),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        Slider(
            value = displayed,
            onValueChange = { value -> if (enabled) dragValue = value },
            onValueChangeFinished = {
                if (enabled) {
                    val value = dragValue
                    onUpdate { current ->
                        if (current.waveform == settings.waveform) {
                            current.copy(levelDbFsRms = value)
                        } else {
                            current
                        }
                    }
                }
            },
            enabled = enabled,
            valueRange = GeneratorLimits.MIN_LEVEL_DBFS_RMS..maxLevel,
            modifier = Modifier.fillMaxWidth().testTag("generator-level-slider"),
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.surfaceVariant,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                disabledActiveTrackColor = scheme.onSurface.copy(alpha = 0.30f),
                disabledInactiveTrackColor = scheme.surfaceVariant,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = GeneratorMath.formatLevelDbFs(GeneratorLimits.MIN_LEVEL_DBFS_RMS),
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
            Text(
                text = GeneratorMath.formatLevelDbFs(maxLevel),
                color = scheme.onSurfaceVariant,
                style = SpectraType.meta,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = stringResource(R.string.generator_level_fader_hint),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun GeneratorControlBlock(
    label: String,
    hint: String,
    content: @Composable () -> Unit,
) {
    Column {
        SectionLabel(text = label)
        Spacer(Modifier.height(7.dp))
        content()
        Spacer(Modifier.height(6.dp))
        Text(
            text = hint,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun GeneratorSweepEditor(
    settings: GeneratorSettings,
    enabled: Boolean,
    onUpdate: (((GeneratorSettings) -> GeneratorSettings) -> Unit),
) {
    var startText by remember(settings.sweepStartHz) {
        mutableStateOf(GeneratorMath.editableNumber(settings.sweepStartHz))
    }
    var endText by remember(settings.sweepEndHz) {
        mutableStateOf(GeneratorMath.editableNumber(settings.sweepEndHz))
    }
    var durationText by remember(settings.sweepDurationSeconds) {
        mutableStateOf(GeneratorMath.editableNumber(settings.sweepDurationSeconds))
    }
    val start = GeneratorMath.parseNumber(startText)
    val end = GeneratorMath.parseNumber(endText)
    val duration = GeneratorMath.parseNumber(durationText)
    val rangeValid = start != null && end != null &&
        start in GeneratorLimits.MIN_FREQUENCY_HZ..GeneratorLimits.MAX_FREQUENCY_HZ &&
        end in GeneratorLimits.MIN_FREQUENCY_HZ..GeneratorLimits.MAX_FREQUENCY_HZ &&
        start < end
    val durationValid = duration != null &&
        duration in GeneratorLimits.MIN_SWEEP_DURATION_SECONDS..GeneratorLimits.MAX_SWEEP_DURATION_SECONDS
    fun commit() {
        if (start != null && end != null && duration != null && rangeValid && durationValid) {
            onUpdate { current ->
                current.copy(
                    sweepStartHz = start,
                    sweepEndHz = end,
                    sweepDurationSeconds = duration,
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GeneratorControlBlock(
            label = stringResource(R.string.generator_sweep_curve_label),
            hint = stringResource(R.string.generator_sweep_hint),
        ) {
            SpectraSegmentedControl(
                options = listOf(
                    SegmentOption(LINEAR, stringResource(R.string.generator_sweep_linear)),
                    SegmentOption(LOGARITHMIC, stringResource(R.string.generator_sweep_log)),
                ),
                selected = settings.sweepCurve,
                onSelected = { curve -> onUpdate { current -> current.copy(sweepCurve = curve) } },
                enabled = enabled,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = startText,
                onValueChange = { next ->
                    startText = next.take(10)
                    commit()
                },
                modifier = Modifier.weight(1f),
                enabled = enabled,
                label = { Text(stringResource(R.string.generator_sweep_start_label)) },
                singleLine = true,
                isError = (startText.isNotBlank() || endText.isNotBlank()) && !rangeValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = endText,
                onValueChange = { next ->
                    endText = next.take(10)
                    commit()
                },
                modifier = Modifier.weight(1f),
                enabled = enabled,
                label = { Text(stringResource(R.string.generator_sweep_end_label)) },
                singleLine = true,
                isError = (startText.isNotBlank() || endText.isNotBlank()) && !rangeValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        if ((startText.isNotBlank() || endText.isNotBlank()) && !rangeValid) {
            Text(
                text = stringResource(R.string.generator_sweep_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedTextField(
            value = durationText,
            onValueChange = { next ->
                durationText = next.take(8)
                commit()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            label = { Text(stringResource(R.string.generator_sweep_duration_label)) },
            singleLine = true,
            isError = durationText.isNotBlank() && !durationValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = {
                if (durationText.isNotBlank() && !durationValid) {
                    Text(stringResource(R.string.generator_sweep_duration_error))
                }
            },
        )
    }
}

@Composable
private fun GeneratorFooter() {
    val scheme = MaterialTheme.colorScheme
    Column {
        Text(
            text = stringResource(R.string.generator_footer_note),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.generator_safety_note),
            color = scheme.onSurfaceVariant,
            style = SpectraType.meta,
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
