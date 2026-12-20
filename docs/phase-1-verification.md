# Phase 1 verification

Date: 2026-12-19 (Africa/Nairobi) · SPECTRA version `0.1.0` · Phase 1 of 8

## 1. Result

**Phase 1 is verified complete within its declared scope.** The foundation builds, the design
system and adaptive shell run on a physical Android 16 phone, and the real Oboe audio input path
delivers live dBFS telemetry and actual stream facts to the UI. Later-phase instruments are
intentionally presented as explanatory previews, not simulated features.

The final runnable artifact is [SPECTRA-phase1-debug.apk](<../SPECTRA-phase1-debug.apk>)
(30,288,035 bytes).

SHA-256:

```text
76733776E0F2CE116BB952D0952E512BBBC057482F41682AFE6F043AA88573F2
```

See [APK digest](evidence/apk-sha256.txt).

## 2. Environment

| Item | Value |
| --- | --- |
| Host | Windows 11 Pro (10.0.26200), x64 |
| JDK | 21.0.13.1+2 (Temurin) |
| Gradle | 8.9 via wrapper |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| Compose BOM | 2024.10.01 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 |
| NDK | 27.2.12479018 |
| CMake (Android) | 3.22.1 |
| Oboe | 1.11.2 (Maven AAR, Prefab) |
| Test device | Xiaomi 24117RN76G (`tanzanite_global`), Android 16 / API 36, 1080×2400, 450 dpi |
| Display-page size | 4096 bytes |

The device was connected with ADB in developer mode. MIUI/HyperOS blocks installation while the
screen is locked (`INSTALL_FAILED_USER_RESTRICTED`); installs were performed with the screen
unlocked, as is normal for that OEM.

## 3. Automated checks

| Check | Command | Result |
| --- | --- | --- |
| Native host tests | `ctest --test-dir .validation/dsp-host --output-on-failure -V` | **7/7 test cases pass** — see [host-dsp-tests.txt](evidence/host-dsp-tests.txt) |
| JVM model tests | `.\gradlew.bat :core:model:test` | **7/7 pass** (ThemeMode 2, AudioRouteSnapshot 3, EngineStatus 2) |
| JVM app tests | `.\gradlew.bat :app:testDebugUnitTest` | **11/11 pass** (Formatters 7, InstrumentCatalog 4) |
| Android lint | `.\gradlew.bat :app:lintDebug` | **0 errors**, 39 version-update advisories only (GradleDependency 33, AndroidGradlePluginVersion 6) |
| Debug app build | `.\gradlew.bat :app:assembleDebug` | **SUCCESS** |
| Instrumentation APK build | `.\gradlew.bat :app:assembleDebugAndroidTest` | **SUCCESS** |
| Instrumentation execution | `.\gradlew.bat :app:connectedDebugAndroidTest` | **Not executed on this handset**: MIUI rejected the test APK with `INSTALL_FAILED_USER_RESTRICTED`; test sources compile and are ready for a standard device/emulator |

See [jvm-lint-summary.txt](evidence/jvm-lint-summary.txt) for the condensed summary. The exact
Gradle/CTest output lives in the local ignored `.validation/` folder in the workspace.

### Native core tests covered

`engine/dsp/tests/core_tests.cpp`:

1. Triple buffer basic latest-wins and load-latest semantics.
2. Triple buffer concurrent single-reader/single-writer run: 400,000 publishes, 81,070 complete
   snapshots consumed in the recorded run; every snapshot satisfied the invariant and sequence
   never regressed.
3. Level analyzer silence, 1 kHz full-scale sine (peak 0.0 dBFS, RMS ≈ −3.01 dBFS) and phase-shifted
   RMS.
4. Stereo constant input, invalid (NaN/Infinity) samples ignored, and empty-call behaviour.
5. Ballistics: 125 ms RMS averaging / 400 ms peak decay within tolerance; instant peak attack.
6. EngineCore lifecycle: Idle → Starting → Running → Error → reconnect → Idle, telemetry format,
   frames/elapsed, XRuns, restart count, floor values.
7. Version constants.

## 4. On-device verification

### 4.1 Live input path (final APK)

Permissions were granted with `adb shell pm grant com.spectra.app android.permission.RECORD_AUDIO`
and the input was started through the debug-only `spectra_debug_start_input` hook (the same engine
method a normal button tap calls). UI Automator dumps were taken after 3 seconds of live capture.

