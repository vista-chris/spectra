# SPECTRA Phase 3 verification — SPL Meter

**App version:** `0.3.0` (versionCode 3)  
**Verified:** 2026-12-19  
**Device:** Xiaomi 24117RN76G (`tanzanite_global`), Android 16 / API 36, 1080×2400 @ 450 dpi, arm64-v8a  
**Deliverable:** [`SPECTRA-phase3-debug.apk`](../SPECTRA-phase3-debug.apk) — 31,397,863 bytes  
**SHA-256:** `D1FC239C1F363270568ABF35ED3C602AFF4AA4EACF317CE11D17F116A974B551`

The RTA (Phase 2) remains available and unchanged in its measurement conventions. Phase 3 adds a
real time-domain SPL detector on the same Oboe input stream and makes calibration an explicit,
user-visible prerequisite for every dB SPL value. Detailed measurement math is in [spl.md](spl.md);
the earlier [Phase 2 verification](phase-2-verification.md) remains historical evidence for RTA.

## 1. Delivered surface

- **Native `SplAnalyzer` in `engine/dsp`** (`spl_analyzer.hpp/.cpp`, linked through `spectra_core`):
  true Z bypass, A and C time-domain biquad cascades, Fast (125 ms) and Slow (1 s) RMS detectors,
  instantaneous peak, power-domain Fast/Slow extrema, accumulated energy Leq, elapsed time, a
  −120 dBFS floor and invalid-sample sanitisation. Runs in `EngineCore::processInput` beside the
  existing level meter and RTA. No allocation, lock, log, file or JNI in the audio callback.
- **Fitted weighting design.** For the 13 fitted sample rates (8 k, 11.025 k, 16 k, 22.05 k, 32 k,
  44.1 k, 48 k, 64 k, 88.2 k, 96 k, 176.4 k, 192 k, 384 k) the analog pole/zero prototype is fitted
  against the IEC 61672-1 analytic curve at the bilinearly warped frequencies before mapping to
  biquads. This avoids the plain bilinear design's high-frequency droop. Other rates use a plain
  bilinear prototype and set `weightingFit = 0`, which the app surfaces as a visible high-frequency
  accuracy warning.
- **Lock-free transport.** Dedicated `TripleBuffer<SplFrame>` → JNI `nativeReadSpl` into a reusable
  32-double buffer (8-double header + 3 weightings × 8 values) → `AudioEngineManager.splReading`
  (new sequences only, demand-driven at ≤20 Hz while the SPL screen subscribes).
- **Calibration.** Validated `SplCalibration` (offset = calibrator dB SPL − live Z·Fast dBFS) with
  a live reference dialog, editable calibrator level and optional note, Edit/Recalibrate and Clear.
  Persisted atomically in the existing DataStore. Out-of-range or non-live calibration is rejected.
  `SplMath.splDb` returns null without a valid calibration or at/below the floor, so the UI shows em
  dashes and **never displays dB SPL when uncalibrated**.
- **SPL workspace** (`feature/spl`): hero SPL card with calibrated/uncalibrated badge, mode summary,
  elapsed time, Max/Min/Peak/Leq, Reset, Save run, Stop input; calibration card; Z/A/C and Fast/Slow
  segmented controls; saved-runs section; Phase 3 progress footer. Honest IDLE/STARTING/ERROR/
  permission/waiting states use the existing engine action button. Icons remain the minimal Phase 1
  vocabulary; SPL actions are typographic.
- **Bounded history.** `SplRun` snapshots are saved explicitly, newest-first, max 20, via the
  versioned `SplRunCodec` in DataStore. Each snapshot keeps the calibration used for that run, so
  clearing/replacing live calibration never rewrites previous records. Room is not introduced;
  the preference payload is an interim step before Phase 7 sessions.
- **Persistence keys:** existing DataStore now also holds `spl_weighting`, `spl_time_weighting`,
  calibration fields and `spl_runs`; old preference keys and RTA settings remain intact. All new
  values tolerate missing/unknown stored data with safe defaults.
- Phase labels/roadmap/README/architecture/design system/screenshots are updated; version is
  `0.3.0` across the app, JNI/engine version string and CMake project.

## 2. Validation results (final build)

### 2.1 Native host tests — 3/3 executables, 24 cases, pass

Raw log: [`docs/evidence/phase3-host-tests.txt`](evidence/phase3-host-tests.txt)

