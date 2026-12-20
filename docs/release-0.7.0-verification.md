# SPECTRA 0.7.0 — Phase 5 Transfer Function + dashboard label size

**Release:** 0.7.0, versionCode 10. APK: [SPECTRA-0.7.0-debug.apk](../SPECTRA-0.7.0-debug.apk)
(33,601,713 bytes, SHA-256
`C4031942E4BF532F62967BB81B4736C204B43C1BDE818F13BE52B30A0281641B`).

## 1. Dashboard top font size (requested)

The four dashboard top segments still use the rounded attached segmented-control layout from
0.6.1/0.6.0, but their labels are reduced from Material `labelMedium` (12 sp) to **10 sp** with
0.6 sp letter spacing + SemiBold. The outer 14 dp shape, 3 dp inset, equal widths, selected dark
surface pill + outline + white text and neutral PAUSE/RESUME are unchanged. Screenshot
[43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) and fresh launch
capture [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png) are the 0.7.0
focused-navigation captures.

## 2. Phase 5 — Transfer Function delivered

The roadmapped Phase 5 is now a real, separate dual-channel path. It does **not** reuse the single-
channel `RtaFrame`, `SplReading` or their contracts.

### Native DSP (`engine/dsp`)
- New `TransferAnalyzer` (`transfer_analyzer.hpp/.cpp`) and dedicated `TransferFrame` contract.
  Stereo input: **channel 0 = reference, channel 1 = device under test**; extra channels ignore
  beyond the first two. Mono input publishes no frame (`sequence == 0`) — it never fabricates H1.
- 50%-overlap periodic Hann blocks, 2048/4096/8192/16384 FFT, exponential cross/auto-spectrum
  averaging at 500 ms or 2000 ms (configured by `TransferConfig` atomic packing).
- Real estimates per positive bin:
  - **H1 magnitude** = 20 log10(|Sxy| / Sxx) dB, Sxy = average(conj(X)·Y);
  - **wrapped phase** = atan2(Im Sxy, Re Sxy) in [−180°, +180°];
  - **ordinary coherence** = |Sxy|² / (Sxx·Syy) in [0,1];
  - **delay** = normalized cross-correlation peak of the averaged cross spectrum over
    ±FFT/4 samples via inverse FFT, with correlation confidence;
  - **optional reference alignment**: shifts the reference analysis window by the captured
    integer delay, then re-estimates averaged aligned frames. Alignment is a field toggle.
- No allocation, locks, logging or JNI inside the audio-thread `process()`; scratch arrays are
  fixed-size; requestReset is atomic and consumed at block boundaries.
- Added to `spectra_core` and to CMake's host test suite (`spectra_transfer_tests`).

### Native Android bridge
- `AndroidInputEngine.start(preferredSampleRate, requestedDeviceId, preferredChannels)`: normal
  monitoring requests 1 channel; the Transfer workspace requests **2 independent channels** on the
  selected microphone/USB device. Channel-count change reopens the stream. On failure the app
  restores mono monitoring. Existing RTA/SPL continue to see channel 0 only when stereo is active.
- `configureTransfer` / `resetTransfer` / `transferFrame` and JNI `nativeConfigureTransfer`,
  `nativeResetTransfer`, `nativeReadTransfer` (16-double header + magnitude/phase/coherence arrays).
- Native input engine remains input-only; Signal Generator output is separate.

### Kotlin / app
- `TransferSettings`, `TransferSpectrum`, `TransferReadout`, `TransferCoherenceQuality`,
  `TransferTrace` model; persisted `transfer_fft_size`, `transfer_averaging`,
  `transfer_alignment` in DataStore.
- `AudioEngineManager.transferSpectrum` is demand-driven (80 ms poll while live, idle slow poll).
  `start(..., preferredChannels)` and configure/reset methods added; existing start default = 1.
- `MainViewModel.startTransferCapture()` stops/reopens the selected input as stereo and pushes
  persisted settings; `restoreMonoAfterTransfer()` runs on leaving the workspace and restores
  ordinary mono monitoring; `updateTransferSettings`, `resetTransferAverage`,
  `captureTransferTrace`, `clearTransferTraces` exposed. A small bounded list (3) holds explicit
  captured snapshots; no fake/simulated frame is ever inserted.
- New **TransferRoute/TransferDeck** (`feature/transfer/TransferScreen.kt`), reachable from
  **Measure → Transfer Function** (also deep link key `transfer`). Phase 5 is now marked available;
  Impulse is next-up. Measurements hero/progress copy and progress indicators updated to Phase 5
  of 8.
- **Cardless Transfer workspace** with:
  - live H1 magnitude, wrapped phase and coherence plots on one shared 20 Hz–20 kHz log frequency
    axis (tap/drag picks the crosshair frequency and readout);
  - low-coherence bins drawn dim grey, caution amber, usable violet/green; coherence quality
    summary «Usable / Caution / Unreliable» based on fraction of bins ≥ 0.75;
  - estimated delay (ms and samples), cross-correlation confidence, aligned-reference note;
  - FFT-size and averaging segmented controls, alignment switch, Reset averaging, **Capture
    trace**, explicit **Captured traces** count and **Clear traces**; newest captured trace is
    overlaid as a neutral thin line on magnitude/phase for comparison;
  - unavailable/error panel instead of a graph when the input opens mono or fails, with Retry.