Observed on the Home monitor:

```text
LIVE | dBFS | Peak −40.1 dBFS | 48.0 kHz | Built-in microphone | Stop input
Input levels are relative dBFS, not calibrated SPL.
RMS reading in the dump: −67.9 dBFS (screenshot captured separately: −73.1 dBFS)
```

The RMS/Peak values change with real acoustic input and track the live sparkline; they are not
hard-coded. [Full Home evidence](evidence/device-home-live.txt) · [screenshot](screenshots/01-home-live.png).

Observed on the Audio I/O screen with the same final APK:

```text
LIVE · ROUTED INPUT: Built-in microphone
SAMPLE RATE 48.0 kHz · CALLBACK 240 fr · BURST 240 fr
SHARING Shared · XRUNS 0 · RECONNECTS 0 · Stop input
INPUTS 6 connected · Built-in microphone (IN USE) · CHANNELS 1 / 2 ch
SAMPLE RATES 8 / 16 / 32 / 44.1 / 48 kHz
```

[Full Audio I/O evidence](evidence/device-audio-io-live.txt) · [screenshot](screenshots/06-audio-io-live.png).

These facts come from the actual opened Oboe stream after fallback negotiation. In this run the
phone granted a Shared, 240-frame callback/burst at 48 kHz; the UI reports that rather than
claiming the initially requested Exclusive/low-burst configuration. The `IN USE` badge comes
from matching Oboe's actual device ID to Android's device inventory.

### 4.2 Permissions and foreground lifecycle

- Permission is requested only from the user action (**Enable microphone**) through the Android
  runtime-permission dialog; no automatic prompt at launch.
- Manual use of the button during device testing granted access, and the monitor transitioned to
  `LIVE`; the debug hook never bypasses the grant.
- Instrumentation of Activity lifecycle events showed that an `am start` VIEW deep link on this
  OEM can finish and recreate the Activity. The old Activity's `onStop()` ran, `onAppBackgrounded()`
  stopped the stream, and the recreated Activity's Audio I/O screen showed `IDLE`. This confirms
  the documented Phase 1 foreground-only privacy rule.
- On a normal in-app tab change the Activity is not recreated; the stream can continue while the
  app remains in the foreground.

### 4.3 Device inventory

`AudioManager.getDevices` + `AudioDeviceCallback` reported **6 input endpoints and 4 output
endpoints** on the test phone. The Audio I/O screen displayed:

- built-in input endpoints with 1 / 2 channel support and 8 / 16 / 32 / 44.1 / 48 kHz reported
  rates; the active endpoint marked `IN USE` by real device ID;
- built-in, USB, Bluetooth, wired, HDMI, telephony, line and other categories mapped to clear
  labels (USB/Bluetooth examples were not physically attached on this handset);
- one-output-per-card metadata with channels and sample-rate lists, explicitly attributed to
  Android's `AudioDeviceInfo`.

Built-in endpoint names use semantic labels (“Built-in microphone”) rather than the handset model
string; vendor product names are preserved for external equipment.

### 4.4 Deep links

All of these routes were opened with
`adb shell am start -a android.intent.action.VIEW -d spectra://… -n com.spectra.app/.MainActivity`
and verified via UI Automator text:

| URI | Observed top content |
| --- | --- |
| `spectra://home` | `SPECTRA`, `Ready when you are.`, `INPUT MONITOR` |
| `spectra://measurements` | `Measurements`, `Foundation, verified.`, `Real-Time Analyzer` |
| `spectra://tools` | `Tools`, `Audio I/O`, `Signal Generator`, `Routing stays with Android` |
| `spectra://sessions` | `Sessions`, `Your session library starts here`, `HOW SESSIONS WILL WORK` |
| `spectra://settings` | `Settings`, `Theme`, Dark / Light / System |
| `spectra://devices` | `Audio I/O`, `ACTIVE INPUT STREAM`, `INPUTS` |
| `spectra://instrument/rta` | `Real-Time Analyzer`, `Phase 2`, `Illustration · not measured data`, `Not available in this build` |

When a new VIEW intent recreates the Activity on this OEM, the engine correctly stops and the
destination opens idle; starting input again from that screen works.

## 5. Visual verification

All screenshots were pulled from the physical test phone with `adb shell screencap`.

