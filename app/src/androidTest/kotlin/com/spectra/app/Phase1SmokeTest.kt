package com.spectra.app

import android.Manifest
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.Environment
import android.view.inputmethod.InputMethodManager
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText as hasTextMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.compose.ui.semantics.SemanticsActions
import com.spectra.model.MicrophoneSelection
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device validation for the real audio stack: automatic live input, the Live dashboard
 * (real RTA, SPL estimate/calibrated reading, FFT waterfall and module toggles), full RTA
 * and SPL workspaces, and the real signal generator. No audio path is mocked. Screenshots are
 * written by the instrumentation shell to /sdcard/spectra-test.
 */
@RunWith(AndroidJUnit4::class)
class Phase1SmokeTest {
    @get:Rule(order = 0)
    val microphonePermission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun primaryNavigationRevealsEverySection() {
        // RECORD_AUDIO is granted before launch. No Start tap: the Home input must auto-start.
        waitForTag("dashboard-live-toggle", timeoutMillis = 15_000)
        waitForTag("dashboard-rta-chart", timeoutMillis = 15_000)
        waitForTag("dashboard-spl-gauge", timeoutMillis = 15_000)
        waitForTag("dashboard-spectrogram-chart", timeoutMillis = 15_000)
        composeRule.onNodeWithText("LIVE").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-toggle-rta").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-toggle-spl").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard-toggle-spectro").assertIsDisplayed()
        waitForCondition(4_000, "dashboard keeps screen on") { windowKeepsScreenOn() }
        settle(500)
        capture("30-dashboard-home-primary")
        capture("43-dashboard-segmented-top")
        composeRule.onNodeWithTag("dashboard-rta-banding").performClick()
        waitForTag("dashboard-rta-band-6", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("dashboard-rta-band-12").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-rta-band-24").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-rta-band-3").performClick()
        waitForText("1/3 OCT", timeoutMillis = 5_000)