| Executable | Result | Cases |
| --- | --- | ---: |
| `spectra_core_tests` | Passed | 7 — Phase 1 triple-buffer concurrency (400,000 updates), level meter, engine lifecycle, version 0.3.0 |
| `spectra_rta_tests` | Passed | 10 — unchanged Phase 2 RTA cases |
| `spectra_spl_tests` | Passed | 7 new SPL cases |

The seven SPL cases cover:

1. **Silence floor + invalid samples:** all 24 output levels read −120 dBFS; NaN/±Inf samples are
   sanitised and finite detector state remains bounded.
2. **Full-scale 1 kHz sine baseline (all weightings):** Z/A/C Fast/Slow ≈ −3.0103 dBFS (RMS),
   Z Leq ≈ −3.0103 dBFS, Z peak ≈ 0 dBFS; A/C peak may include the causal filter's small startup
   overshoot (asserted within 0.6 dB, not hidden by the test).
3. **Weighting references at 48 kHz:** A/C relative to Z at 20, 100, 1000, 10000 and 20000 Hz
   compared to the IEC analytic formula within ±0.22 dB. At 48 kHz the fitted design's dense-grid
   maximum residual is ≤0.066 dB.
4. **Other fitted rates and fallback disclosure:** 44.1 kHz and 96 kHz at 100/1k/10k Hz within
   ±0.22 dB; a 12,345 Hz input has `weightingFit = 0` and still produces a valid finite frame.
5. **Exponential time weighting + extrema:** after an initialised-zero 10 ms silence block, a
   125 ms step in Z mean square gives Fast = `10log10(1−e⁻¹)` = −1.9897 dB and Slow
   `10log10(1−e⁻⁰·¹²⁵)` within 0.01 dB; 125 ms of following silence decays Fast by e⁻¹; startup
   min extrema and max hold behave as documented.
6. **Leq, peak and reset:** a half-amplitude 1 kHz sine for 1 s then silence for 1 s gives
   Peak −6.02 dBFS, Fast −9.03 dBFS, Leq halved by 3.01 dB, elapsed 2000 ms; `requestReset()` then
   resets sample count, Leq, peak and extrema with a higher monotonic sequence.
7. **EngineCore integration:** stream begin publishes empty sequence 0; `processInput` publishes a
   live SPL frame; `resetSplMeasurement()` resets sample count; `markStopped()` returns empty
   sequence 0.

C++ filter responses are actually executed in the time domain by the same `SplAnalyzer` used on
Android; there are no test-only filter shortcuts. The fit-grid residual table in [spl.md](spl.md)
is a design calculation (257 log-spaced points); it is not a certified tolerance verdict.

### 2.2 JVM unit tests — 38/38 pass

Raw summary with per-suite counts: [`docs/evidence/phase3-jvm-lint-summary.txt`](evidence/phase3-jvm-lint-summary.txt)

- `:core:model` — **17 tests**: previous 10 + `SplModelTest` 7 cases covering calibration validation
  ranges/offset, note trimming, weighting codes/defaults, run codec round-trip with separators and
  Unicode in notes, malformed-line tolerance and 20-run bounds, newest-first `withSavedRun`, and
  calibrated-level helper requiring a valid offset.
- `:app` — **21 tests**: previous 16 + `SplMathTest` 5 cases covering calibrated SPL null rules
  (no/invalid calibration, at-floor), formatting with true minus/no forced plus, elapsed-time
  formatting, LAeq/LCeq/LZeq labels and timestamp zone formatting.

### 2.3 Build and lint

- `:app:assembleDebug`, `:app:assembleDebugAndroidTest` — **BUILD SUCCESSFUL**.
- `:app:lintDebug` — **BUILD SUCCESSFUL, 0 errors**. Remaining 39 warnings are all pinned
  dependency-version advisories (33 `GradleDependency`, 6 `AndroidGradlePluginVersion`); SPL
  strings with a literal IEC “61672-1” hyphen received a targeted `TypographyDashes` suppression,
  and unused provisional strings were removed.
- Installed package check: `versionName=0.3.0`, `versionCode=3`, `primaryCpuAbi=arm64-v8a`.
- Final APK digest is in [`docs/evidence/phase3-apk-sha256.txt`](evidence/phase3-apk-sha256.txt).

### 2.4 On-device Compose instrumentation — OK (4 tests)

Raw log: [`docs/evidence/phase3-instrumented-tests.txt`](evidence/phase3-instrumented-tests.txt)

```text
com.spectra.app.Phase1SmokeTest:....
Time: 48.865
OK (4 tests)
```

