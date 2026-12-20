# SPECTRA Phase 2 verification — Real-Time Analyzer

**App version:** `0.2.0` (versionCode 2)  
**Verified:** 2026-12-19  
**Device:** Xiaomi 24117RN76G (`tanzanite_global`), Android 16 / API 36, 1080×2400 @ 450 dpi, arm64-v8a  
**Deliverable:** [`SPECTRA-phase2-debug.apk`](../SPECTRA-phase2-debug.apk) — 30,896,319 bytes  
**SHA-256:** `B2D3D0352262909421F65BA211BFB91059929ED2B0EB3D5EFD15AEEA8F3E837F`

This document records what was actually built and checked in Phase 2. Phase 1 remains a historical
verification record in [phase-1-verification.md](phase-1-verification.md); the Phase 2 build still
passes its workflows. The RTA's measurement conventions and detailed design are in [rta.md](rta.md).

## 1. Delivered surface

- A real native RTA is integrated into `EngineCore::processInput` alongside the Phase 1 level meter.
  It implements periodic Hann windowing, radix-2 FFT at 2048/4096/8192/16384 sizes, 50% overlap,
  fractional-octave bands at 1/1–1/24, Z/A/C frequency-domain weighting, exponential power
  averaging (off/0.5 s/2 s), 12 dB/s peak hold with reset, a −120 dBFS floor and live config
  application without reopening the input stream.
- Fixed-capacity, lock-free `RtaFrame` triple-buffer transport and a JNI flat-buffer reader are
  independent of the Phase 1 telemetry path. The audio thread has no allocation, lock, log or JNI
  calls; the RTA poll runs on `Dispatchers.IO` only while an RTA screen subscribes.
- `RtaRoute` replaces the old RTA preview with:
  - live Bands and Hann FFT Canvas drawing on a 20 Hz–20 kHz logarithmic axis;
  - 60/90/120 dB display ranges, automatic peak readout, tap-to-place cursor with Clear;
  - `Stop input` and `Freeze`/`Resume` text actions;
  - truthful IDLE / STARTING / WAITING / ERROR / UNAVAILABLE / FROZEN states with no fabricated data;
  - View controls and Analysis controls for display, range, weighting, FFT size, averaging, band
    resolution, peak-hold switch and Reset;
  - persisted analysis settings in DataStore (atomic read-modify-write to avoid lost updates).
- Version is now `0.2.0` in the app, native core, engine fallback and status model. README,
  architecture, design system, roadmap, screenshots and evidence are updated for Phase 2.
- RTA is marked **Available** in Home/Measurements; SPL is now marked **Up next**. Icons remain
  limited to the five primary navigation glyphs plus the back arrow; RTA actions are typographic.

## 2. Validation results (final build)

### 2.1 Native host tests — 2/2 executables, 17 cases, pass

Raw log: [`docs/evidence/phase2-host-tests.txt`](evidence/phase2-host-tests.txt)

- `spectra_core_tests` — Phase 1 triple-buffer concurrency (400,000 updates), level meter math and
  ballistics, engine lifecycle, version (`0.2.0`).
- `spectra_rta_tests` — 10 cases, all pass:
  1. config packing and validation (invalid combinations rejected);
  2. a bin-centred full-scale tone reads **−3.0103 dBFS** in the tone-calibrated FFT trace, with
     Hann main-lobe shape and ENBW power check;
  3. every FFT size (2K/4K/8K/16K) uses the correct plan/bin count/hop/bin spacing/tone accuracy;
  4. band counts and honest omission below one-bin resolution, including 1/1 and 1/24 edge cases;
  5. silence floor and NaN/inf sample sanitisation;
  6. broadband-noise 1/3-octave band calibration (expected ≈ −30.95 dBFS, tolerance ±0.8 dB);
  7. exponential averaging recurrence for each time constant;
  8. peak-hold decay (0.512 dB/hop at 8K/48k) and peak reset;
  9. A/C weighting reference values (A ≈ −19.14 dB at 100 Hz; C ≈ −0.30 dB) and DC/frequency edge
     behaviour;
  10. EngineCore live reconfiguration/stop and empty-frame publication.

### 2.2 JVM tests — 26/26 pass

Raw summary: [`docs/evidence/phase2-jvm-lint-summary.txt`](evidence/phase2-jvm-lint-summary.txt)

- `:core:model` — 10 tests: theme fallback, audio-route snapshot, engine state predicates, and new
  `RtaSettingsTest` (defaults, normalization, enum native codes).
- `:app` — 16 tests: `RtaMathTest` (log-axis mapping endpoints/round trip, spectrum peak excludes
  sub-20 Hz bins and ignores peak hold, view dispatch, band/FFT cursor snap, nearest-band lookup,
  formatting, FFT labels), formatters and catalog invariants.
- Command: `.\gradlew.bat :core:model:test :app:testDebugUnitTest --no-daemon`.

### 2.3 Build and lint

