package com.spectra.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.spectra.app.feature.devices.DevicesRoute
import com.spectra.app.feature.dashboard.LiveDashboardRoute
import com.spectra.app.feature.generator.GeneratorRoute
import com.spectra.app.feature.instrument.InstrumentOverviewScreen
import com.spectra.app.feature.measurements.MeasurementsScreen
import com.spectra.app.feature.rta.RtaRoute
import com.spectra.app.feature.spl.SplRoute
import com.spectra.app.feature.sessions.SessionsScreen
import com.spectra.app.feature.settings.SettingsRoute
import com.spectra.app.feature.transfer.TransferRoute
import com.spectra.app.feature.impulse.ImpulseRoute
import com.spectra.app.model.Instrument
import com.spectra.app.navigation.TopLevelDestination
import com.spectra.app.ui.shell.SpectraBottomBar
import com.spectra.app.ui.shell.SpectraStudioBottomBar
import com.spectra.app.ui.shell.PlayRippleTransition
import com.spectra.app.ui.shell.SpectraNavigationRail
import com.spectra.designsystem.theme.SpectraEaseInOut
import com.spectra.designsystem.theme.SpectraEaseOut
import com.spectra.designsystem.theme.SpectraMotionTokens
import com.spectra.designsystem.theme.SpectraTheme

private const val DEVICES_ROUTE = "devices"
private const val INSTRUMENT_ROUTE = "instrument/{instrumentKey}"

private fun instrumentRoute(instrument: Instrument): String = "instrument/${instrument.key}"

/**
 * Root navigation and adaptive shell. Compact widths use the bottom dock; >= 600 dp uses a
 * navigation rail, which expands into a labelled side rail at >= 1000 dp.
 */