- **Honest built-in-microphone guard:** the test phone's built-in mic reported a 2-channel stream
  but returned identical channels (0 dB gain, coherence 1.00, zero delay all bins). The UI then
  shows **“Verify channels”** in amber and a notice that a built-in mic may be duplicated into
  both channels; it tells the user to use a stereo USB interface with independent inputs or a
  loopback path with known delay/filter before trusting the response. This avoids presenting a
  duplicated mono mic as a valid transfer measurement. The same condition is shown in screenshot 46.
- Footer states the H1 formula/conventions and that it is not a calibrated acoustic response.

## 3. Verification (targeted)

Per instruction, **no full suite was run**; only the new/touched paths were checked.

| Check | Result | Evidence |
| --- | --- | --- |
| Native `spectra_transfer_tests` (7 cases) | **PASS** | [native transfer log](evidence/release-0.7.0-transfer-native-tests.txt) |
| JVM `TransferModelTest` (3 tests) | **PASS** | [model unit log](evidence/release-0.7.0-transfer-model-unit.txt) |
| On-device `transferFunctionCapturesDualChannelH1AndTrace` | **OK (1 test), 21.490 s** | [device log](evidence/release-0.7.0-transfer-focused.txt) |
| On-device `primaryNavigationRevealsEverySection` on 0.7.0 | **OK (1 test), 27.464 s** | [navigation log](evidence/release-0.7.0-navigation-focused.txt) |

**Native test fixtures cover:** config packing/invalid rejection; mono input yields empty frame;
synthetic delayed ×0.5 gain (magnitude −6.02 dB, phase slope, delay sample estimate, coherence
>0.97, correlation >0.8); frequency-dependent two-tap filter magnitude; independent noise is
incoherent (high-coherence bins <5%, confidence <0.25); alignment removes a 57-sample delay (unit
magnitude offset 0.7 → −3.10 dB, phase ≈0°); reset clears averaging.

**Focused device test:**
1. Measure → Transfer Function; waits for the real graph after a fresh pm clear.
2. Confirms the live frame is stereo (`channelCount >= 2`, 8K FFT at 48 kHz), finite magnitude,
   phase and coherence arrays, non-zero sequence and ≥4 averaged frames.
3. Captures 46-transfer-live-h1.png (shows Verify channels warning on this built-in mic).
4. Scrolls to Capture trace, captures the live frame, sees `1 captured`; scrolls back and sees the
   thin **Captured trace** overlay; captures 47-transfer-captured-trace.png.
5. Leaves with Back, returns Home, and waits until input telemetry is running with
   `channelCount == 1` — confirming stereo capture is released and normal mono monitoring restored.

**Focused navigation test** validates the new Measurements hero copy ("Compare in and out."),
Phase 5 availability and the 10 sp dashboard top segment labels via fresh screenshot
[43](screenshots/43-dashboard-segmented-top.png) / [30](screenshots/30-dashboard-home-primary.png).

Commands:

```powershell
cmake -S engine/dsp -B .validation/dsp-host -DSPECTRA_BUILD_TESTS=ON
cmake --build .validation/dsp-host --target spectra_transfer_tests --parallel 4
.\.validation\dsp-host\spectra_transfer_tests.exe
.\gradlew.bat :core:model:test --tests 'com.spectra.model.TransferModelTest'
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb -s or5heaskjnmvqkqc shell am instrument -w -e class 'com.spectra.app.Phase1SmokeTest#transferFunctionCapturesDualChannelH1AndTrace' com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s or5heaskjnmvqkqc shell am instrument -w -e class 'com.spectra.app.Phase1SmokeTest#primaryNavigationRevealsEverySection' com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
```

## 4. Screenshots (0.7.0)

- [46-transfer-live-h1.png](screenshots/46-transfer-live-h1.png) — real 2-ch built-in capture,
  H1 magnitude/phase/coherence plots, delay/confidence, **Verify channels** warning for identical
  channels (no independent USB interface attached).
- [47-transfer-captured-trace.png](screenshots/47-transfer-captured-trace.png) — captured trace
  overlay and Captured trace legend.
- [43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) — 10 sp top labels.
- [02-measurements.png](screenshots/02-measurements.png) — Phase 5 hero and Transfer available.

## 5. Honest limitations

- **No external USB dual-channel interface or physical loopback was attached during this run.**
  The phone opened its built-in mic as 2 channels but duplicated one mic into both: the live
  transfer is exactly 0 dB/coherence 1/zero delay and is explicitly flagged "Verify channels".
  Independent USB capture, real loopback delay/filter and acoustic transfer accuracy are therefore
  **not on-device validated** in this update; the transfer math, delay sign/alignment, filter
  magnitude, coherence and reset were validated on host synthetic fixtures as required before
  exposure. The UI distinguishes incoherent/duplicated data instead of hiding it.
- No full JVM/native/instrumentation suite, lint, or tablet recapture was performed for 0.7.0.
- Channel roles are fixed (1 reference, 2 measurement); channel swapping, arbitrary input channel
  mapping and excitation from the generator are future work. Captured traces are bounded in-memory
  snapshots for this workspace, not Phase 7 Room sessions/export.
- Native calibration and acoustic accuracy are not claimed; graph dB is digital H1 magnitude.