- `:app:assembleDebug` and `:app:assembleDebugAndroidTest` — **BUILD SUCCESSFUL**.
- `:app:lintDebug` — **BUILD SUCCESSFUL, 0 errors**. 39 warnings remain, all dependency-update
  advisories for intentionally pinned versions (33 `GradleDependency`, 6
  `AndroidGradlePluginVersion`). Two false-positive/new-string lint warnings from
  `PluralsCandidate`/`TypographyFractions` were explicitly suppressed with `tools:ignore` on the
  affected measurement labels; no measurement string was changed.
- The final APK was copied to the workspace root after this build. Installed package check on the
  phone: `versionName=0.2.0`, `versionCode=2`, `primaryCpuAbi=arm64-v8a`.

### 2.4 On-device Compose instrumentation — OK (3 tests)

Raw log: [`docs/evidence/phase2-instrumented-tests.txt`](evidence/phase2-instrumented-tests.txt)

```text
com.spectra.app.Phase1SmokeTest:...
Time: 29.154
OK (3 tests)
```

The suite launches the real `MainActivity` with `GrantPermissionRule`, no mocked audio:

1. **Five-section navigation** — Home → Measurements → Tools → Sessions → Settings, with updated
   Phase 2 copy (`Real-time analysis, live.`), plus screenshots.
2. **Real input monitor** — starts the real Oboe stream from Home, waits for LIVE, sees a real
   −55.4 dBFS-class reading and 48.0 kHz, navigates to Audio I/O and back, stops input.
3. **RTA workspace** — from Home opens RTA, verifies “Real-Time Analyzer”, “LIVE SPECTRUM”,
   “Spectrum is off” and that “Not available in this build” is gone; clicks **Start input**, waits
   for LIVE, `1/3-octave spectrum`, `PEAK`; taps **FFT**, waits for `Hann FFT spectrum`; taps **Stop
   input**, waits for “Spectrum is off”; presses Back and returns to Home.
   This covers actual Compose click/tap input on the real UI, including the input lifecycle and
   that Stop input remains reachable while the live chart is shown.

Final captured screenshots from that run were pulled into [docs/screenshots](screenshots/README.md).
After the suite the test APK was uninstalled and app data cleared/re-granted so the phone is left
on clean default RTA settings, input stopped and permission granted.

**Test note:** one immediately preceding run after reinstall hit a transient
`No compose hierarchies found in the app` at the first Start-input click (the Activity had not
produced a compose hierarchy yet); an immediate rerun passed 3/3. This is an instrumentation launch
settle flake on the OEM, not an assertion about RTA behaviour; no app crash or native error was
present. If it recurs, add an explicit wait for the Home root before the first click.

### 2.5 Live device RTA checks

Raw final APK text: [`docs/evidence/phase2-device-rta-live.txt`](evidence/phase2-device-rta-live.txt)

A real live RTA state was captured on the final `0.2.0` APK after launching `spectra://instrument/rta`
and starting input through the debug-only extra after a normal external `pm grant`. The
`uiautomator` dump reports:

```text
Real-Time Analyzer | LIVE SPECTRUM | 1/3-octave spectrum | LIVE
48.0 kHz · 8K FFT · 1/3 octave | Stop input | Freeze | PEAK |
1.00 kHz −56.8 dBFS | CURSOR | Tap the graph to place a cursor. |
Relative dBFS · not calibrated SPL. | ANALYSIS | DISPLAY | Bands | FFT |
AMPLITUDE RANGE | 60 dB | 90 dB | 120 dB
```

`08-rta-live-bands.png` and `09-rta-live-fft.png` are the final instrumented-test screenshots from
the same APK (real bands and real Hann FFT line with live input). They were not painted fixtures.
Because these are separate live moments, levels differ between captures.

A final-APK debug-settings check (weighting A, band resolution 1/24) visibly changed the graph
title to **“A-weighted 1/24-octave spectrum”**, the metadata to `48.0 kHz · 8K FFT · 1/24 octave`,
and produced dense 1/24 bands, while clearly keeping relative dBFS copy. Raw text:
[`docs/evidence/phase2-device-rta-a-weighted.txt`](evidence/phase2-device-rta-a-weighted.txt);
capture: `11-rta-a-weighted-1-24.png`.

The final APK was also opened at simulated expanded width (`wm size 1600x2400`, `wm density 240`,
~1067 dp) and showed the labelled navigation rail, the 320 dp-tall RTA card, all controls and the
`v0.2.0` footer; see `14-rta-tablet-expanded.png`. The full-height settings capture
`10-rta-controls-tall.png` was taken with `wm size 1080x4500` to fit every control, the peak-hold
Reset, notes and phase-progress dots in one view.

### 2.6 Real-time performance smoke

Raw statistics: [`docs/evidence/phase2-framestats.txt`](evidence/phase2-framestats.txt)

A fresh 15-second window while the final APK was on the live RTA with default 1/3-octave bands:

```text
Total frames rendered: 2880
Janky frames: 0 (0.00%)
Number Missed Vsync: 0
Number Slow UI thread: 0
Number Slow bitmap uploads: 0
Number Slow issue draw commands: 0
50th percentile: 10 ms    90th: 34 ms    95th: 36 ms    99th: 38 ms
```