| Screenshot | What it verifies |
| --- | --- |
| [01-home-live.png](screenshots/01-home-live.png) | Home with the real live monitor, numeric readout, trace, device name, 48 kHz, minimal icon language |
| [02-measurements.png](screenshots/02-measurements.png) | Phase progress card and instrument lineup with phase/timing badges, no dead controls |
| [03-tools.png](screenshots/03-tools.png) | Functional Audio I/O summary, upcoming Signal Generator, routing note |
| [04-sessions.png](screenshots/04-sessions.png) | Empty session state and future three-step model |
| [05-settings.png](screenshots/05-settings.png) | Theme segmented control, haptics switch, reduced-motion status, calibration disclosure |
| [06-audio-io-live.png](screenshots/06-audio-io-live.png) | Live stream facts, IN USE device and reported capabilities |
| _Phase 1 RTA preview (07) and Home idle (08) captures_ | Historical Phase 1 captures were replaced in the Phase 2 gallery: the RTA preview is now the real analyzer ([07-rta-idle.png](screenshots/07-rta-idle.png)) and Home is shown live ([01-home-live.png](screenshots/01-home-live.png)); see [Phase 2 verification](phase-2-verification.md) |
| [12-tablet-expanded-phase1.png](screenshots/12-tablet-expanded-phase1.png) | Phase 1 expanded 232 dp rail at simulated ≥1000 dp width; Measurements layout remains readable |
| [13-tablet-medium-phase1.png](screenshots/13-tablet-medium-phase1.png) | Phase 1 compact labelled 86 dp rail at simulated medium width; Tools layout |

### Adaptive layout check

With the phone physically at 1080×2400 / 450 dpi (≈384 dp wide, compact bottom dock), the
emulator-like display overrides were changed temporarily:

```powershell
adb shell wm size 1600x2400
adb shell wm density 240   # ≈1067 dp wide → expanded rail
adb shell wm density 300   # ≈853 dp wide  → medium labelled rail
# restore:
adb shell wm size reset
adb shell wm density reset
```

Both rail layouts rendered with the brand lockup/labels and kept content within the readable
max-width. The overrides were reset and verified afterwards:
`Physical size: 1080x2400`, `Physical density: 450`. The compact dock was verified in every other
screenshot.

## 6. Requirement → evidence map (Phase 1)

| Phase 1 requirement | Evidence |
| --- | --- |
| Project structure with clean separation | `settings.gradle.kts`, module map in [architecture](architecture.md); all modules compile |
| Navigation Home / Measurements / Tools / Sessions / Settings | Screens 01–06 and 08; on-device deep-link route table; instrumentation source |
| Design system, dark-first tokens, fonts | `core/designsystem`, screenshots; font files and licences under `licenses/` |
| Dashboard with branding, input/output status, sample rate, device, quick access, recent sessions, engine status | Home screenshot 01/08; live telemetry evidence; preview cards for RTA/SPL/Transfer/Impulse; session empty state |
| Audio engine foundation separate from UI | `engine/dsp` (no Android), `engine/android` adapter, host tests; live stream on phone |
| No blocking/allocation in real-time callback | Code path `onAudioReady → EngineCore::processInput → LevelAnalyzer → TripleBuffer`; host concurrency test |
| Audio stream errors, disconnect/reconnect | Native supervisor, fallback attempts and telemetry fields; compiled; error/restart counters shown in Audio I/O and Settings; physical disconnect not hardware-tested (see limitations) |
| Audio device detection | `AndroidAudioDeviceRepository` + Audio I/O screenshot in live state; 10 endpoints reported on phone |
| Audio I/O details: name, channels, rates, current rate, buffer, connection status | `06-audio-io-live.png` and UI dump; device card lists channels/rates/connection; stream summary shows rate/callback/burst/sharing |
| Animation & polish | motion tokens and components; screenshots show settled states; deep-link navigation transitions compiled; reduced-motion path in code; on-device animated frame performance not profiled (limitations) |
| Haptics | Settings toggle persists; `MainActivity`/`SpectraApp` use `performHapticFeedback` only when enabled; visual outcome not observable in screenshots |
| Settings and preferences persistence | DataStore repository, unit tests for theme fallback; Settings UI and theme segmented control on device; persistence across recreation not separately instrumented (limitations) |
| Tests and documentation | 7 native tests, 18 JVM tests, lint, on-device smoke sources, this evidence package and docs |

