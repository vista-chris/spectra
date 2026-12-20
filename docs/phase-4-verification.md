# SPECTRA Phase 4 verification — Signal Generator

**App version:** `0.4.0` (versionCode 4)  
**Verified:** 2026-12-19  
**Device:** Xiaomi 24117RN76G, Android 16 / API 36, 1080×2400 @ 450 dpi, arm64-v8a  
**Deliverable:** [`SPECTRA-phase4-debug.apk`](../SPECTRA-phase4-debug.apk) — 32,509,822 bytes  
**SHA-256:** `8D3DFF918C8DC92F507E4AE15715C1B767DA32DFC18F1E11610F38349C68A1BB`

Phase 4 adds a real **native signal generator and Oboe output stream** on the Phase 1–3 foundation.
RTA and SPL remain real input instruments and their test suites still pass. Detailed algorithms,
limits and transport layouts are in [generator.md](generator.md); historical Phase 2/3 evidence
remains in [phase-2-verification.md](phase-2-verification.md) and
[phase-3-verification.md](phase-3-verification.md).

## 1. Delivered surface

- **`SignalGenerator` in `engine/dsp`:** deterministic sine, seeded white noise, normalized pink
  noise and linear/logarithmic phase-continuous looping sweeps. RMS-target digital levels, a
  0.98 FS hard sample ceiling, a 20 ms linear fade-in/out, 10 ms level smoothing, 0.45×fs frequency
  guard, input validation and fixed-size RT-safe state. New host test target
  `spectra_generator_tests`.
- **`AndroidOutputEngine` in `engine/android`:** separate Oboe output stream and supervisor,
  Oboe `setDeviceId` routing, Float output attempts (Exclusive/LowLatency 2-ch → Shared 2-ch →
  Shared 1-ch → Shared None), actual stream facts and cumulative measured RMS/peak, clipping
  count, x-run health poll, fade-then-close stop, error/disconnect restart attempts, lock-free
  settings mailbox and fixed 18-double JNI telemetry.
- **`SignalOutputManager` in `core/audio`:** demand-driven output-status StateFlow, external
  Android `AudioFocusRequest` handling (gain before start, denial/loss notices, abandon on stop),
  serialized control mutex, settings configure without stream reopen, device-change restart hint.
- **`NativeOutputEngine` JNI owner** with create/destroy/start/configure/stop/restart/read/error
  functions; `parseGeneratorTelemetry` is JVM-tested independent of the JNI runtime.
- **Models and persistence:** `GeneratorWaveform`, `SweepCurve`, `GeneratorSettings`,
  `GeneratorLimits`, `GeneratorOutputStatus`, `GeneratorNotice`, `UserPreferences.generator`.
  DataStore keys store waveform, sweep controls, frequency, level and explicit output device ID;
  `updateGeneratorSettings` is atomic and returns the persisted setting for live configure.
- **Real Generator workspace** (`feature/generator/GeneratorScreen.kt` + `GeneratorMath.kt`):
  output-signal hero with target dBFS RMS, status pill, high-level confirmation, Start/Stop;
  `ACTUAL OUTPUT` telemetry card; Sine/White/Pink/Sweep controls with numeric fields and inline
  validation; frequency/curve/sweep fields; RMS level field; radio-semantic output routing rows
  for System default and Android-reported endpoints; stream lock notice; safety/footer and
  PhaseProgress 4/8. Leaving the route or backgrounding stops output.
- **Navigation/phase:** `GeneratorRoute` wired to the existing `spectra://instrument/generator`
  route; Generator is now Available, Transfer is Up next; Tools and measurement/phase labels are
  updated to Phase 4; app/native versions are `0.4.0` consistently (including numeric version).
- **Docs/screenshots:** new [generator.md](generator.md), top-level README/architecture/design
  system/roadmap/gallery updates and generator captures 21–24.

## 2. Final validation results

### 2.1 Native host tests — 4/4 executables, 31 cases, pass

Raw log: [`docs/evidence/phase4-host-tests.txt`](evidence/phase4-host-tests.txt)

| Executable | Result | Cases |
| --- | --- | ---: |
| `spectra_core_tests` | Passed | 7 — Phase 1 foundation; numeric version 0.4.0 assertions also pass |
| `spectra_rta_tests` | Passed | 10 — Phase 2 regression |
| `spectra_spl_tests` | Passed | 7 — Phase 3 regression |
| `spectra_generator_tests` | Passed | 7 — new Phase 4 cases |