This is a `dumpsys gfxinfo` smoke-level frame statistic for the whole app window, not a promise of
frame-time on every phone. The old MIUI `Janky frames (legacy)` metric is inconsistent with the
modern gfxinfo fields and is not used as the pass criterion. Phase 2 did not run a Perfetto or
Macrobenchmark trace (explicitly deferred in the roadmap).

## 3. Reproducing

```powershell
# Native core + RTA host tests
cmake -S engine/dsp -B engine/dsp/build -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build engine/dsp/build
ctest --test-dir engine/dsp/build --output-on-failure -V

# JVM unit tests, build, lint
.\gradlew.bat :core:model:test :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:lintDebug

# On-device Compose suite (unlock the phone on this OEM; install both APKs)
adb install -r -t SPECTRA-phase2-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm clear com.spectra.app
adb shell am instrument -w -e class com.spectra.app.Phase1SmokeTest `
  com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner

# Debug-only live launch after granting RECORD_AUDIO (or use Start input in the UI)
adb shell am start -W -a android.intent.action.VIEW -d spectra://instrument/rta `
  -n com.spectra.app/.MainActivity --ez spectra_debug_start_input true
# If a cold deep link stays IDLE on this OEM, send the debug start to the running Activity:
adb shell am start -n com.spectra.app/.MainActivity --ez spectra_debug_start_input true
```

Debug QA extras for settings are listed in the [README](../README.md#debug-only-qa-hooks). They are
compiled only under `BuildConfig.DEBUG`, never bypass the system permission prompt and cannot set a
calibration. For a clean default app state, `pm clear com.spectra.app` then re-grant RECORD_AUDIO.

## 4. Limits, deviations and open items

- **Relative dBFS only.** No calibrated SPL, microphone sensitivity/calibration record, SPL
  time-weighting or Leq exists. A/C in the RTA is spectral weighting only. The UI repeats this.
- **No input gain trim.** The preliminary roadmap listed input gain; Phase 2 deliberately does not
  add a digital trim because Oboe/Android owns input gain here and an unlabelled trim would not be
  a calibrated instrument control. It is recorded as deferred.
- **No external ground-truth benchmark.** Validation uses deterministic native numeric fixtures
  (sines, broadband noise, weighting references) plus the real phone input path. No laboratory
  acoustic source, calibrator, external USB interface or Bluetooth device was exercised. Those
  remain Phase 3/hardware-verification work.
- **Deliberate scope exclusions** (also in [rta.md](rta.md)): sessions/trace saving, CSV/report
  export, zoom/pan, multiple user markers, user-defined bands, multichannel input selection. The RTA
  uses one tap cursor and automatic peak; Freeze is display-only.
- **Platform coverage.** The physical device is a single Xiaomi Android 16 phone at 1080×2400.
  Tablet-width checks used `wm size`/`wm density` on the same phone (not a second physical tablet);
  light-theme RTA, TalkBack traversal and exhaustive haptics were not re-captured in Phase 2. The
  RTA Compose code uses shared semantic colour/typography tokens and text readouts, but that is not
  a substitute for a dedicated accessibility/light-theme review.
- **Foreground only.** No background foreground-service capture; leaving SPECTRA or locking the
  screen stops the stream and releases the microphone, as in Phase 1. RTA depth is in-memory only.
- **Instrumentation flake.** One transient Compose-launch settle failure occurred once after
  reinstall; the immediate rerun passed 3/3 (see §2.4). The phase is verified by the final pass, not
  by hiding that retry.
- **Lint warnings** are dependency-update advisories only; no code/UX lint errors.
- Phase 1's old preview capture for RTA was removed because it is no longer what the route shows.
  Phase 1 historical docs and the old Phase 1 APK remain for traceability; the root
  `SPECTRA-phase2-debug.apk` is the Phase 2 deliverable.

## 5. Evidence index

| Evidence | Location |
| --- | --- |
| Final APK digest/version | [`docs/evidence/phase2-apk-sha256.txt`](evidence/phase2-apk-sha256.txt) |
| Native host log (core + RTA) | [`docs/evidence/phase2-host-tests.txt`](evidence/phase2-host-tests.txt) |
| JVM test/lint/build summary | [`docs/evidence/phase2-jvm-lint-summary.txt`](evidence/phase2-jvm-lint-summary.txt) |
| Instrumentation output | [`docs/evidence/phase2-instrumented-tests.txt`](evidence/phase2-instrumented-tests.txt) |
| Final APK live RTA text | [`docs/evidence/phase2-device-rta-live.txt`](evidence/phase2-device-rta-live.txt) |
| Final APK A-weighted/1/24 check | [`docs/evidence/phase2-device-rta-a-weighted.txt`](evidence/phase2-device-rta-a-weighted.txt) |
| Fresh frame statistics | [`docs/evidence/phase2-framestats.txt`](evidence/phase2-framestats.txt) |
| Screenshots (final + tablet + Phase 1 history) | [`docs/screenshots/README.md`](screenshots/README.md) |
| Measurement conventions/reference | [`docs/rta.md`](rta.md) |