## 7. Deviations, limitations and honest gaps

These are not presented as verified:

1. **Physical USB / Bluetooth audio interface hot-plug and transfer-function channel independence**
   were not tested because no external interface was attached to the handset. The device
   classifier and platform inventory include USB/Bluetooth categories; the native reconnect
   supervisor is implemented and compiles but only built-in input was exercised on hardware.
2. **Instrumentation smoke suite** compiles but could not be installed on the Xiaomi handset
   (`INSTALL_FAILED_USER_RESTRICTED` for the test APK); the navigation, preview, audio start/stop
   and deep-link flows were instead verified via ADB intents, UI Automator dumps and screenshots.
   `connectedDebugAndroidTest` is expected to be usable on a standard emulator/device or CI.
3. **Light theme** is implemented with its own semantic palette and switches live in Settings, but
   the visual evidence package captures the default dark workspace only. Light-theme contrast
   polish should be checked alongside Phase 2 RTA graph work.
4. **System reduced-motion and haptics** paths compile and UI controls are exposed; no physical
   TalkBack / switch-access or accessibility-scanner audit was run. Touch targets in compact
   controls (buttons 46 dp, back/small actions 42–46 dp) should be reviewed against a 48 dp target
   during the Phase 2 toolbar pass.
5. **Animation performance** was reviewed by construction (transform/alpha-only, no per-frame JNI,
   state throttled to 20 Hz, polling only while observed) but not instrumented with Macrobenchmark
   or Perfetto on this device. The Phase 2 RTA renderer will need its own frame-time budget.
6. **Deep links via `am start` on this OEM** sometimes finish and recreate the Activity. That
   exercises the foreground-only stop policy (input becomes idle). In-app navigation is unaffected
   and the deep-link handler also supports true `onNewIntent` delivery.
7. **Dependency-update lint advisories** (newer AGP/kotlin/Compose versions exist as of the current
   date) are intentionally not applied in Phase 1; the pinned matrix is the one used for verification.
8. **Phase 2+ features** (RTA spectrum, SPL calibration/weighting, generator, transfer function,
   impulse/RT60, sessions/reports) are out of Phase 1 scope. Their preview pages intentionally state
   they are unavailable in this build.

## 8. Reproduce the checks

```powershell
# From project root. Set JAVA_HOME and ANDROID_HOME for your environment first.
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleDebugAndroidTest
.\gradlew.bat :core:model:test :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug

# Host-native DSP core
cmake -S engine/dsp -B .validation/dsp-host -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build .validation/dsp-host
ctest --test-dir .validation/dsp-host --output-on-failure -V

# Install and launch (unlocked Android device/emulator)
adb install -r -t .\SPECTRA-phase1-debug.apk
adb shell am start -n com.spectra.app/.MainActivity

# Demo deep links
adb shell am start -a android.intent.action.VIEW -d spectra://devices -n com.spectra.app/.MainActivity
adb shell am start -a android.intent.action.VIEW -d spectra://instrument/rta -n com.spectra.app/.MainActivity
```

For automated live capture on a debug build, grant `RECORD_AUDIO` and pass
`--ez spectra_debug_start_input true` to `am start`; the extra is ignored in release builds and
does not bypass permission.

## 9. Phase 1 exit checklist

- [x] Gradle multi-module foundation and clean dependency boundaries
- [x] Dark-first design system with light/system option, bundled typography, original identity
- [x] Adaptive bottom-dock / labelled-rail shell and five-section navigation
- [x] Dashboard with real live input state, sample rate, connected audio, quick access and session empty state
- [x] Independent C++17 DSP core with host tests
- [x] Real Oboe input adapter with low-latency fallback, telemetry, error/restart handling and foreground-only lifecycle
- [x] Android device discovery, hot-plug callback, Audio I/O details screen
- [x] Honest previews for later-phase instruments; no simulated measurements
- [x] Preferences and settings; minimal icon policy; motion tokens and reduced-motion handling
- [x] Unit, native and build verification; on-device evidence; documented limitations and Phase 2 handoff
- [ ] Phase 2 RTA — **next phase, not part of this gate**

**Verdict: Phase 1 foundation accepted; proceed to Phase 2 with the caveats in §7.**