The seven generator cases execute the real host `SignalGenerator`:

1. **Validation/limits:** valid default; frequency bounds 20/20000 Hz; sweep start<end, curve,
   duration 0.1–60 s; tone ceiling −4 dBFS RMS; noise ceiling −18 dBFS RMS; min −80 dBFS;
   invalid enum/NaN/out-of-range rejection.
2. **Sine amplitude/frequency/stereo copy:** after fade, a 1 kHz −20 dBFS RMS sine measures
   0.100 RMS and ~0.1414 peak within tolerance; positive zero-crossing frequency ≈1000 Hz;
   identical L/R samples; all values finite.
3. **Fade and determinism:** first sample is zero; first 10 ms RMS is <35% of steady RMS; after
   960-sample (20 ms) fade-out on 48 kHz the generator is silent and outputs zeros; resetting a
   fresh stream reproduces the same sample sequence.
4. **Live changes:** −30→−10 dBFS level transition follows gain smoothing (not an instant jump);
   steady 2 kHz/new level reached; invalid 0 dBFS update is ignored; new frequency tracks within
   5 Hz.
5. **White/pink statistics + PSD slope:** 10 s at −24 dBFS RMS gives expected RMS (white within
   2%, pink within 4%), peak below the 0.98 ceiling, deterministic noise first samples; averaged
   RTA spectrum of white is flat within ±1.5 dB from 250–500 to 4000–8000 Hz; pink drops
   ~9.03 dB over three octaves within ±1.8 dB (measured ≈−9 dB).
6. **Sweep trajectory/continuity:** linear and logarithmic sweeps match expected frequencies in
   three 0.2 s windows within 10%; max adjacent-sample step <0.06; output remains active across
   wrap/loop.
7. **Maximum noise safety:** 20 s each of white and pink at their maximum legal −18 dBFS RMS has
   zero samples at the hard ceiling and peak below 0.8.

These are numerical host fixtures and do not claim acoustic/ear-validated speaker output. They
execute the same DSP code built for Android.

### 2.2 JVM unit tests — 54/54 pass

Raw per-suite counts: [`docs/evidence/phase4-jvm-lint-summary.txt`](evidence/phase4-jvm-lint-summary.txt)

- **core:model — 23:** existing 17 plus `GeneratorModelTest` 6 (defaults/limits, tone vs noise
  ceilings and high-level threshold, waveform-change level clamping, normalization, native codes).
- **core:audio — 3:** `GeneratorTelemetryParserTest` (explicit native state mapping, full stream
  facts/measured levels, floor/error telemetry).
- **app — 28:** existing 22 plus `GeneratorMathTest` 6 (decimal comma/true-minus parsing, editable
  numbers, frequency/level/duration formatting, waveform summaries, high-level confirmation);
  `InstrumentCatalogTest` now asserts Generator Available and Transfer Up next.

### 2.3 Build and lint

- `:app:assembleDebug`, `:app:assembleDebugAndroidTest` — **BUILD SUCCESSFUL**.
- `:app:lintDebug` — **BUILD SUCCESSFUL, 0 errors**. Remaining 39 warnings are only the pinned
  toolchain advisories (33 `GradleDependency`, 6 `AndroidGradlePluginVersion`); the one
  `PluralsCandidate` string advisory was explicitly suppressed for the numeric telemetry line.
- Installed package check: versionName `0.4.0`, versionCode `4`.
- Final APK digest/size are recorded in
  [`docs/evidence/phase4-apk-sha256.txt`](evidence/phase4-apk-sha256.txt).

### 2.4 On-device Compose instrumentation — OK (5 tests)

Final passing log: [`docs/evidence/phase4-instrumented-tests.txt`](evidence/phase4-instrumented-tests.txt)

```text
com.spectra.app.Phase1SmokeTest:.....
Time: 65.396
OK (5 tests)
```

The suite ran against the installed final `0.4.0` APK on the physical Android 16 phone with real
Oboe streams (no mocked audio), fresh app data and mic grant:

1. **Primary navigation** — Home→Measurements/Tools/Sessions/Settings; new Phase 4 progress copy
   “Test signals, safely.”
2. **Real input monitor** — Start input, LIVE telemetry, Audio I/O, Stop input (Phase 1 regression).
3. **RTA** — live 1/3-octave → FFT → stop (Phase 2 regression).
4. **SPL** — uncalibrated/live/calibration dialog/CALIBRATED → C/Slow → Save run → Clear
   calibration → UNCALIBRATED → stop (Phase 3 regression).