The suite runs against the installed `0.3.0` APK on the physical phone with the real Oboe input
stream (no mocked audio), `GrantPermissionRule` for `RECORD_AUDIO`, and fresh app data:

1. **Primary navigation** — Home → Measurements → Tools → Sessions → Settings; updated Phase 3
   copy “Sound pressure, with context.” and progress badges.
2. **Real input monitor** — Start input from Home, live telemetry, Audio I/O, Stop input.
3. **RTA** — real live 1/3-octave → FFT switch → stop (Phase 2 regression, unchanged expectations).
4. **SPL** — taps through the real screen:
   - from Home SPL card → “SPL Meter” → “SOUND PRESSURE LEVEL” → “No active calibration”;
   - Start input → LIVE → scroll to **Calibrate** → dialog “Set SPL calibration”, verified live
     “MEASURED REFERENCE · Z · FAST” shown (screenshot `16-spl-calibration-dialog.png`);
   - Save calibration with the default 94.0 dB SPL reference field and the live Z·Fast reading →
     scroll to top → wait for **CALIBRATED** (screenshot `17-spl-live-calibrated.png`);
   - scroll to controls → select **C** weighting and **Slow** time weighting → scroll top → wait for
     **“C-weighted · Slow”**;
   - tap **Save run** → scroll to **SAVED RUNS** → wait for **Clear history** (screenshot
     `18-spl-calibrated-run.png`);
   - scroll to calibration → **Clear calibration** → wait for “No active calibration” and
     **UNCALIBRATED** at the top → scroll top → **Stop input** → wait for “SPL meter is off” → Back
     to Home.
   
   This exercised real Compose clicks, scroll-to-node on the LazyColumn, text-field dialog save
   semantics, live reading arrival, state persistence and clearing. The test APK was uninstalled
   and app data cleared/re-granted after verification; the phone is left on clean defaults with
   input stopped and RECORD_AUDIO granted.

**About the calibration values in the screenshots:** the instrumentation/reference workflow used
the default `94.0` dB SPL field with the phone's actual live Z·Fast microphone reading (about
−55.4 dBFS, giving +149.4 dB offset and an A-Fast display around 89.7 dB SPL at that moment).
That is a **synthetic reference for UI/logic verification**, not a physical 94 dB acoustic
calibrator and not evidence of acoustic accuracy. Native weighting/detector tests supply the
numerical validation; no laboratory acoustic source was available. The saved run in the final
screenshot is the C-weighted Slow snapshot taken during the same synthetic-reference run.

### 2.5 Final-APK manual check — uncalibrated live state

Raw text: [`docs/evidence/phase3-device-spl.txt`](evidence/phase3-device-spl.txt)

After the instrumentation run had cleared calibration, the final `0.3.0` APK was launched by deep
link and live input started with the debug-only start extra. The on-device accessibility dump
reported:

```text
SPL Meter | SOUND PRESSURE LEVEL | C-weighted · Slow · relative | LIVE | UNCALIBRATED |
Calibration required | — | Reset | Save run | Stop input | ELAPSED | 0:04.9 | MAX | — |
MIN | — | PEAK | — | LEQ | — | … | No active calibration | … LIVE REFERENCE · Z · FAST |
−55.4 | dBFS | Calibrate
```

This confirms the key honesty rule on the real APK: live input and live Z·Fast dBFS are present,
but no SPL number or dB SPL unit appears while uncalibrated. The same state is in
`screenshots/19-spl-live-uncalibrated.png`.

Expanded-width check: with `wm size 1600x2400` and `wm density 240` (≈1067 dp wide) the final APK
showed the Phase 3 labelled navigation rail, `v0.3.0`, the SPL hero and calibration cards, controls
and saved-run card in the wide layout; see `screenshots/20-spl-tablet-expanded.png`. This is a
simulated-width check on the same physical phone, not a second device.

### 2.6 Performance / real-time path

The SPL route is text-based (no chart); frames are native 10 ms-class blocks and the Kotlin state
is read at most 20 Hz. Native `SplAnalyzer` uses fixed arrays and precomputed coefficients; the
audio callback remains allocation-/lock-/log-/JNI-free. No separate SPL gfxinfo/Perfetto trace was
recorded in Phase 3; the Phase 2 RTA frame-stat evidence in
[phase-2-verification.md](phase-2-verification.md) remains the latest frame-time smoke record.
Absence of an SPL-specific frame trace is a documentation gap, not a claim of measured frame time.

## 3. Reproducing