        composeRule.onNodeWithText("Analyze").performClick()
        composeRule.waitForIdle()
        waitForCondition(4_000, "keep-screen-on cleared outside dashboard") { !windowKeepsScreenOn() }
        composeRule.onNodeWithText("Measurements").assertIsDisplayed()
        composeRule.onNodeWithText("Real-Time Analyzer").assertIsDisplayed()
        settle()
        capture("02-measurements")
        capture("54-analyze-redesign")
        composeRule.onNodeWithText("Tools").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-generator-play").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-item-home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-item-measurements").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-item-sessions").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-item-settings").assertIsDisplayed()

        composeRule.onNodeWithText("Sessions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No saved sessions yet").assertExists()
        settle()
        capture("04-sessions")

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Theme").assertIsDisplayed()
        settle()
        capture("05-settings")
        capture("44-settings-cardless")
        scrollToText("AUDIO")
        waitForText("Audio I/O", timeoutMillis = 5_000)
    }

    @Test
    fun studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay() {
        waitForTag("dashboard-live-toggle", timeoutMillis = 20_000)
        waitForTag("nav-item-measurements", timeoutMillis = 10_000)
        composeRule.onNodeWithText("Tools").assertDoesNotExist()
        composeRule.onNodeWithTag("nav-generator-play").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-item-measurements").performClick()
        composeRule.waitForIdle()
        waitForText("Measurements")
        waitForText("Real-Time Analyzer")
        settle(400)
        capture("54-analyze-redesign")

        scrollToText("Real-Time Analyzer")
        composeRule.onNodeWithText("Real-Time Analyzer").performClick()
        composeRule.waitForIdle()
        waitForText("Real-Time Analyzer", timeoutMillis = 10_000)
        waitForText("LIVE SPECTRUM", timeoutMillis = 10_000)
        settle(500)
        capture("55-rta-redesign")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForCondition(8_000, "Analyze list after RTA Back") {
            hasText("Real-Time Analyzer") || hasText("SPL Meter")
        }

        scrollToText("SPL Meter")
        composeRule.onNodeWithText("SPL Meter").performClick()
        composeRule.waitForIdle()
        waitForText("SPL Meter", timeoutMillis = 10_000)
        waitForText("SOUND PRESSURE LEVEL", timeoutMillis = 10_000)
        settle(500)
        capture("56-spl-redesign")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForCondition(8_000, "primary dock after SPL Back") {
            hasText("Home") && hasText("Analyze")
        }

        composeRule.onNodeWithTag("nav-generator-play").performClick()
        composeRule.waitForIdle()
        waitForText("OUTPUT SIGNAL", timeoutMillis = 10_000)
        waitForTag("generator-play-button")
        settle(400)
        capture("57-generator-via-play")
    }

    @Test
    fun playRippleTransitionAppearsWhileOpeningGenerator() {
        waitForTag("dashboard-live-toggle", timeoutMillis = 20_000)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("nav-generator-play").performClick()
        composeRule.mainClock.advanceTimeBy(90)
        waitForCondition(5_000, "ripple transition overlay") { hasTag("nav-ripple-transition") }
        capture("58-play-ripple-transition")
        composeRule.mainClock.advanceTimeBy(380)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        waitForText("OUTPUT SIGNAL", timeoutMillis = 10_000)
        waitForTag("generator-play-button")
        waitForNoTag("nav-ripple-transition", timeoutMillis = 5_000)
    }

    @Test
    fun dashboardAutoStartsAllGraphsTogglesThemIndependentlyAndPauses() {
        // This test requires fresh app data, as the verification run uses. All three toggles start on.
        waitForTag("dashboard-live-toggle", timeoutMillis = 15_000)
        waitForTag("dashboard-rta-chart", timeoutMillis = 15_000)
        waitForTag("dashboard-spl-gauge", timeoutMillis = 15_000)
        waitForTag("dashboard-spectrogram-chart", timeoutMillis = 15_000)
        waitForCondition(4_000, "dashboard keeps screen on") { windowKeepsScreenOn() }

        // The SPL module already reads automatically on a fresh install. The ESTIMATE badge was
        // removed from the dashboard visual language per design review.
        composeRule.onNodeWithText("ESTIMATE").assertDoesNotExist()
        // Weighting/time may be inherited from the SPL workspace test (tests share persisted
        // settings); just verify the live gauge readout and its max are present.
        waitForTextContaining("MAX ", timeoutMillis = 10_000)
        // Wait until the 72-column waterfall has filled with real FFT frames.
        waitForTextContaining("72 FRAMES", timeoutMillis = 25_000)
        settle(350)
        capture("25-dashboard-live-all")

        // Hide Spectro: RTA and SPL stay live and visible.
        composeRule.onNodeWithTag("dashboard-toggle-spectro").performClick()
        waitForNoTag("dashboard-spectrogram-chart", timeoutMillis = 6_000)
        waitForTag("dashboard-rta-chart")
        waitForTag("dashboard-spl-gauge")
        settle(350)
        capture("26-dashboard-spectro-off")
        composeRule.onNodeWithTag("dashboard-toggle-spectro").performClick()
        waitForTag("dashboard-spectrogram-chart", timeoutMillis = 10_000)

        // Hide SPL: the gauge disappears while RTA and Spectro remain visible.
        composeRule.onNodeWithTag("dashboard-toggle-spl").performClick()
        waitForNoTag("dashboard-spl-gauge", timeoutMillis = 6_000)
        waitForTag("dashboard-rta-chart")
        waitForTag("dashboard-spectrogram-chart")
        settle(350)
        capture("27-dashboard-spl-off")
        composeRule.onNodeWithTag("dashboard-toggle-spl").performClick()
        waitForTag("dashboard-spl-gauge", timeoutMillis = 10_000)

        // Hide RTA: RTA disappears while SPL and Spectro remain visible.
        composeRule.onNodeWithTag("dashboard-toggle-rta").performClick()
        waitForNoTag("dashboard-rta-chart", timeoutMillis = 6_000)
        waitForTag("dashboard-spl-gauge")
        waitForTag("dashboard-spectrogram-chart")
        settle(350)
        capture("28-dashboard-rta-off")
        composeRule.onNodeWithTag("dashboard-toggle-rta").performClick()
        waitForTag("dashboard-rta-chart", timeoutMillis = 10_000)

        // Pause stops the single shared input; the plots freeze rather than fabricating frames.
        composeRule.onNodeWithTag("dashboard-live-toggle").performClick()
        waitForText("RESUME", timeoutMillis = 8_000)
        composeRule.onNodeWithText("PAUSE").assertDoesNotExist()
        waitForTag("dashboard-rta-chart")
        waitForTag("dashboard-spl-gauge")
        waitForTag("dashboard-spectrogram-chart")
        settle(400)
        capture("29-dashboard-paused")

        // Resume opens the real input again.
        composeRule.onNodeWithTag("dashboard-live-toggle").performClick()
        waitForText("PAUSE", timeoutMillis = 8_000)
        waitForTag("dashboard-rta-chart")
        waitForTag("dashboard-spectrogram-chart")

        // The compact RTA shows a frequency/dBFS crosshair only while it is being touched.
        val rtaChart = composeRule.onNodeWithTag("dashboard-rta-chart")
        rtaChart.performTouchInput { down(center) }
        waitForTextContaining("CURSOR ", timeoutMillis = 8_000)
        rtaChart.performTouchInput { up() }
        waitForCondition(5_000, "cursor released") { !hasTextContaining("CURSOR ") }

        // Banding is adjustable above SPL; RTA and Spectro both adopt the selected resolution.
        composeRule.onNodeWithTag("dashboard-rta-banding").performClick()
        waitForTag("dashboard-rta-band-6", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("dashboard-rta-band-12").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard-rta-band-24").assertDoesNotExist()
        capture("35-dashboard-rta-banding-menu")
        composeRule.onNodeWithTag("dashboard-rta-band-6").performClick()
        waitForText("1/6 OCT", timeoutMillis = 5_000)
        settle(350)
        capture("36-dashboard-rta-banding-1-6")
        composeRule.onNodeWithTag("dashboard-rta-banding").performClick()
        // Restore 1/3 octave so the downstream RTA-workspace regression still sees its baseline.
        waitForTag("dashboard-rta-band-3", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("dashboard-rta-band-3").performClick()
        waitForText("1/3 OCT", timeoutMillis = 5_000)

        // Averaging is selectable from the same settings row above SPL as None, Fast or Slow.
        // Verify Fast can be chosen, then restore the responsive None default.
        composeRule.onNodeWithTag("dashboard-rta-averaging").performClick()
        waitForTag("dashboard-rta-average-500", timeoutMillis = 5_000)
        capture("37-dashboard-rta-averaging-menu")
        composeRule.onNodeWithTag("dashboard-rta-average-500").performClick()
        waitForText("FAST", timeoutMillis = 5_000)
        settle(300)
        capture("38-dashboard-rta-averaging-fast")
        composeRule.onNodeWithTag("dashboard-rta-averaging").performClick()
        waitForTag("dashboard-rta-average-0", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("dashboard-rta-average-0").performClick()
        waitForText("NONE", timeoutMillis = 5_000)

        // SPL frequency weighting is the third setting in the same equal-column row. It drives
        // the weighted detector behind the dashboard value and persists to the SPL workspace.
        composeRule.onNodeWithTag("dashboard-spl-weighting").performClick()
        waitForTag("dashboard-spl-weight-c", timeoutMillis = 5_000)
        capture("39-dashboard-spl-weighting-menu")
        composeRule.onNodeWithTag("dashboard-spl-weight-c").performClick()
        waitForTextContaining("SPL C ", timeoutMillis = 8_000)
        settle(300)
        capture("40-dashboard-spl-weighting-c")
        composeRule.onNodeWithTag("dashboard-spl-weighting").performClick()
        waitForTag("dashboard-spl-weight-a", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("dashboard-spl-weight-a").performClick()
        waitForTextContaining("SPL A ", timeoutMillis = 8_000)
    }

    @Test
    fun rtaWorkspaceShowsRealSpectrumAndStopsCleanly() {
        // Tests share persisted state; if a prior workspace test left the dashboard paused, resume
        // it so this test exercises the auto-live path before opening the full RTA workspace.
        ensureDashboardInputRunning()
        waitForTag("dashboard-open-rta", timeoutMillis = 15_000)
        composeRule.onNodeWithTag("dashboard-open-rta").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Real-Time Analyzer").assertIsDisplayed()
        waitForText("LIVE SPECTRUM", timeoutMillis = 10_000)
        composeRule.onNodeWithText("LIVE").assertDoesNotExist()
        waitForText("1/3-octave spectrum", timeoutMillis = 10_000)
        waitForText("PEAK", timeoutMillis = 10_000)
        composeRule.onNodeWithText("Not available in this build").assertDoesNotExist()
        settle(600)
        capture("07-rta-live-bands")

        composeRule.onNodeWithText("FFT").performClick()
        waitForText("Hann FFT spectrum", timeoutMillis = 10_000)
        waitForText("PEAK", timeoutMillis = 10_000)
        settle(500)
        capture("08-rta-live-fft")

        composeRule.onNodeWithText("Stop input").performClick()
        waitForText("Spectrum is off", timeoutMillis = 10_000)
        settle(500)

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForText("RESUME", timeoutMillis = 10_000)
    }

    @Test
    fun splWorkspaceAutoReadsCalibratesMeasuresSavesAndStops() {
        // The shared input may have been stopped by the RTA workspace test earlier in the class;
        // make the dashboard live again, then open SPL without touching any workspace Start button.
        ensureDashboardInputRunning()
        waitForTag("dashboard-open-spl", timeoutMillis = 15_000)
        composeRule.onNodeWithTag("dashboard-open-spl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SPL Meter").assertIsDisplayed()
        waitForText("SOUND PRESSURE LEVEL", timeoutMillis = 10_000)
        waitForText("No active calibration", timeoutMillis = 10_000)
        waitForText("Stop input", timeoutMillis = 20_000)
        composeRule.onNodeWithText("LIVE").assertDoesNotExist()
        composeRule.onNodeWithText("Not available in this build").assertDoesNotExist()
        settle(600)
        capture("09-spl-uncalibrated")

        settle(1_000)
        scrollToText("Calibrate")
        waitForText("No active calibration")
        composeRule.onNodeWithText("Calibrate").performClick()
        waitForText("Set SPL calibration")
        waitForText("MEASURED REFERENCE · Z · FAST")
        settle(350)
        capture("10-spl-calibration-dialog")
        composeRule.onNodeWithText("Save calibration").performScrollTo().performClick()
        scrollToText("SOUND PRESSURE LEVEL")
        waitForText("CALIBRATED", timeoutMillis = 10_000)
        settle(500)
        capture("11-spl-live-calibrated")

        scrollToText("FREQUENCY WEIGHTING")
        composeRule.onNodeWithText("C").performClick()
        composeRule.onNodeWithText("Slow").performClick()
        scrollToText("SOUND PRESSURE LEVEL")
        waitForText("C-weighted · Slow", timeoutMillis = 10_000)
        composeRule.onNodeWithText("Save run").performClick()
        settle(800)
        scrollToText("SAVED RUNS")
        waitForText("Clear history", timeoutMillis = 10_000)
        settle()
        capture("12-spl-calibrated-run")

        scrollToText("CALIBRATION")
        waitForText("Calibration active")
        scrollToText("Clear calibration")
        composeRule.onNodeWithText("Clear calibration").performClick()
        waitForText("No active calibration", timeoutMillis = 10_000)
        scrollToText("SOUND PRESSURE LEVEL")
        waitForText("UNCALIBRATED", timeoutMillis = 10_000)

        scrollToText("SOUND PRESSURE LEVEL")
        composeRule.onNodeWithText("Stop input").performClick()
        waitForText("SPL meter is off", timeoutMillis = 10_000)
        settle(500)
        scrollToText("SPL Meter")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForText("RESUME", timeoutMillis = 10_000)
    }

    @Test
    fun generatorUsesRulerPlayFaderAndSettingsRouting() {
        // Output routing now lives in Settings as a form selector. Choose the phone speaker and
        // a deliberately quiet test level before opening the generator.
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        scrollToText("SIGNAL GENERATOR OUTPUT")
        waitForTag("settings-generator-output-selector", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("settings-generator-output-selector").performScrollTo().performClick()
        waitForTag("settings-generator-output-option-system", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("settings-generator-output-option-system").assertIsDisplayed()
        capture("41-settings-generator-output-selector")
        waitForText("Built-in speaker", timeoutMillis = 10_000)
        composeRule.onNodeWithText("Built-in speaker").performClick()
        waitForText("Built-in speaker", timeoutMillis = 5_000)
        settle(300)

        // The microphone is auto-running for the dashboard; output is independent of that input.
        composeRule.onNodeWithTag("nav-generator-play").performClick()
        composeRule.waitForIdle()
        waitForText("OUTPUT SIGNAL")
        waitForTag("generator-play-button")
        waitForText("Start output")
        composeRule.onNodeWithText("ACTUAL OUTPUT").assertDoesNotExist()
        composeRule.onNodeWithText("OUTPUT ROUTING").assertDoesNotExist()
        composeRule.onNodeWithText("LIVE").assertDoesNotExist()
        composeRule.onNodeWithText("IDLE").assertDoesNotExist()
        settle()
        capture("21-generator-idle")

        // Level is now a horizontal fader, driven through its accessible progress action.
        composeRule.onNodeWithTag("generator-level-slider").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-60f) }
        waitForText("−60.0", timeoutMillis = 10_000)
        settle(600)
        scrollToText("OUTPUT SIGNAL")
        composeRule.onNodeWithTag("generator-play-button").performClick()
        waitForText("Stop output", timeoutMillis = 15_000)
        waitForCondition(15_000, "generator output active") { generatorIsActive() }
        settle(700)
        capture("22-generator-live-sine")

        // A sine frequency change via the log ruler is accepted while output is active.
        composeRule.onNodeWithTag("generator-frequency-ruler").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(2f / 3f) }
        settle(500)
        scrollToText("OUTPUT SIGNAL")
        waitForText("2 kHz sine", timeoutMillis = 10_000)
        composeRule.onNodeWithTag("generator-play-button").assertIsDisplayed()
        waitForCondition(3_000, "generator remains active after tuning") { generatorIsActive() }
        scrollToText("OUTPUT SIGNAL")
        composeRule.onNodeWithTag("generator-play-button").performClick()
        waitForText("Start output", timeoutMillis = 10_000)
        waitForCondition(10_000, "generator output stopped") { !generatorIsActive() }
        settle()
        capture("23-generator-stopped")

        // Selecting a different waveform is persisted and immediately changes the summary.
        scrollToText("WAVEFORM")
        composeRule.onNodeWithText("White").performClick()
        scrollToText("OUTPUT SIGNAL")
        waitForText("White noise", timeoutMillis = 10_000)
        settle(400)
    }

    @Test
    fun microphoneSettingsPreferTopAndSwitchInput() {
        val app = composeRule.activity.application as SpectraApplication
        val inputs = app.container.devices.snapshot.value.inputs
        val expectedAutoId = MicrophoneSelection.automaticDeviceId(inputs)
            ?: error("Expected this phone to report multiple built-in microphones: $inputs")
        waitForCondition(15_000, "automatic top microphone is open") {
            val status = app.container.audioEngine.status.value
            status.isActive && status.deviceId == expectedAutoId
        }

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        scrollToText("MICROPHONE")
        waitForTag("settings-microphone-selector", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("settings-microphone-selector").performScrollTo().performClick()
        waitForTag("settings-microphone-option-auto", timeoutMillis = 5_000)
        capture("42-settings-microphone-selector")

        val other = inputs.firstOrNull { it.isBuiltInMicrophone && it.id != expectedAutoId }
        if (other != null) {
            waitForTag("settings-microphone-option-${other.id}", timeoutMillis = 5_000)
            composeRule.onNodeWithTag("settings-microphone-option-${other.id}").performClick()
            waitForCondition(10_000, "chosen microphone ${other.id} is open") {
                app.container.audioEngine.status.value.deviceId == other.id
            }
        }

        composeRule.onNodeWithTag("settings-microphone-selector").performScrollTo().performClick()
        waitForTag("settings-microphone-option-auto", timeoutMillis = 5_000)
        composeRule.onNodeWithTag("settings-microphone-option-auto").performClick()
        waitForCondition(10_000, "automatic top microphone restored") {
            app.container.audioEngine.status.value.deviceId == expectedAutoId
        }
    }

    @Test
    fun transferFunctionCapturesDualChannelH1AndTrace() {
        val app = composeRule.activity.application as SpectraApplication
        composeRule.onNodeWithText("Analyze").performClick()
        composeRule.waitForIdle()
        waitForText("Real-Time Analyzer")
        scrollToText("Transfer Function")
        composeRule.onNodeWithText("Transfer Function").performClick()
        composeRule.waitForIdle()
        waitForText("DUAL-CHANNEL H1 TRANSFER", timeoutMillis = 10_000)
        val graphReady = try {
            waitForCondition(20_000, "stereo transfer graph") { hasTag("transfer-graph") }
            true
        } catch (error: AssertionError) {
            false
        }
        if (!graphReady) {
            capture("46-transfer-dual-channel-unavailable")
            val engine = app.container.audioEngine.status.value
            val frame = app.container.audioEngine.transferSpectrum.value
            throw AssertionError(
                "Transfer graph unavailable: phase=${engine.phase}, " +
                    "running=${engine.isRunning}, channels=${engine.channelCount}, " +
                    "device=${engine.deviceId}, error=${engine.errorDetail}, " +
                    "frame=${frame?.sequence}/${frame?.binCount}",
            )
        }
        waitForCondition(20_000, "averaged dual-channel H1 frame") {
            val frame = app.container.audioEngine.transferSpectrum.value
            frame != null && frame.channelCount >= 2 && frame.binCount > 0 &&
                frame.spectraComputed >= 4
        }
        settle(1200)
        val live = app.container.audioEngine.transferSpectrum.value
            ?: throw AssertionError("No live transfer frame")
        check(app.container.audioEngine.status.value.channelCount >= 2) {
            "Expected stereo input telemetry"
        }
        check(live.binCount == live.magnitudeDb.size && live.binCount > 0)
        check(live.delayConfidence.isFinite() && live.delayMs.isFinite())
        check(live.magnitudeDb.any { it.isFinite() })
        check(live.phaseDeg.any { it.isFinite() })
        check(live.coherence.any { it.isFinite() })
        capture("46-transfer-live-h1")

        scrollToText("Capture trace")
        composeRule.onNodeWithText("Capture trace").performClick()
        waitForTextContaining("1 captured", timeoutMillis = 6_000)
        settle(350)
        scrollToText("DUAL-CHANNEL H1 TRANSFER")
        waitForText("Captured trace", timeoutMillis = 5_000)
        settle(300)
        capture("47-transfer-captured-trace")

        // Leaving the workspace releases stereo capture and restores normal mono monitoring.
        scrollToText("Transfer Function")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForCondition(8_000, "primary navigation visible after Back") {
            hasText("Home") && hasText("Analyze")
        }
        composeRule.onNodeWithText("Home").performClick()
        composeRule.waitForIdle()
        waitForCondition(12_000, "mono monitoring restored") {
            val status = app.container.audioEngine.status.value
            status.isRunning && status.channelCount == 1
        }
    }

    @Test
    fun impulseResponseCapturesIrChartAndRestoresMono() {
        val app = composeRule.activity.application as SpectraApplication
        composeRule.onNodeWithText("Analyze").performClick()
        composeRule.waitForIdle()
        waitForText("Real-Time Analyzer")
        scrollToText("Impulse Response")
        composeRule.onNodeWithText("Impulse Response").performClick()
        composeRule.waitForIdle()
        waitForText("PHASE 6 · TIME DOMAIN", timeoutMillis = 10_000)
        waitForCondition(25_000, "averaged dual-channel H1 for IR") {
            val frame = app.container.audioEngine.transferSpectrum.value
            val status = app.container.audioEngine.status.value
            status.isRunning && status.channelCount >= 2 &&
                frame != null && frame.channelCount >= 2 && frame.spectraComputed >= 4
        }
        scrollToText("Capture IR")
        composeRule.onNodeWithText("Capture IR").performClick()
        waitForTag("impulse-ir-graph", timeoutMillis = 15_000)
        settle(650)
        capture("48-impulse-response-ir.png")
        scrollToText("REFLECTIONS")
        settle(300)
        capture("49-impulse-decay-reflections.png")
        scrollToText("Recapture IR")
        composeRule.onNodeWithText("Recapture IR").performClick()
        waitForText("Compare · previous capture (thin grey)", timeoutMillis = 8_000)
        settle(500)
        scrollToText("PHASE 6 · TIME DOMAIN")
        settle(300)
        capture("50-impulse-compare")

        scrollToText("Impulse Response")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForCondition(8_000, "primary navigation visible after Back") {
            hasText("Home") && hasText("Analyze")
        }
        composeRule.onNodeWithText("Home").performClick()
        composeRule.waitForIdle()
        waitForCondition(12_000, "mono monitoring restored after IR") {
            val status = app.container.audioEngine.status.value
            status.isRunning && status.channelCount == 1
        }
    }

    @Test
    fun sessionsCreateSaveCompareExportAndPersist() {
        val app = composeRule.activity.application as SpectraApplication
        composeRule.onNodeWithText("Sessions").performClick()
        composeRule.waitForIdle()
        waitForText("No saved sessions yet")
        composeRule.onNodeWithTag("sessions-new").performClick()
        waitForTag("session-edit-name")
        composeRule.onNodeWithTag("session-edit-name").performTextReplacement("QA Room")
        composeRule.onNodeWithTag("session-edit-notes")
            .performTextReplacement("Front wall test · USB input")
        composeRule.onNodeWithTag("session-edit-save").performClick()
        composeRule.waitForIdle()
        waitForTag("session-detail-name")
        waitForText("QA Room")
        waitForText("Front wall test · USB input")
        val sessionId = runBlocking { app.container.sessions.sessions.first().single().id }
        settle(350)
        capture("51-session-detail-empty")

        // Edit the real Room notes through the UI and verify the persisted row text.
        composeRule.onNodeWithTag("session-edit").performClick()
        waitForTag("session-edit-notes")
        composeRule.onNodeWithTag("session-edit-notes")
            .performTextReplacement("Front wall test · USB input · edited")
        composeRule.onNodeWithTag("session-edit-save").performClick()
        waitForText("Front wall test · USB input · edited")

        // Capture a real H1 trace in Transfer, then save the frozen snapshot into the session.
        composeRule.onNodeWithText("Analyze").performClick()
        composeRule.waitForIdle()
        waitForText("Real-Time Analyzer")
        scrollToText("Transfer Function")
        composeRule.onNodeWithText("Transfer Function").performClick()
        composeRule.waitForIdle()
        waitForText("DUAL-CHANNEL H1 TRANSFER", timeoutMillis = 10_000)
        waitForTag("transfer-graph", timeoutMillis = 20_000)
        waitForCondition(20_000, "averaged H1 for saving") {
            val frame = app.container.audioEngine.transferSpectrum.value
            frame != null && frame.channelCount >= 2 && frame.spectraComputed >= 4
        }
        scrollToText("Capture trace")
        composeRule.onNodeWithText("Capture trace").performClick()
        waitForTextContaining("1 captured", timeoutMillis = 6_000)
        scrollToText("Save captured trace to session…")
        composeRule.onNodeWithText("Save captured trace to session…").performClick()
        waitForTag("session-picker-option-$sessionId")
        composeRule.onNodeWithTag("session-picker-option-$sessionId").performClick()
        waitForCondition(8_000, "first transfer trace persisted") {
            runBlocking { app.container.sessions.getSession(sessionId)?.traces?.size == 1 }
        }

        // The captured trace remains a frozen VM snapshot while away; save it a second time.
        scrollToText("Transfer Function")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        scrollToText("Transfer Function")
        composeRule.onNodeWithText("Transfer Function").performClick()
        composeRule.waitForIdle()
        waitForText("DUAL-CHANNEL H1 TRANSFER", timeoutMillis = 10_000)
        waitForTag("transfer-graph", timeoutMillis = 20_000)
        scrollToText("Save captured trace to session…")
        composeRule.onNodeWithText("Save captured trace to session…").performClick()
        waitForTag("session-picker-option-$sessionId")
        composeRule.onNodeWithTag("session-picker-option-$sessionId").performClick()
        waitForCondition(8_000, "second transfer trace persisted") {
            runBlocking { app.container.sessions.getSession(sessionId)?.traces?.size == 2 }
        }

        // Reopen from the library and compare both persisted traces as an overlay.
        scrollToText("Transfer Function")
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()
        waitForCondition(8_000, "primary navigation after Transfer") {
            hasText("Home") && hasText("Sessions")
        }
        composeRule.onNodeWithText("Sessions").performClick()
        composeRule.waitForIdle()
        // The opened session is remembered while switching tabs, so Sessions reopens its detail.
        waitForTag("session-detail-name")
        waitForTextContaining("2 trace(s)", timeoutMillis = 6_000)
        val traceIds = runBlocking {
            app.container.sessions.getSession(sessionId)!!.traces.map { it.id }
        }
        check(traceIds.size == 2)
        scrollToText("Select for overlay")
        composeRule.onNodeWithTag("session-trace-select-${traceIds[0]}").performClick()
        waitForCondition(5_000, "first trace selected") {
            composeRule.onAllNodesWithText("1 selected").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("session-trace-select-${traceIds[1]}").performClick()
        waitForCondition(5_000, "second trace selected") {
            composeRule.onAllNodesWithText("2 selected").fetchSemanticsNodes().isNotEmpty()
        }
        waitForTag("session-compare-chart", timeoutMillis = 6_000)
        scrollToTag("session-compare-chart")
        settle(450)
        capture("52-session-compare")

        // Export real CSV + self-contained SVG report to app external Documents.
        scrollToText("Export CSV")
        composeRule.onNodeWithTag("session-export-csv").performClick()
        waitForTag("session-export-message", timeoutMillis = 8_000)
        scrollToText("Export SVG report")
        composeRule.onNodeWithTag("session-export-svg").performClick()
        val exportDir = File(
            composeRule.activity.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
            "spectra-exports",
        )
        waitForCondition(10_000, "CSV and SVG files written") {
            val files = exportDir.listFiles()?.map { it.name }.orEmpty()
            files.any { it.endsWith(".csv") } && files.any { it.endsWith(".svg") }
        }
        val files = exportDir.listFiles()?.map { it.name }.orEmpty()
        check(files.any { it.endsWith(".csv") }) { "CSV export missing: $files" }
        check(files.any { it.endsWith(".svg") }) { "SVG report missing: $files" }
        settle(450)
        capture("53-session-export")

        // Navigate away and reopen: the session and its two immutable traces are still there.
        composeRule.onNodeWithTag("session-back").performScrollTo().performClick()
        composeRule.waitForIdle()
        waitForTag("session-card-$sessionId")
        composeRule.onNodeWithTag("session-card-$sessionId").performClick()
        composeRule.waitForIdle()
        waitForTag("session-detail-name")
        waitForTextContaining("2 trace(s)", timeoutMillis = 6_000)
        waitForCondition(5_000, "Room rows persist after navigation") {
            runBlocking {
                val detail = app.container.sessions.getSession(sessionId)
                detail != null && detail.name == "QA Room" && detail.traces.size == 2 &&
                    detail.notes.contains("edited")
            }
        }
    }

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun ensureDashboardInputRunning() {
        // Give the Activity a moment to finish its first live composition before querying; the
        // dashboard is continuously receiving real audio frames (Compose may report busy).
        SystemClock.sleep(800)
        waitForTag("dashboard-live-toggle", timeoutMillis = 15_000)
        if (hasText("RESUME")) {
            composeRule.onNodeWithTag("dashboard-live-toggle").performClick()
            waitForText("PAUSE", timeoutMillis = 15_000)
        }
    }

    private fun windowKeepsScreenOn(): Boolean =
        (composeRule.activity.window.attributes.flags and
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0

    private fun generatorIsActive(): Boolean =
        (composeRule.activity.application as SpectraApplication)
            .container.generator.status.value.isActive

    private fun waitForCondition(timeoutMillis: Long, description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + maxOf(timeoutMillis, 20_000)
        var lastError: Throwable? = null
        do {
            try {
                if (condition()) return
            } catch (error: Throwable) {
                // Compose's idling resource can time out transiently while real audio frames are
                // arriving; retry the condition before declaring the UI unresponsive.
                lastError = error
            }
            SystemClock.sleep(120)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for $description", lastError)
    }

    private fun waitForText(text: String, timeoutMillis: Long = 8_000) {
        waitForCondition(timeoutMillis, text) { hasText(text) }
    }

    private fun hasTextContaining(text: String): Boolean =
        composeRule.onAllNodesWithText(text, substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun waitForTextContaining(text: String, timeoutMillis: Long = 8_000) {
        waitForCondition(timeoutMillis, text) { hasTextContaining(text) }
    }

    private fun hasTag(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun waitForTag(tag: String, timeoutMillis: Long = 8_000) {
        waitForCondition(timeoutMillis, tag) { hasTag(tag) }
    }

    private fun waitForNoTag(tag: String, timeoutMillis: Long = 8_000) {
        waitForCondition(timeoutMillis, "no $tag") { !hasTag(tag) }
    }

    private fun scrollToText(text: String) {
        waitForCondition(20_000, "scrollable $text") {
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTextMatcher(text))
            composeRule.waitForIdle()
            true
        }
    }

    private fun scrollToTag(tag: String) {
        waitForCondition(20_000, "scrollable tag $tag") {
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
            composeRule.waitForIdle()
            true
        }
    }

    private fun hideKeyboard() {
        composeRule.activity.runOnUiThread {
            val manager = composeRule.activity.getSystemService(Context.INPUT_METHOD_SERVICE)
                as InputMethodManager
            manager.hideSoftInputFromWindow(
                composeRule.activity.window.decorView.windowToken,
                0,
            )
        }
        composeRule.waitForIdle()
        SystemClock.sleep(300)
    }

    private fun settle(extraDelayMillis: Long = 350) {
        composeRule.waitForIdle()
        SystemClock.sleep(extraDelayMillis)
        composeRule.waitForIdle()
    }

    private fun capture(name: String) {
        shell("mkdir -p /sdcard/spectra-test")
        shell("screencap -p /sdcard/spectra-test/$name.png")
        SystemClock.sleep(150)
    }

    private fun shell(command: String) {
        val descriptor: ParcelFileDescriptor =
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
            stream.readBytes()
        }
    }
}