5. **Generator** — Tools → Signal Generator; idle/no output; sets level **−60 dBFS RMS** through
   the real Compose numeric field (keyboard hidden after input); scrolls to routing and explicitly
   selects **Built-in speaker** (radio-semantic row); Start output; waits for LIVE and actual
   route/stream-fact labels (`ROUTED TO`, `MEASURED STREAM LEVEL`); while running replaces sine
   frequency 1000→**2000 Hz** and waits for the hero summary **`2 kHz sine`** while Stop output is
   still displayed (live configure without reopening); Stop output and waits for “No output
   stream is open” + “Start output”; selects **White** and verifies summary **White noise**.
   Final screenshot captures: `21-generator-idle.png`, `22-generator-live-sine.png`,
   `23-generator-stopped.png`.

Final-run live capture `22-generator-live-sine.png` shows:

```text
OUTPUT SIGNAL · 1 kHz sine · LIVE
−60.0 dBFS RMS
ACTUAL OUTPUT
ROUTED TO: Built-in speaker
STREAM FORMAT: 48.0 kHz · 2 ch · 960-frame burst · Shared
RENDERED: 50,880 frames · 0:01.0 (the exact rendered count varies by frame timing)
MEASURED STREAM LEVEL: RMS −60.1 dBFS · Peak −57.0 dBFS
HEALTH: 0 xruns · 0 clipped samples
SIGNAL: Active
```

The measured RMS is within 0.1 dB of the −60.0 target and peak is ~3 dB higher, consistent with a
sine RMS/peak relationship. Actual burst size is the platform/Oboe-reported **960 frames** (not
the 240-frame input burst); channel count is 2, sharing mode Shared, actual rate 48.0 kHz.

### 2.5 Final-APK manual ADB end-to-end check

Raw visible-text evidence: [`docs/evidence/phase4-device-live.txt`](evidence/phase4-device-live.txt)

After the passing suite left persisted settings White noise / −60.0 dBFS RMS / Built-in speaker,
the final APK was launched by `spectra://instrument/generator`. An ADB tap on the real `Start
output` UI node (same session, phone awake) produced:

```text
White noise · LIVE · −60.0 dBFS RMS
ROUTED TO: Built-in speaker
STREAM FORMAT: 48.0 kHz · 2 ch · 960-frame burst · Shared
RENDERED: 270,720 frames · 0:05.6
MEASURED STREAM LEVEL: RMS −60.0 dBFS · Peak −55.2 dBFS
HEALTH: 0 xruns · 0 clipped samples · SIGNAL: Active
```

Peak is higher relative to RMS than a sine because white noise has a higher crest factor; the
target RMS still measures −60.0. Then Android **Home** was pressed, and after 1.3 s the generator
deep link was launched again. The UI showed **IDLE**, “No output stream is open”, and `Start
output` again — the foreground lifecycle stop worked and no hidden stream remained.

The phone's **media stream volume was 0** throughout verification to avoid disturbing the
environment. Digital generation, Oboe output and telemetry are real; perceived loudness/speaker
quality was not judged by ear. This is disclosed rather than treated as acoustic validation.

### 2.6 Expanded-width layout check

With `wm size 1600x2400` and `wm density 240` (≈1067 dp wide), the final `0.4.0` APK showed the
Phase 4 navigation rail (`PHASE 4 · SIGNAL GENERATOR`, `v0.4.0`), the full Generator workspace,
actual-output card, signal controls with White noise/−60 dBFS RMS persisted, all routing rows
with **Built-in speaker selected** after the instrumented explicit route choice, and footer.
See `docs/screenshots/24-generator-tablet-expanded.png`. This is simulated width on the same
phone, not a second device. Display was reset afterwards.

## 3. Reproducing

```powershell
# Native: Phase 4 adds spectra_generator_tests to the same CMake project
cmake -S engine/dsp -B engine/dsp/build -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build engine/dsp/build
ctest --test-dir engine/dsp/build --output-on-failure -V

# JVM, APK and lint
.\gradlew.bat :core:model:test :core:audio:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:lintDebug

# On-device suite (unlock the phone on this OEM; clear app data for fresh settings)
adb install -r -t SPECTRA-phase4-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm clear com.spectra.app
adb shell am instrument -w -e class com.spectra.app.Phase1SmokeTest `
  com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner

# Real workspace
adb shell am start -W -a android.intent.action.VIEW -d spectra://instrument/generator `
  -n com.spectra.app/.MainActivity
```

The final APK is [`SPECTRA-phase4-debug.apk`](../SPECTRA-phase4-debug.apk). Earlier phase APKs in
the workspace root are historical.

## 4. Limits, deviations and not-yet-validated paths

- **Digital stream, not acoustic output.** Levels are dBFS RMS targets, not calibrated SPL. No
  speaker/microphone frequency-response compensation, no `AUDIOFOCUS`/volume override, no
  calibrated acoustic source or external loopback interface/oscilloscope was used. Phase 3 SPL
  calibration does not automatically apply to generator output.
- **No audible/ear validation.** Phone media volume was 0; verification is native test fixtures,
  real Oboe output stream/actual format telemetry and measured cumulative digital RMS/peak.
  Device speaker/DAC distortion and perceived loudness remain unmeasured.
- **Output routing selection was device-tested on Built-in speaker; System default is also
  available.** Other routes (Earpiece, Telephony, Other in the phone's list) were not individually
  opened; handset telephony/other routes may refuse a Float media stream and will surface an
  explicit error. No USB/Bluetooth external hardware was attached.
- **Focus-loss, focus-denial and physical route-disconnect paths were not forced on device.**
  They are implemented (AudioFocusRequest with denial/loss notices; supervisor restart with
  attempts; fade-before-reopen on a route-change hint), but the recorded physical test covers
  normal Start/Stop and foreground/background stop. A lab pass with another app claiming audio
  focus and with USB/Bluetooth hot-unplug remains.
- **No dedicated xrun/clipping stress soak or Perfetto trace.** x-runs and clipped count were 0
  in the recorded streams. Maximum allowed noise/noise tests show no ceiling hits over 20 s on the
  host. Sustained high-level/long-duration device stress is not claimed.
- **High-level confirmation is unit-tested at the model/math threshold and wired to the UI**, but
  the final instrumentation flow uses −60 dBFS RMS (no confirmation) to keep the phone quiet.
  The confirmation switch itself was therefore not clicked in the final on-device run.
- **Scopes not added:** one-shot sweep trigger, arbitrary phase, EQ/response correction, WAV/file
  playback or recording, output metering integration with SPL/RTA, hot-swap route while live,
  MIDI/external automation, generator history/reports, background foreground-service output.
  Sweeps loop continuously; frequency is guarded at 0.45×actual stream rate.
- **Intermediate instrumentation flakiness:** during development, repeated Compose test attempts
  occasionally hit a test-harness synchronization exception (`performMeasureAndLayout` re-entry in
  the SPL test) or a one-off 20 s LIVE timeout in the input test; no application crash or native
  error appeared and a repeat on the same final APK passed. The recorded final run and the
  manual ADB session are green. The suite is best run on an unlocked phone with fresh app data.
- **One physical phone and simulated tablet width only.** No other ABI/OEM/output-routing behaviour
  was tested. Light-theme generator/TalkBack traversal was not separately captured.

## 5. Evidence index

| Evidence | Location |
| --- | --- |
| Final APK digest/version | [`docs/evidence/phase4-apk-sha256.txt`](evidence/phase4-apk-sha256.txt) |
| Native host test log (core + RTA + SPL + generator) | [`docs/evidence/phase4-host-tests.txt`](evidence/phase4-host-tests.txt) |
| JVM test/lint/build summary | [`docs/evidence/phase4-jvm-lint-summary.txt`](evidence/phase4-jvm-lint-summary.txt) |
| Instrumentation output (OK, 5 tests) | [`docs/evidence/phase4-instrumented-tests.txt`](evidence/phase4-instrumented-tests.txt) |
| Final-APK manual live output + Home/background stop | [`docs/evidence/phase4-device-live.txt`](evidence/phase4-device-live.txt) |
| Generator captures 21–24 | [`docs/screenshots/README.md`](screenshots/README.md) |
| Generator measurement/architecture reference | [`docs/generator.md`](generator.md) |
| Phase 3 SPL reference/verification | [`docs/spl.md`](spl.md) · [`docs/phase-3-verification.md`](phase-3-verification.md) |
| Phase 2 RTA reference/verification | [`docs/rta.md`](rta.md) · [`docs/phase-2-verification.md`](phase-2-verification.md) |