```powershell
# Native: Phase 3 adds spectra_spl_tests to the same CMake project
cmake -S engine/dsp -B engine/dsp/build -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build engine/dsp/build
ctest --test-dir engine/dsp/build --output-on-failure -V

# JVM, APK and lint
.\gradlew.bat :core:model:test :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:lintDebug

# On-device suite (unlock the phone on this OEM; clear app data first for the uncalibrated start)
adb install -r -t SPECTRA-phase3-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm clear com.spectra.app
adb shell am instrument -w -e class com.spectra.app.Phase1SmokeTest `
  com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner

# Deep link to the real SPL workspace; debug start is guarded by BuildConfig.DEBUG
adb shell am start -W -a android.intent.action.VIEW -d spectra://instrument/spl `
  -n com.spectra.app/.MainActivity --ez spectra_debug_start_input true
```

The previous Phase 1/2 APKs in the workspace root are historical; the Phase 3 deliverable is
[`SPECTRA-phase3-debug.apk`](../SPECTRA-phase3-debug.apk).

## 4. Limits and explicit deviations

- **Not a certified sound level meter.** Calibration is a single scalar offset captured from live
  Z·Fast dBFS and a user-entered reference dB SPL. It does not model microphone response/directivity,
  windscreen, body diffraction, temperature, or instrument class; no traceable acoustic calibrator
  or lab source was used. Disclaimers are shown in the calibration card and footer.
- **No physical acoustic validation.** Native numeric fixtures and real phone input prove math,
  time/frequency weighting, detector dynamics, API/UI wiring and real-time operation. They do not
  establish absolute SPL accuracy in pascals or a sound-level-meter class.
- **No Impulse detector.** Fast, Slow and Peak are implemented; IEC Impulse (I) and SEL/percentile
  statistics are not. “Peak” is the largest absolute weighted sample, not a Fast/Slow RMS value.
- **Sample-rate coverage.** Fitted filters exist for 13 common rates; other rates use the plain
  bilinear fallback and the app displays an accuracy notice while `weightingFit=0`. The test phone
  ran at 48.0 kHz, a fitted rate.
- **History is an interim preference payload.** Up to 20 explicit snapshots persist in DataStore;
  there is no Room database, export, multi-run comparison/edit, or automatic saving when stopping
  input. Phase 7 remains the Room/session milestone.
- **Foreground only.** The SPL detector shares the foreground-only engine lifecycle; no background
  capture or foreground service exists. Reset/Stop/history semantics are documented in [spl.md](spl.md).
- **UI coverage.** Dark theme phone + simulated tablet width were verified; a separate light-theme
  SPL visual capture, TalkBack traversal audit and haptics review were not repeated for Phase 3.
- **One benign measurement nuance.** First-block Fast/Slow detector states initialize to that
  block's mean square (no artificial ramp from zero); A/C filters start at zero state and can show a
  brief startup transient (including small peak overshoot on a tone that begins at reset). The
  detector recurrence and steady-state weighting are tested; this is a reset/startup convention.
- **No dedicated SPL frame-time trace** was captured; see §2.6.
- The instrumentation run requires fresh app data because it asserts the initial uncalibrated
  state; it clears calibration and stops input at the end.
- Lint's 39 remaining warnings are only intentionally pinned dependency-version advisories.

## 5. Evidence index

| Evidence | Location |
| --- | --- |
| Final APK digest/version | [`docs/evidence/phase3-apk-sha256.txt`](evidence/phase3-apk-sha256.txt) |
| Native host test log (core + RTA + SPL) | [`docs/evidence/phase3-host-tests.txt`](evidence/phase3-host-tests.txt) |
| JVM test/lint/build summary | [`docs/evidence/phase3-jvm-lint-summary.txt`](evidence/phase3-jvm-lint-summary.txt) |
| Instrumentation output (4 tests) | [`docs/evidence/phase3-instrumented-tests.txt`](evidence/phase3-instrumented-tests.txt) |
| Final-APK live uncalibrated SPL text | [`docs/evidence/phase3-device-spl.txt`](evidence/phase3-device-spl.txt) |
| SPL screenshots (uncalibrated, dialog, live, saved run, tablet) | [`docs/screenshots/README.md`](screenshots/README.md) |
| SPL measurement reference | [`docs/spl.md`](spl.md) |
| Phase 2 RTA reference/verification (historical, still valid) | [`docs/rta.md`](rta.md) · [`docs/phase-2-verification.md`](phase-2-verification.md) |