@Composable
fun SpectraApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val topLevel = TopLevelDestination.fromRoute(backStackEntry?.destination?.route)
    val motion = SpectraTheme.motion
    val context = LocalContext.current
    val view = LocalView.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val generatorStatus by viewModel.generatorStatus.collectAsStateWithLifecycle()
    val generatorActive = generatorStatus.isActive
    // Signal Generator Play: a transient wave veil bridges the dashboard -> generator page.
    // Incrementing the token (re)starts the animation and interrupts any earlier run cleanly.
    var waveToken by remember { mutableIntStateOf(0) }
    val waveProgress = remember { Animatable(0f) }
    LaunchedEffect(waveToken) {
        if (waveToken > 0 && !motion.reduceMotion) {
            waveProgress.snapTo(0f)
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = motion.tween(SpectraMotionTokens.Wave, easing = SpectraEaseOut),
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onMicrophonePermissionResult(granted) }
    var autoPermissionRequested by rememberSaveable { mutableStateOf(false) }

    // Opening the app (and returning from the background) opens the single shared input
    // automatically once Android has granted RECORD_AUDIO. No dashboard Start tap is needed.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (viewModel.refreshMicrophonePermission()) {
            viewModel.startMonitoring()
        }
    }
    // First-run consent is still an explicit Android permission dialog. Ask once per activity
    // instance when it is missing; a denial is shown as a dashboard card with manual retry.
    LaunchedEffect(Unit) {
        if (!viewModel.refreshMicrophonePermission() && !autoPermissionRequested) {
            autoPermissionRequested = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // When SPECTRA is already on screen, a spectra:// link is delivered as a new Intent rather
    // than a fresh Activity. Forward it to the graph so the requested workspace opens directly.
    val hostActivity = remember(context) { context.findActivity() as? ComponentActivity }
    DisposableEffect(hostActivity, navController) {
        val listener = Consumer<Intent> { intent ->
            navController.handleDeepLink(intent)
        }
        hostActivity?.addOnNewIntentListener(listener)
        onDispose { hostActivity?.removeOnNewIntentListener(listener) }
    }

    val startOrRequestInput: () -> Unit = remember(permissionLauncher, viewModel, context) {
        {
            if (
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.startMonitoring()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    val stopInput: () -> Unit = remember(viewModel) { { viewModel.stopMonitoring() } }
    val openAppSettings: () -> Unit = remember(context) {
        {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    val onHaptic: () -> Unit = remember(view, preferences.hapticsEnabled) {
        {
            if (preferences.hapticsEnabled) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.CONTEXT_CLICK
                    },
                )
            }
        }
    }
    val onRulerTick: () -> Unit = remember(view, preferences.hapticsEnabled) {
        {
            if (preferences.hapticsEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    val navigateToTop: (TopLevelDestination) -> Unit = remember(navController) {
        { destination ->
            if (navController.currentDestination?.route != destination.route) {
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }
    val openInstrument: (Instrument) -> Unit = remember(navController) {
        { instrument -> navController.navigate(instrumentRoute(instrument)) }
    }
    val openDevices: () -> Unit = remember(navController) {
        { navController.navigate(DEVICES_ROUTE) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SpectraTheme.colors.canvas)
            .safeDrawingPadding(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val compact = maxWidth < 600.dp
            val expanded = maxWidth >= 1000.dp
            val graph: @Composable (Modifier) -> Unit = { modifier ->
                SpectraNavGraph(
                    navController = navController,
                    topLevelNavigate = navigateToTop,
                    openInstrument = openInstrument,
                    openDevices = openDevices,
                    startOrRequestInput = startOrRequestInput,
                    stopInput = stopInput,
                    openAppSettings = openAppSettings,
                    viewModel = viewModel,
                    onHaptic = onHaptic,
                    onRulerTick = onRulerTick,
                    modifier = modifier,
                )
            }

            if (compact) {
                Column(modifier = Modifier.fillMaxSize()) {
                    graph(Modifier.weight(1f).fillMaxWidth())
                    AnimatedVisibility(
                        visible = topLevel != null,
                        enter = fadeIn(motion.tween(SpectraMotionTokens.Fast, easing = SpectraEaseOut)) +
                            slideInVertically(
                                animationSpec = motion.tween(
                                    SpectraMotionTokens.Standard,
                                    easing = SpectraEaseOut,
                                ),
                            ) { fullHeight -> motion.slideFraction(fullHeight * 0.35f).toInt() },
                        exit = fadeOut(
                            motion.tween(SpectraMotionTokens.PageExit, easing = SpectraEaseOut),
                        ),
                    ) {
                        SpectraStudioBottomBar(
                            current = topLevel,
                            onSelect = navigateToTop,
                            generatorActive = generatorActive,
                            onPlay = {
                                if (!motion.reduceMotion) waveToken += 1
                                openInstrument(Instrument.GENERATOR)
                            },
                            onStop = { viewModel.stopGenerator() },
                            onHaptic = onHaptic,
                        )
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    SpectraNavigationRail(
                        current = topLevel,
                        expanded = expanded,
                        onSelect = navigateToTop,
                        onHaptic = onHaptic,
                    )
                    graph(Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        if (waveToken > 0 && !motion.reduceMotion && waveProgress.value < 1f) {
            PlayRippleTransition(
                progress = waveProgress.value,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SpectraNavGraph(
    navController: NavHostController,
    topLevelNavigate: (TopLevelDestination) -> Unit,
    openInstrument: (Instrument) -> Unit,
    openDevices: () -> Unit,
    startOrRequestInput: () -> Unit,
    stopInput: () -> Unit,
    openAppSettings: () -> Unit,
    viewModel: MainViewModel,
    onHaptic: () -> Unit,
    onRulerTick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = SpectraTheme.motion
    val backLabel = stringResource(R.string.back)

    fun AnimatedContentTransitionScope<NavBackStackEntry>.bothTopLevel(): Boolean =
        initialState.destination.route in TopLevelDestination.routes &&
            targetState.destination.route in TopLevelDestination.routes

    NavHost(
        navController = navController,
        startDestination = TopLevelDestination.HOME.route,
        modifier = modifier,
        enterTransition = {
            if (bothTopLevel()) {
                fadeIn(motion.tween(180, easing = SpectraEaseOut))
            } else {
                fadeIn(motion.tween(SpectraMotionTokens.Standard, easing = SpectraEaseOut)) +
                    slideInHorizontally(
                        animationSpec = motion.tween(
                            SpectraMotionTokens.PageEnter,
                            easing = SpectraEaseOut,
                        ),
                    ) { fullWidth -> motion.slideFraction(fullWidth * 0.085f).toInt() }
            }
        },
        exitTransition = {
            if (bothTopLevel()) {
                fadeOut(motion.tween(SpectraMotionTokens.Fast, easing = SpectraEaseOut))
            } else {
                fadeOut(motion.tween(SpectraMotionTokens.PageExit, easing = SpectraEaseOut)) +
                    slideOutHorizontally(
                        animationSpec = motion.tween(
                            SpectraMotionTokens.PageExit,
                            easing = SpectraEaseInOut,
                        ),
                    ) { fullWidth -> motion.slideFraction(-fullWidth * 0.045f).toInt() }
            }
        },
        popEnterTransition = {
            if (bothTopLevel()) {
                fadeIn(motion.tween(180, easing = SpectraEaseOut))
            } else {
                fadeIn(motion.tween(SpectraMotionTokens.Standard, easing = SpectraEaseOut)) +
                    slideInHorizontally(
                        animationSpec = motion.tween(
                            SpectraMotionTokens.PageEnter,
                            easing = SpectraEaseOut,
                        ),
                    ) { fullWidth -> motion.slideFraction(-fullWidth * 0.085f).toInt() }
            }
        },
        popExitTransition = {
            if (bothTopLevel()) {
                fadeOut(motion.tween(SpectraMotionTokens.Fast, easing = SpectraEaseOut))
            } else {
                fadeOut(motion.tween(SpectraMotionTokens.PageExit, easing = SpectraEaseOut)) +
                    slideOutHorizontally(
                        animationSpec = motion.tween(
                            SpectraMotionTokens.PageEnter,
                            easing = SpectraEaseInOut,
                        ),
                    ) { fullWidth -> motion.slideFraction(fullWidth * 0.085f).toInt() }
            }
        },
    ) {
        composable(
            route = TopLevelDestination.HOME.route,
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://home" }),
        ) {
            LiveDashboardRoute(
                viewModel = viewModel,
                onOpenRta = { openInstrument(Instrument.RTA) },
                onOpenSpl = { openInstrument(Instrument.SPL) },
                onOpenAppSettings = openAppSettings,
                onRequestMicrophonePermission = startOrRequestInput,
            )
        }
        composable(
            route = TopLevelDestination.MEASUREMENTS.route,
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://measurements" }),
        ) {
            MeasurementsScreen(onOpenInstrument = openInstrument)
        }
        composable(
            route = TopLevelDestination.SESSIONS.route,
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://sessions" }),
        ) {
            SessionsScreen(
                onExploreInstruments = { topLevelNavigate(TopLevelDestination.MEASUREMENTS) },
                viewModel = viewModel,
            )
        }
        composable(
            route = TopLevelDestination.SETTINGS.route,
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://settings" }),
        ) {
            SettingsRoute(
                viewModel = viewModel,
                onOpenDevices = openDevices,
                onHaptic = onHaptic,
            )
        }
        composable(
            route = DEVICES_ROUTE,
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://devices" }),
        ) {
            DevicesRoute(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                backContentDescription = backLabel,
                onStartOrRequestInput = startOrRequestInput,
                onStopInput = stopInput,
                onOpenAppSettings = openAppSettings,
            )
        }
        composable(
            route = INSTRUMENT_ROUTE,
            arguments = listOf(navArgument("instrumentKey") { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "spectra://instrument/{instrumentKey}" }),
        ) { entry ->
            val instrument = Instrument.fromKey(entry.arguments?.getString("instrumentKey"))
            if (instrument == Instrument.RTA) {
                RtaRoute(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                    onStartOrRequestInput = startOrRequestInput,
                    onStopInput = stopInput,
                    onOpenAppSettings = openAppSettings,
                )
            } else if (instrument == Instrument.SPL) {
                SplRoute(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                    onStartOrRequestInput = startOrRequestInput,
                    onStopInput = stopInput,
                    onOpenAppSettings = openAppSettings,
                )
            } else if (instrument == Instrument.GENERATOR) {
                GeneratorRoute(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                    onRulerTick = onRulerTick,
                )
            } else if (instrument == Instrument.TRANSFER) {
                TransferRoute(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                )
            } else if (instrument == Instrument.IMPULSE) {
                ImpulseRoute(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                )
            } else if (instrument != null) {
                InstrumentOverviewScreen(
                    instrument = instrument,
                    onBack = { navController.popBackStack() },
                    backContentDescription = backLabel,
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
