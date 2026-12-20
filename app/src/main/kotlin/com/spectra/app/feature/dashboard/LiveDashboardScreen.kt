package com.spectra.app.feature.dashboard

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.SpectraUiState
import com.spectra.app.feature.rta.RtaMath
import com.spectra.app.ui.format.formatDbFs
import com.spectra.app.ui.components.Reveal
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.components.pressScale
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraShapes
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.DashboardModule
import com.spectra.model.DashboardSettings
import com.spectra.model.DashboardSpl
import com.spectra.model.DashboardSplValue
import com.spectra.model.EnginePhase
import com.spectra.model.RtaBandResolution
import com.spectra.model.RtaAveraging
import com.spectra.model.RtaSpectrum
import com.spectra.model.SplReading
import com.spectra.model.SplWeighting

/**
 * Live dashboard main page. The activity lifecycle starts the microphone when SPECTRA opens; this
 * route subscribes to real RTA/SPL frames, maintains a bounded FFT waterfall history, and renders
 * only measured data. Module toggles are display-only and persisted. The user can pause/resume
 * the single shared input; all three modules therefore start and stop together.
 */
@Composable
fun LiveDashboardRoute(
    viewModel: MainViewModel,
    onOpenRta: () -> Unit,
    onOpenSpl: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestMicrophonePermission: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val rtaSettings = preferences.rta
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    // The live dashboard is a measurement surface: keep the Activity's display awake while this
    // route is composed. Removing the route clears the window flag again (unless it was already
    // set before entering), so other screens keep normal system screen-timeout behavior.
    DisposableEffect(activity) {
        val window = activity?.window
        val alreadyKeptOn = window
            ?.attributes
            ?.flags
            ?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (window != null && !alreadyKeptOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (window != null && !alreadyKeptOn) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // 1/6-octave bands need a longer FFT window to be resolved: at the default 8K FFT several
    // 1/6 bands are narrower than one bin and are omitted natively. The dashboard therefore uses
    // the maximum supported 16K analysis window for that banding;
    // the saved workspace FFT setting is left untouched. All other settings stay persisted/shared.
    val dashboardRtaSettings = if (rtaSettings.bands.fraction >= RtaBandResolution.SIXTH.fraction) {
        rtaSettings.copy(fftSize = maxOf(rtaSettings.fftSize, 16_384))
    } else {
        rtaSettings
    }
    LaunchedEffect(dashboardRtaSettings) { viewModel.configureRta(dashboardRtaSettings) }

    var lastRta by remember { mutableStateOf<RtaSpectrum?>(null) }
    var lastSpl by remember { mutableStateOf<SplReading?>(null) }
    var history by remember { mutableStateOf(SpectrogramHistory.Empty) }

    // Collect the high-cadence audio flow directly instead of wrapping it in Compose state at
    // the route level. RTA frames are kept in the bounded waterfall; SPL values are coalesced
    // to at most ~8 UI updates/s so live readings do not recompose both heavy graphs 20 times/s.
    LaunchedEffect(Unit) {
        viewModel.rtaSpectrum.collect { frame ->
            if (frame != null) {
                lastRta = frame
                history = SpectrogramMath.append(history, frame)
            }
        }
    }
    LaunchedEffect(Unit) {
        var lastUiUpdate = 0L
        viewModel.splReading.collect { reading ->
            val now = SystemClock.uptimeMillis()
            if (reading == null || lastSpl == null || now - lastUiUpdate >= 120L) {
                lastSpl = reading
                lastUiUpdate = now
            }
        }
    }

    val splValue = remember(lastSpl, preferences.spl, preferences.splCalibration) {
        DashboardSpl.from(lastSpl, preferences.spl, preferences.splCalibration)
    }

    LiveDashboardScreen(
        uiState = uiState,
        dashboard = preferences.dashboard,
        bandFraction = preferences.rta.bands.fraction,
        averaging = preferences.rta.averaging,
        splWeighting = preferences.spl.weighting,
        rtaFrame = lastRta,
        splValue = splValue,
        history = history,
        onToggleModule = { module, enabled ->
            viewModel.setDashboardModuleEnabled(module, enabled)
        },
        onSelectBandFraction = { band ->
            viewModel.updateRtaSettings { it.copy(bands = band) }
        },
        onSelectAveraging = { averaging ->
            viewModel.updateRtaSettings { it.copy(averaging = averaging) }
        },
        onSelectSplWeighting = { weighting ->
            viewModel.updateSplSettings { it.copy(weighting = weighting) }
        },
        onToggleLive = {
            if (uiState.engine.isActive) viewModel.stopMonitoring() else viewModel.startMonitoring()
        },
        onOpenRta = onOpenRta,
        onOpenSpl = onOpenSpl,
        onOpenAppSettings = onOpenAppSettings,
        onRequestMicrophonePermission = onRequestMicrophonePermission,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun LiveDashboardScreen(
    uiState: SpectraUiState,
    dashboard: DashboardSettings,
    bandFraction: Int,
    averaging: RtaAveraging,
    splWeighting: SplWeighting,
    rtaFrame: RtaSpectrum?,
    splValue: DashboardSplValue?,
    history: SpectrogramHistory,
    onToggleModule: (DashboardModule, Boolean) -> Unit,
    onSelectBandFraction: (RtaBandResolution) -> Unit,
    onSelectAveraging: (RtaAveraging) -> Unit,
    onSelectSplWeighting: (SplWeighting) -> Unit,
    onToggleLive: () -> Unit,
    onOpenRta: () -> Unit,
    onOpenSpl: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestMicrophonePermission: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
    ) {
        DashboardModuleToggles(
            dashboard = dashboard,
            onToggleModule = onToggleModule,
            pauseVisible = uiState.microphonePermissionGranted &&
                uiState.engine.phase != EnginePhase.UNAVAILABLE,
            pauseActive = uiState.engine.isActive,
            onTogglePause = onToggleLive,
        )
        Spacer(Modifier.height(4.dp))
        when {
            !uiState.microphonePermissionGranted -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    MicrophonePermissionPanel(
                        denied = uiState.microphonePermissionDenied,
                        onRequestMicrophonePermission = onRequestMicrophonePermission,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }
            }
            uiState.engine.phase == EnginePhase.UNAVAILABLE -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    DashboardMessagePanel(
                        title = stringResource(R.string.dashboard_input_error_title),
                        body = uiState.engine.errorDetail
                            ?: stringResource(R.string.dashboard_status_unavailable),
                    )
                }
            }
            else -> {
                if (uiState.engine.phase == EnginePhase.ERROR) {
                    Text(
                        text = uiState.engine.errorDetail
                            ?: stringResource(R.string.dashboard_input_error_retry),
                        color = DashboardAudioColors.yellow,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 3.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Reveal(index = 0, modifier = Modifier.fillMaxWidth().weight(1f)) {
                    DashboardModules(
                        modifier = Modifier.fillMaxSize(),
                        dashboard = dashboard,
                        bandFraction = bandFraction,
                        averaging = averaging,
                        splWeighting = splWeighting,
                        rtaFrame = rtaFrame,
                        splValue = splValue,
                        history = history,
                        onOpenRta = onOpenRta,
                        onOpenSpl = onOpenSpl,
                        onSelectBandFraction = onSelectBandFraction,
                        onSelectAveraging = onSelectAveraging,
                        onSelectSplWeighting = onSelectSplWeighting,
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardPauseAction(
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpectraTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val label = stringResource(if (active) R.string.dashboard_pause else R.string.dashboard_resume)
    Row(
        modifier = modifier
            .testTag("dashboard-live-toggle")
            .height(40.dp)
            .pressScale(interaction)
            .clip(RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        PauseResumeGlyph(
            active = active,
            color = colors.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label.uppercase(),
            color = colors.primary,
            style = SpectraType.overline.copy(
                fontSize = 10.sp,
                letterSpacing = 0.9.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun PauseResumeGlyph(active: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (active) {
            val barWidth = size.width * 0.26f
            drawRoundRect(
                color = color,
                topLeft = Offset(size.width * 0.18f, size.height * 0.12f),
                size = Size(barWidth, size.height * 0.76f),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(size.width * 0.56f, size.height * 0.12f),
                size = Size(barWidth, size.height * 0.76f),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        } else {
            val path = Path().apply {
                moveTo(size.width * 0.20f, size.height * 0.10f)
                lineTo(size.width * 0.88f, size.height * 0.50f)
                lineTo(size.width * 0.20f, size.height * 0.90f)
                close()
            }
            drawPath(path = path, color = color)
        }
    }
}

@Composable
private fun DashboardModuleToggles(
    dashboard: DashboardSettings,
    onToggleModule: (DashboardModule, Boolean) -> Unit,
    pauseVisible: Boolean,
    pauseActive: Boolean,
    onTogglePause: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val outerShape = SpectraShapes.medium
    val innerShape = RoundedCornerShape(11.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(scheme.surfaceVariant)
            .border(1.dp, scheme.outlineVariant, outerShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DashboardModule.entries.forEach { module ->
            val enabled = dashboard.isEnabled(module)
            val label = stringResource(
                when (module) {
                    DashboardModule.RTA -> R.string.dashboard_toggle_rta
                    DashboardModule.SPL -> R.string.dashboard_toggle_spl
                    DashboardModule.SPECTRO -> R.string.dashboard_toggle_spectro
                },
            )
            val description = stringResource(
                R.string.dashboard_toggle_description,
                label,
                stringResource(if (enabled) R.string.dashboard_toggle_on else R.string.dashboard_toggle_off),
            )
            val interaction = remember(module) { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 38.dp)
                    .testTag("dashboard-toggle-${module.name.lowercase()}")
                    .pressScale(interaction)
                    .clip(innerShape)
                    .background(if (enabled) scheme.surface else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (enabled) scheme.outline else Color.Transparent,
                        shape = innerShape,
                    )
                    .toggleable(
                        value = enabled,
                        role = Role.Switch,
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onValueChange = { onToggleModule(module, it) },
                    )
                    .semantics { contentDescription = description }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.uppercase(),
                    color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (pauseVisible) {
            val interaction = remember { MutableInteractionSource() }
            val label = stringResource(if (pauseActive) R.string.dashboard_pause else R.string.dashboard_resume)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 38.dp)
                    .testTag("dashboard-live-toggle")
                    .pressScale(interaction)
                    .clip(innerShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onTogglePause,
                    )
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label.uppercase(),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DashboardModuleGlyph(
    module: DashboardModule,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (module) {
            DashboardModule.RTA -> {
                val barWidth = w * 0.14f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.16f, h * 0.50f),
                    size = Size(barWidth, h * 0.42f),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.43f, h * 0.18f),
                    size = Size(barWidth, h * 0.74f),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.70f, h * 0.36f),
                    size = Size(barWidth, h * 0.56f),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
            DashboardModule.SPL -> {
                // Thin horizontal line matching the compact dashboard meter.
                drawLine(
                    color = color.copy(alpha = 0.62f),
                    start = Offset(w * 0.12f, h * 0.52f),
                    end = Offset(w * 0.88f, h * 0.52f),
                    strokeWidth = h * 0.10f,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = color, radius = w * 0.13f, center = Offset(w * 0.42f, h * 0.52f))
            }
            DashboardModule.SPECTRO -> {
                val dot = w * 0.075f
                for (row in 0 until 3) {
                    for (col in 0 until 3) {
                        val alpha = 1f - (row * 0.16f + col * 0.12f)
                        drawCircle(
                            color = color.copy(alpha = color.alpha * alpha.coerceIn(0.35f, 1f)),
                            radius = dot,
                            center = Offset(w * (0.22f + col * 0.28f), h * (0.22f + row * 0.28f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MicrophonePermissionPanel(
    denied: Boolean,
    onRequestMicrophonePermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        SectionLabel(
            text = stringResource(R.string.dashboard_overline),
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.dashboard_permission_title),
            color = scheme.onSurface,
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (denied) R.string.dashboard_permission_denied else R.string.dashboard_permission_body,
            ),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpectraButton(
                text = stringResource(R.string.dashboard_enable_microphone),
                onClick = onRequestMicrophonePermission,
            )
            Spacer(Modifier.width(8.dp))
            SpectraTextAction(
                text = stringResource(R.string.dashboard_open_settings),
                onClick = onOpenAppSettings,
                contentColor = scheme.onSurface,
            )
        }
    }
}

@Composable
private fun DashboardMessagePanel(title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            color = scheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = body,
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun DashboardModules(
    modifier: Modifier,
    dashboard: DashboardSettings,
    bandFraction: Int,
    averaging: RtaAveraging,
    splWeighting: SplWeighting,
    rtaFrame: RtaSpectrum?,
    splValue: DashboardSplValue?,
    history: SpectrogramHistory,
    onOpenRta: () -> Unit,
    onOpenSpl: () -> Unit,
    onSelectBandFraction: (RtaBandResolution) -> Unit,
    onSelectAveraging: (RtaAveraging) -> Unit,
    onSelectSplWeighting: (SplWeighting) -> Unit,
) {
    // One active touch drives the crosshair on both frequency charts. The cursor is a live UI
    // gesture only: the RTA chart clears it on finger-up/cancel.
    var cursorHz by rememberSaveable { mutableStateOf<Float?>(null) }
    val cursorPoint = if (rtaFrame != null && cursorHz != null) {
        RtaMath.nearestBand(rtaFrame, cursorHz!!)
    } else {
        null
    }
    LaunchedEffect(dashboard.rtaEnabled) {
        if (!dashboard.rtaEnabled) cursorHz = null
    }
    BoxWithConstraints(modifier = modifier) {
        val wide = maxWidth >= 720.dp
        val shortViewport = maxHeight < 560.dp
        val showRta = dashboard.rtaEnabled
        val showSpl = dashboard.splEnabled
        val showSpectro = dashboard.spectroEnabled
        if (!showRta && !showSpl && !showSpectro) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 28.dp, start = 4.dp, end = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.dashboard_module_hidden_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.dashboard_module_hidden_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            return@BoxWithConstraints
        }
        if (shortViewport) {
            // Landscape phones have little vertical room. Keep header/toggles anchored and scroll
            // the borderless instruments in a normal stacked order rather than clipping.
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DashboardAnalysisControls(
                    bandFraction = bandFraction,
                    averaging = averaging,
                    splWeighting = splWeighting,
                    onSelectBandFraction = onSelectBandFraction,
                    onSelectAveraging = onSelectAveraging,
                    onSelectSplWeighting = onSelectSplWeighting,
                )
                if (showSpl) {
                    SplModulePanel(
                        modifier = Modifier.fillMaxWidth(),
                        value = splValue,
                        onOpenSpl = onOpenSpl,
                    )
                }
                if (showSpectro) {
                    SpectroModulePanel(
                        modifier = Modifier.fillMaxWidth().height(218.dp),
                        history = history,
                        cursorFrequencyHz = cursorPoint?.frequencyHz,
                    )
                }
                if (showRta) {
                    RtaModulePanel(
                        modifier = Modifier.fillMaxWidth().height(218.dp),
                        frame = rtaFrame,
                        cursorFrequencyHz = cursorPoint?.frequencyHz,
                        onCursorFrequency = { cursorHz = it },
                        onOpenRta = onOpenRta,
                    )
                }
            }
            return@BoxWithConstraints
        }
        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (showSpl || showRta) {
                    Column(
                        modifier = Modifier
                            .weight(if (showSpectro) 0.46f else 1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DashboardAnalysisControls(
                            bandFraction = bandFraction,
                            averaging = averaging,
                            splWeighting = splWeighting,
                            onSelectBandFraction = onSelectBandFraction,
                            onSelectAveraging = onSelectAveraging,
                            onSelectSplWeighting = onSelectSplWeighting,
                        )
                        if (showSpl) {
                            SplModulePanel(
                                modifier = Modifier.fillMaxWidth(),
                                value = splValue,
                                onOpenSpl = onOpenSpl,
                            )
                        }
                        if (showRta) {
                            RtaModulePanel(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                frame = rtaFrame,
                                cursorFrequencyHz = cursorPoint?.frequencyHz,
                                onCursorFrequency = { cursorHz = it },
                                onOpenRta = onOpenRta,
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (showSpectro) {
                    SpectroModulePanel(
                        modifier = Modifier
                            .weight(if (showSpl || showRta) 0.54f else 1f)
                            .fillMaxHeight(),
                        history = history,
                        cursorFrequencyHz = cursorPoint?.frequencyHz,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardAnalysisControls(
                    bandFraction = bandFraction,
                    averaging = averaging,
                    splWeighting = splWeighting,
                    onSelectBandFraction = onSelectBandFraction,
                    onSelectAveraging = onSelectAveraging,
                    onSelectSplWeighting = onSelectSplWeighting,
                )
                if (showSpl) {
                    SplModulePanel(
                        modifier = Modifier.fillMaxWidth(),
                        value = splValue,
                        onOpenSpl = onOpenSpl,
                    )
                }
                if (showSpectro) {
                    SpectroModulePanel(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        history = history,
                        cursorFrequencyHz = cursorPoint?.frequencyHz,
                    )
                }
                if (showRta) {
                    RtaModulePanel(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        frame = rtaFrame,
                        cursorFrequencyHz = cursorPoint?.frequencyHz,
                        onCursorFrequency = { cursorHz = it },
                        onOpenRta = onOpenRta,
                    )
                }
            }
        }
    }
}

@Composable
private fun RtaModulePanel(
    modifier: Modifier,
    frame: RtaSpectrum?,
    cursorFrequencyHz: Float?,
    onCursorFrequency: (Float?) -> Unit,
    onOpenRta: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = SpectraTheme.colors
    val cursorPoint = if (frame != null && cursorFrequencyHz != null) {
        RtaMath.nearestBand(frame, cursorFrequencyHz)
    } else {
        null
    }
    val meta = when {
        cursorPoint != null -> "CURSOR ${
            RtaMath.formatFrequencyHz(cursorPoint.frequencyHz)
        } · ${formatDbFs(cursorPoint.levelDb)} dBFS"
        frame != null -> "${frame.weighting.name} · PEAK ${peakLabel(frame)}"
        else -> stringResource(R.string.dashboard_rta_waiting)
    }
    Column(modifier = modifier) {
        ModuleHeader(
            title = stringResource(R.string.dashboard_toggle_rta),
            meta = meta,
            accent = colors.primary,
            openDescription = stringResource(R.string.dashboard_open_rta_description),
            openTag = "dashboard-open-rta",
            onOpen = onOpenRta,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (frame != null) {
                DashboardRtaChart(
                    frame = frame,
                    cursorFrequencyHz = cursorFrequencyHz,
                    onCursorFrequency = onCursorFrequency,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = stringResource(R.string.dashboard_rta_waiting),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun peakLabel(frame: RtaSpectrum): String {
    var bestIndex = -1
    var bestLevel = Float.NEGATIVE_INFINITY
    for (index in 0 until frame.bandCount) {
        if (frame.bandDb[index] > bestLevel) {
            bestLevel = frame.bandDb[index]
            bestIndex = index
        }
    }
    return if (bestIndex >= 0) RtaMath.formatFrequencyHz(frame.bandCentreHz[bestIndex]) else "—"
}

@Composable
private fun SpectroModulePanel(
    modifier: Modifier,
    history: SpectrogramHistory,
    cursorFrequencyHz: Float?,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        ModuleHeader(
            title = stringResource(R.string.dashboard_toggle_spectro),
            meta = if (history.columnCount > 0) {
                "${history.columnCount} FRAMES · 20 Hz–20 kHz"
            } else {
                stringResource(R.string.dashboard_spectro_waiting)
            },
            accent = SpectraTheme.colors.primary,
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (history.columnCount > 0) {
                DashboardSpectrogramChart(
                    history = history,
                    cursorFrequencyHz = cursorFrequencyHz,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = stringResource(R.string.dashboard_spectro_waiting),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SplModulePanel(
    modifier: Modifier,
    value: DashboardSplValue?,
    onOpenSpl: () -> Unit,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(
                text = stringResource(R.string.dashboard_toggle_spl),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            ModuleOpenAction(
                description = stringResource(R.string.dashboard_open_spl_description),
                tag = "dashboard-open-spl",
                accent = SpectraTheme.colors.primary,
                onClick = onOpenSpl,
            )
        }
        DashboardSplMeter(
            value = value,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ModuleHeader(
    title: String,
    meta: String,
    accent: Color,
    openDescription: String? = null,
    openTag: String? = null,
    onOpen: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(
            text = title,
            color = scheme.onSurface,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = meta,
            color = scheme.onSurfaceVariant,
            style = SpectraType.meta.copy(fontSize = 9.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onOpen != null && openDescription != null && openTag != null) {
            Spacer(Modifier.width(5.dp))
            ModuleOpenAction(
                description = openDescription,
                tag = openTag,
                accent = accent,
                onClick = onOpen,
            )
        }
    }
}

@Composable
private fun DashboardAnalysisControls(
    bandFraction: Int,
    averaging: RtaAveraging,
    splWeighting: SplWeighting,
    onSelectBandFraction: (RtaBandResolution) -> Unit,
    onSelectAveraging: (RtaAveraging) -> Unit,
    onSelectSplWeighting: (SplWeighting) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Equal columns keep the three text-only settings aligned across phone and wide layouts.
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            RtaBandingSetting(
                currentFraction = bandFraction,
                onSelected = onSelectBandFraction,
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            RtaAveragingSetting(
                current = averaging,
                onSelected = onSelectAveraging,
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            SplFrequencyWeightingSetting(
                current = splWeighting,
                onSelected = onSelectSplWeighting,
            )
        }
    }
}

@Composable
private fun RtaBandingSetting(
    currentFraction: Int,
    onSelected: (RtaBandResolution) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(
        R.string.dashboard_rta_banding_description,
        bandFractionLabel(currentFraction),
    )
    Box {
        Row(
            modifier = Modifier
                .testTag("dashboard-rta-banding")
                .height(28.dp)
                .pressScale(interaction)
                .clip(RoundedCornerShape(7.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = { expanded = true },
                )
                .semantics { contentDescription = description }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rta_bands_label),
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(fontSize = 8.5.sp, letterSpacing = 0.85.sp),
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${bandFractionLabel(currentFraction)} OCT",
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.75.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            DropdownChevron(scheme.onSurfaceVariant)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            listOf(
                RtaBandResolution.ONE,
                RtaBandResolution.THIRD,
                RtaBandResolution.SIXTH,
            ).forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${bandFractionLabel(option.fraction)} OCT",
                            color = scheme.onSurface,
                            style = SpectraType.overline.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.75.sp,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                    modifier = Modifier.testTag("dashboard-rta-band-${option.fraction}"),
                )
            }
        }
    }
}

private val RtaAveraging.labelRes: Int
    get() = when (this) {
        RtaAveraging.OFF -> R.string.rta_averaging_off
        RtaAveraging.HALF_SECOND -> R.string.rta_averaging_half
        RtaAveraging.TWO_SECONDS -> R.string.rta_averaging_two
    }

@Composable
private fun RtaAveragingSetting(
    current: RtaAveraging,
    onSelected: (RtaAveraging) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val value = stringResource(current.labelRes).uppercase()
    val description = stringResource(R.string.dashboard_averaging_description, value)
    Box {
        Row(
            modifier = Modifier
                .testTag("dashboard-rta-averaging")
                .height(28.dp)
                .pressScale(interaction)
                .clip(RoundedCornerShape(7.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = { expanded = true },
                )
                .semantics { contentDescription = description }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_averaging_short),
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(fontSize = 8.5.sp, letterSpacing = 0.85.sp),
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = value,
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.75.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            DropdownChevron(scheme.onSurfaceVariant)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            listOf(
                RtaAveraging.OFF,
                RtaAveraging.HALF_SECOND,
                RtaAveraging.TWO_SECONDS,
            ).forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(option.labelRes).uppercase(),
                            color = scheme.onSurface,
                            style = SpectraType.overline.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.75.sp,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                    modifier = Modifier.testTag("dashboard-rta-average-${option.millis}"),
                )
            }
        }
    }
}

private val SplWeighting.dashboardLabelRes: Int
    get() = when (this) {
        SplWeighting.Z -> R.string.dashboard_spl_weighting_z
        SplWeighting.A -> R.string.dashboard_spl_weighting_a
        SplWeighting.C -> R.string.dashboard_spl_weighting_c
    }

@Composable
private fun SplFrequencyWeightingSetting(
    current: SplWeighting,
    onSelected: (SplWeighting) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(R.string.dashboard_spl_weighting_description, current.name)
    Box {
        Row(
            modifier = Modifier
                .testTag("dashboard-spl-weighting")
                .height(28.dp)
                .pressScale(interaction)
                .clip(RoundedCornerShape(7.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = { expanded = true },
                )
                .semantics { contentDescription = description }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dashboard_spl_weighting_short),
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(fontSize = 8.5.sp, letterSpacing = 0.85.sp),
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = current.name,
                color = scheme.onSurfaceVariant,
                style = SpectraType.overline.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.75.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            DropdownChevron(scheme.onSurfaceVariant)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            SplWeighting.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(option.dashboardLabelRes),
                            color = scheme.onSurface,
                            style = SpectraType.overline.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.75.sp,
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    },
                    modifier = Modifier.testTag("dashboard-spl-weight-${option.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun DropdownChevron(color: Color) {
    Canvas(modifier = Modifier.size(8.dp)) {
        val stroke = size.width * 0.16f
        drawLine(
            color = color,
            start = Offset(size.width * 0.12f, size.height * 0.34f),
            end = Offset(size.width * 0.50f, size.height * 0.72f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.50f, size.height * 0.72f),
            end = Offset(size.width * 0.88f, size.height * 0.34f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ModuleOpenAction(
    description: String,
    tag: String,
    accent: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .testTag(tag)
            .height(26.dp)
            .pressScale(interaction)
            .clip(RoundedCornerShape(7.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RedirectGlyph(color = accent, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.dashboard_open).uppercase(),
            color = accent,
            style = SpectraType.overline.copy(fontSize = 8.5.sp, letterSpacing = 0.75.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun RedirectGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.125f
        // Open-corner square (lower-left) + arrow pointing to the upper-right.
        drawLine(color, Offset(w * 0.38f, h * 0.15f), Offset(w * 0.20f, h * 0.15f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, h * 0.20f), Offset(w * 0.15f, h * 0.80f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.20f, h * 0.85f), Offset(w * 0.80f, h * 0.85f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.85f, h * 0.80f), Offset(w * 0.85f, h * 0.60f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.58f), Offset(w * 0.88f, h * 0.12f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.60f, h * 0.12f), Offset(w * 0.88f, h * 0.12f), stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.88f, h * 0.12f), Offset(w * 0.88f, h * 0.40f), stroke, cap = StrokeCap.Round)
    }
}
