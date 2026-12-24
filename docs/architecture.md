# SPECTRA architecture

Release 0.5.2 · Graph-first Live dashboard with SPL weighting and screen-awake on the Phase 4 engine foundation (Phase 1–4 real instruments)

## 1. Goals and constraints

SPECTRA must stay accurate and stable under real-time audio load while its UI remains a normal,
disposable Compose layer. The architecture therefore enforces three independent concerns:

1. **Audio I/O** — Android/Oboe or, later, desktop audio backends open devices and deliver buffers.
2. **DSP/engine state** — platform-neutral C++ code analyses blocks and publishes immutable
   snapshots. It never knows about Activities, Compose or Kotlin.
3. **Presentation and persistence** — Kotlin/Compose observes throttled state; DataStore holds
   preferences. Future Room storage belongs in the data layer, not in the audio path.

Phase 1 built the real-time-safe buffers, engine state machine, level analyser, device inventory
and design vocabulary. Phase 2 added an independent lock-free frame path for a real
Hann-windowed FFT/fractional-octave RTA, the Compose canvas, live controls and persisted
analysis settings. Phase 3 added a third frame path for a calibrated, time-domain SPL detector
(`SplAnalyzer`), bounded saved runs and calibration storage. Phase 4 adds a real **output** path:
platform-neutral `SignalGenerator` DSP plus a separate Oboe output adapter and app focus/lifecycle
control. Calibration stays in the app, never in the audio callback or DSP core; generator levels
are digital dBFS only. The DSP algorithms stay platform-neutral and reusable by future desktop
adapters. See [rta.md](rta.md), [spl.md](spl.md) and [generator.md](generator.md).

## 2. Module map and dependency rule

```text
┌────────────────────────────────────────────────────────────────────┐
│ :app                                                                │
│ MainActivity · SpectraApp (adaptive shell + navigation)             │
│ MainViewModel · feature screens · app UI components                 │
└───────┬──────────────────┬─────────────────────┬────────────────────┘
        │                  │                     │
        ▼                  ▼                     ▼
┌───────────────┐  ┌───────────────┐   ┌────────────────────┐
│ :core:model   │  │ :core:data    │   │ :core:audio        │
│ pure Kotlin   │◄─│ DataStore     │   │ Device repository  │
│ domain types  │  │ preferences   │   │ AudioEngineManager │
└───────▲───────┘  └───────────────┘   │ NativeInputEngine  │
        │                               └───────┬────────────┘
        │                                       │ JNI + CMake
┌───────┴───────────────┐              ┌────────▼───────────────────┐
│ :core:designsystem    │              │ engine/android (C++)        │
│ theme · fonts · UI    │              │ AndroidInputEngine + JNI    │
└───────────────────────┘              │ Oboe 1.11.2 prefab           │
                                       └────────┬───────────────────┘
                                                │ static link
                                       ┌────────▼───────────────────┐
                                       │ engine/dsp  spectra_core    │
                                       │ C++17 · no Android/JNI/UI   │
                                       └────────────────────────────┘
```

| Module | Type | Responsibility | Allowed dependencies |
| --- | --- | --- | --- |
| `:app` | Android application | Activity, Navigation Compose graph, adaptive shell, screens, `MainViewModel`, manual DI container | all `:core:*` modules |
| `:core:designsystem` | Android library | Tokens, typography, reusable Compose components, minimal icons | `:core:model`, Compose, core-ktx |
| `:core:model` | Kotlin JVM | `AudioDevice`, `AudioRouteSnapshot`, `EngineStatus`, RTA/SPL types, `GeneratorSettings`/limits, `GeneratorOutputStatus`, `GeneratorNotice`, `ThemeMode`, `UserPreferences` | none |
| `:core:data` | Android library | `UserPreferencesRepository` on Preferences DataStore, including atomic RTA/SPL/Generator settings, validated calibration, bounded runs and Generator route ID | `:core:model`, DataStore, coroutines |
| `:core:audio` | Android library | `AndroidAudioDeviceRepository`, `AudioEngineManager` (input telemetry/RTA/SPL flows), `SignalOutputManager` (output status + audio focus), JNI owners; native CMake build | `:core:model`, Oboe prefab, coroutines |
| `engine/dsp` | CMake static library | `EngineCore`, `LevelAnalyzer`, `RtaAnalyzer`, `SplAnalyzer`, `SignalGenerator`, `TripleBuffer`, `AudioFormat`, version | C++ standard library only |
| `engine/android` | CMake shared library | Oboe input/output adapters and supervisors, JNI bridge; links `spectra_core` | `spectra_core`, Oboe, libc++_shared |

**Rules**

- UI never includes native headers or calls JNI directly; only `:core:audio` owns the bridge.
- `:core:model` has no Android or Compose dependency and is safe for future desktop/shared use.
- The C++ core cannot include `<android/...>`, `<jni.h>` or `<oboe/...>`.
- Data flows upward as immutable values; commands flow downward through explicit methods.
- `:app` wires dependencies manually in `AppContainer`; no DI framework/service locator hides the
  graph.

## 3. Real-time audio path

### 3.1 Data flow

```text
Oboe high-priority callback thread
  AndroidInputEngine::onAudioReady(stream, float* data, numFrames)
      └─ EngineCore::processInput(data, frames, channels, sampleRate)
            ├─ LevelAnalyzer::process(...)                 [no allocation, no locks]
            ├─ atomic counters + smoothed readings
            ├─ TripleBuffer<EngineTelemetry>::publish()    [lock-free, wait-free]
            └─ RtaAnalyzer::process(...)                   [FFT only at hop boundaries]
                  ├─ PSD → weighting² → power average → tone-calibrated bins
                  ├─ fractional-octave PSD integration → band levels/peak hold
                  └─ TripleBuffer<RtaFrame>::publish()      [separate single-writer buffer]
            └─ SplAnalyzer::process(...)                   [every block, fixed biquads]
                  ├─ Z bypass / A and C time-domain biquads (all three concurrent)
                  ├─ Fast/Slow RMS, peak, min/max, Leq, elapsed
                  └─ TripleBuffer<SplFrame>::publish()      [separate single-writer buffer]

Kotlin polling coroutine on Dispatchers.IO (only while observed)
  NativeInputEngine.nativeReadTelemetry(handle, DoubleArray(16))
      └─ EngineCore::telemetry() → TripleBuffer::loadLatest()
      └─ JNI copies 16 doubles into a caller-owned array
  AudioEngineManager.status: StateFlow<EngineStatus>   [20 Hz live / 4 Hz idle]
      └─ MainViewModel.uiState: StateFlow<SpectraUiState>  [combine + levelHistory]
          └─ Compose screen (Home / Audio I/O / Settings)

RTA-only coroutine on Dispatchers.IO (observed by RtaRoute; WhileSubscribed 5 s)
  NativeInputEngine.nativeReadRta(handle, reusable DoubleArray) → RtaSpectrum
      └─ AudioEngineManager.rtaSpectrum: StateFlow<RtaSpectrum?>  [new sequences, ≤20 Hz]
          └─ RtaRoute (freeze/cursor/range UI state) → RtaChart Canvas / readouts

SPL-only coroutine on Dispatchers.IO (observed by SplRoute; WhileSubscribed 5 s)
  NativeInputEngine.nativeReadSpl(handle, reusable DoubleArray(32)) → SplReading
      └─ AudioEngineManager.splReading: StateFlow<SplReading?>  [new sequences, ≤20 Hz]
          └─ SplRoute applies the persisted SplCalibration (Kotlin) → dB SPL UI / saved runs
```

The audio callback is separated from `Kotlin` by design. There is no callback into the JVM, no
`SharedFlow`, no coroutine and no Binder call on the real-time thread.

### 3.2 Triple buffer contract

`spectra::TripleBuffer<T>` is a single-writer / single-reader lock-free mailbox for the newest
value:

- writer owns one slot; reader owns one slot; both exchange a third slot through a 32-bit atomic;
- the writer never waits for the reader and may drop stale snapshots (latest value wins);
- the reader never sees a partially written snapshot;
- `publish`, `consume` and `loadLatest` do no allocation and take no locks;
- lifecycle rules ensure the control path only publishes while no data callback can run.

Phase 1 uses one instance for telemetry. Phase 2 adds an independent `TripleBuffer<RtaFrame>`
(up to 8191 bins + 256 bands, active counts in the header) for RTA frames. Phase 3 adds a third
`TripleBuffer<SplFrame>` for the calibrated-SPL detector inputs. Using separate buffers keeps the
high-rate telemetry monitor independent from the heavier spectrum hand-off and from the SPL
detector. The host test publishes 400,000 snapshots while a reader consumes them and checks an
invariant on every consumed value (no torn values, no sequence regression).

### 3.3 Level analyzer (Phase 1 monitor, not SPL)

`LevelAnalyzer` computes:

- peak = maximum absolute sample in the block;
- RMS power = mean of squared samples over the interleaved block;
- RMS smoothing: one-pole low-pass on linear power with τ = 125 ms (a familiar “Fast” meter feel);
- peak hold: linear decay with τ = 400 ms, instant attack;
- non-finite samples are ignored;
- output floor is −120 dBFS; silence is reported as −120/`−∞`, never as a made-up finite reading.

These are **relative dBFS** measurements of the raw input. They are not dB SPL, not frequency
weighted and not calibrated. The UI repeats that distinction wherever levels are shown.

### 3.4 Audio callback rules

`AndroidInputEngine::onAudioReady` and everything below it must remain:

- allocation-free (no `new`, `std::vector`, `std::string`, `std::function`);
- lock-free (no `std::mutex`, no waiting on another thread, no JNI);
- log-free and file/network-free;
- bounded in work: O(samples) metering; at hop boundaries a bounded N-point radix-2 FFT and
  O(active bins + bands) aggregation; per sample three SPL weighting paths and scalar detectors;
  no unbounded queues. Large tables are precomputed in the `RtaAnalyzer` constructor; SPL biquad
  coefficients are prepared when the sample rate becomes known; configuration changes only clear
  bounded buffers.

All stream setup, fallback, stop and reconnect work happens on control threads
(`AudioEngineManager`'s IO dispatcher and the native supervisor), never in the callback.

### 3.5 RTA analyzer and frame protocol (Phase 2)

`RtaAnalyzer` (in `engine/dsp`) is owned by `EngineCore` and runs after the level meter on the same
input blocks. It keeps a sliding history, runs a periodic-Hann radix-2 FFT at 50% overlap only
when a complete frame is available, and publishes an immutable `RtaFrame` at that boundary. The
analysis conventions are detailed in [rta.md](rta.md):

- tone-calibrated FFT trace (`PSD × ENBW`, full-scale bin-centred sine ≈ −3.01 dBFS);
- PSD integration for fractional-octave bands so broadband noise is not inflated by ENBW;
- exact geometric band centres/edges, omitting bands narrower than one FFT bin or outside
  20 Hz–Nyquist limits;
- frequency-domain IEC A/C weighting, power-domain exponential averaging, 12 dB/s peak hold,
  −120 dBFS floor and invalid-sample sanitisation.

`RtaConfig` (FFT size, band fraction, averaging ms, weighting, peak hold) is packed into one
`uint32_t`. `EngineCore::configureRta` validates and stores it atomically; the audio thread applies
a changed config at its next block, clears bounded history/average/peak state and waits for the
next complete frame. No stream reopen is required. View choice (bands/FFT), range, cursor and
freeze are presentation state and never touch the audio thread.

`EngineCore::rtaFrame` is the single-reader load for the newest frame; an empty frame has sequence
0 (stopped, reset, or waiting for samples). JNI `nativeReadRta` packs a 16-double header plus
spectrum/peak arrays and band/peak/centre arrays into a caller-provided reusable double array.
`AudioEngineManager` validates the counts and emits a new `RtaSpectrum` only when the native
sequence changes. `RtaRoute` subscribes only while visible; `WhileSubscribed(5 s)` stops the poll
loop after leaving. All input monitoring, including RTA computation while the stream runs, remains
foreground-only in Phase 2.

### 3.6 SPL analyzer, calibration and frame protocol (Phase 3)

`SplAnalyzer` (in `engine/dsp`) is owned by `EngineCore` and runs on every input block after the
level meter. Its conventions are detailed in [spl.md](spl.md):

- Z is a true bypass; A and C are cascaded time-domain biquads on channel 0. For 13 common sample
  rates the analog pole/zero prototype is fitted at bilinear-warped frequencies against the IEC
  61672-1 analytic magnitude, then bilinear-transformed and normalized to 0 dB at 1 kHz. Other
  rates use the plain bilinear prototype and publish `weightingFit = 0` for a UI accuracy notice.
- Z, A and C all run simultaneously. Fast (125 ms) and Slow (1 s) RMS detectors, instantaneous
  weighted peak, power-domain extrema, energy-average Leq, elapsed time and a −120 dBFS floor are
  published in a fixed `SplFrame`. The first post-reset block initializes the Fast/Slow states to
  that block's mean square; all following samples use the exact exponential recurrence.
- The detector is calibration-free and emits **relative dBFS only**. The app computes
  `offsetDb = calibratorLevelDbSpl − measuredZFastDbFs` and applies it in Kotlin to levels for the
  selected weighting/time. Without a valid `SplCalibration`, `SplMath.splDb` returns null, so the
  UI shows em dashes and never labels uncalibrated data as dB SPL. Calibration never enters the
  native core or audio thread.

`EngineCore::splFrame` is the single-reader load; `resetSplMeasurement()` sets an atomic request
consumed at the start of the next block (Leq, extrema, peak, elapsed and filter state reset, while
the sequence stays monotonic). Stream lifecycle methods call `resetForStream()` and publish an
empty sequence-0 frame while no callback is live. JNI `nativeReadSpl` packs a fixed 32 doubles:
an 8-value header `{sequence, sampleRate, elapsedMillis, sampleCount, floorDb, weightingFit,
weightingCount, 0}` then 8 values for each of Z, A, C:
`{fastDb, slowDb, fastMaxDb, slowMaxDb, fastMinDb, slowMinDb, peakDb, leqDb}`.
`AudioEngineManager.parseSpl` validates the header/count and emits a new `SplReading` only when
the sequence changes (null on empty); `SplRoute` subscribes only while visible
(`WhileSubscribed(5 s)`). The native SPL computation still runs while input is live, but frames
are not parsed/copied when no SPL screen is open.

### 3.7 Signal generator and output adapter (Phase 4)

Phase 4's output path is deliberately **not** in `EngineCore`'s input callback. It has its own
`SignalGenerator` instance, `AndroidOutputEngine`/Oboe stream and supervisor thread; only the
platform-neutral generator DSP is shared as a library. No mutable audio state is shared between
the input and output callbacks.

`SignalGenerator` generates mono interleaved output in `process(out, frames, channels)`:
seeded white noise (xorshift64*, unit-RMS normalized), pink noise (Paul Kellet filter, normalized
to unit RMS), phase-continuous sine and phase-continuous linear/logarithmic looping sweeps.
`levelDbFsRms` is a digital RMS target: sine/sweep amplitude is RMS gain × √2; noise is already
unit-RMS. Allowed ceilings are −4 dBFS RMS for deterministic tones and −18 dBFS RMS for noise;
a per-sample ±0.98 FS guard is the last resort. A 20 ms linear envelope handles fade-in and
fade-out; level changes use a 10 ms one-pole amplitude smoother; waveform changes retrigger a
short fade-in. Invalid settings are ignored. The detailed definitions and host tests are in
[generator.md](generator.md).

Control and audio threads share only atomics and a single-writer/single-reader
`TripleBuffer<SignalSettings>`. `start` publishes settings, opens and starts Oboe; the callback
loads newest settings each block (no reopen). `stop` sets a stop request and the callback runs the
fade-out; the control thread waits for a `silenceReached` atomic before calling stream stop/close.
The callback is mutex-, allocation-, log- and JNI-free. `AndroidOutputEngine` publishes an
18-double JNI telemetry array covering actual sample rate/channels/frames-per-burst/callback
frames, frames rendered/elapsed, xruns, Oboe error, restarts, exclusive/shared, actual device ID,
signal active, clipped samples and cumulative measured peak/RMS. The actual format comes from the
opened stream, never from advertised endpoint capabilities.

Output stream attempts are Exclusive/LowLatency 2-ch, Shared/LowLatency 2-ch, Shared/LowLatency
1-ch, then Shared/None 2-ch. `deviceId=0` uses Android's default; a positive Android-reported
output ID is passed via Oboe `setDeviceId`. The supervisor handles disconnect/error and
`requestRestart` hints: a route-change hint first requests a fade and closes, then retries the
same preferred rate/device up to three times with backoff. A route change initiated by the user is
impossible while live (UI locked); hardware disconnects/errors are reported from real Oboe
results. `SignalOutputManager` in `:core:audio` owns Android `AudioFocusRequest` (USAGE_MEDIA/
CONTENT_TYPE_MUSIC): gain before open, denial notice/no start, abandon on stop, visible notice and
stop on any focus loss.

The app exposes `MainViewModel.generatorStatus` / `generatorNotice`; these are separate from the
input `EngineStatus`. The Generator screen locks waveform, sweep, level and route while live but
allows live sine frequency changes. Output continues across workspace navigation and while the
Activity is backgrounded; the bottom dock play button changes to a stop control while active and
stops the generator from any top-level page. `MainActivity.onStop()` only releases microphone
input. The nine Generator DataStore keys are listed in [generator.md](generator.md) and are
updated atomically by the repository; invalid text is never pushed to the native engine.

### 3.8 Live dashboard, auto-start and Spectrogram (release 0.5.2)

The Home destination is now `feature/dashboard/LiveDashboardScreen.kt` instead of the Phase 1
Home monitor stack. It is a presentation/orchestration layer over the existing engines and adds
no new audio engine:

- `LiveDashboardRoute` observes `uiState` and `preferences` as Compose state, while it
  **collects `rtaSpectrum` and `splReading` directly in two `LaunchedEffect(Unit)` coroutines**
  rather than duplicating them as route-level `collectAsState`. Each new RTA frame updates the
  latest frame and appends to the in-memory `SpectrogramHistory`; SPL UI updates are coalesced
  to ~120 ms so the 20 Hz polling of both engines does not recompose both heavy graph panels at
  up to 40 Hz. The RTA subscription remains active even if the RTA panel is hidden, so Spectro
  keeps filling. The dashboard configures the native RTA from persisted settings; for
  fractional-octave bandings ≥1/6 it uses a local 16K FFT override (`dashboardRtaSettings`) so
  fine bands are resolved, without persisting that override over the workspace FFT setting.
- **Automatic input start** lives in `SpectraApp`, not the dashboard composable alone:
  `LifecycleEventEffect(ON_START)` calls `refreshMicrophonePermission()` and, when granted,
  `viewModel.startMonitoring()`; `LaunchedEffect(Unit)` requests the normal Android
  `RECORD_AUDIO` permission once per Activity instance when missing. There is still no bypass of
  Android permission. `MainActivity.onStop` remains the foreground-only stop path. The old
  workspace manual Start/Stop controls remain for deliberate pauses.
- `DashboardSpl.from(frame, settings, calibration)` in `core:model/Dashboard.kt` converts the
  already-computed native weighted detector reading to the dashboard value. A valid Phase 3
  `SplCalibration` supplies the offset (`calibrated=true`); otherwise a fixed
  `ESTIMATE_OFFSET_DB=120` reference produces an uncalibrated estimate (`calibrated=false`).
  **0.5.1 removes the visible `ESTIMATE` badge at the user's request**; the estimate remains in
  the accessibility description and is never written to calibration storage. The full SPL
  workspace keeps its calibration/runs gate. The dashboard SPL UI is a compact horizontal line
  with threshold colour regions, not the old semicircular gauge.
- `feature/dashboard/SpectrogramMath.kt` is pure Kotlin: `sample(RtaSpectrum, bandFraction)` maps
  the current tone-calibrated FFT line into fractional-octave log bands spanning **20 Hz–20 kHz**
  (peak-preserving with nearest-bin fallback and Nyquist floor). `bandRows` returns 10/30/60/120/
   10/30/60 rows for the offered 1/1, 1/3 and 1/6 (0.6.1 removed 1/12 and 1/24); `SpectrogramHistory.bandFraction`/`rowCount` carries the
  geometry and `append` starts a fresh history when banding changes. `append` keeps a bounded
  72-frame history; `argbFor`/`intensity` implement the green→yellow→red traffic-light palette.
  `smoothPixels` bilinearly interpolates 256×144 pixels across frequency bands and time frames
  with an outer 2.5 % alpha feather; the chart reuses one bitmap. `rowAgeFromNewest` gives 0 for
  the newest frame; newest is drawn at the bottom so older rows move upward. Both graphs share
  `RtaMath.frequencyToFraction` 20 Hz–20 kHz plot insets and tick labels (31…16k). The history
  is UI state (not persisted) and is cleared on process recreation.
- `DashboardSettings` (RTA/SPL/Spectro booleans, defaults true) lives in `UserPreferences`;
  `UserPreferencesRepository.setDashboardModuleEnabled` is a single DataStore edit. The four
  equal-weight top actions are RTA/SPL/SPECTRO toggles plus Pause/Resume (same action style, 40 dp
  height, accent icon/text when enabled, neutral when hidden). Hidden modules are display-only;
  all three can be hidden without stopping shared input (plain message row). Pause stops the one
  input and freezes plots; Resume restarts. **No dashboard brand header/status pill/LIVE word and
  no PAUSED label** — Pause→Resume text and frozen plots are the cue.
- **0.5.1 visual system:** the dashboard is cardless/borderless — no `SpectraCard` wrappers,
  transparent Canvas plots on the background, theme-aware grid/axis. Interactive accent is
  CamLink-like warm gold (`SpectraAccent=#F5B85C`, strong `#E2A84A`, bright `#FFD596`) including
  app theme primary/containers, launcher mark and background-less `↗ OPEN` actions. Green/yellow/
  red remain measured-data only (`SpectraAudioGreen/Yellow/Red`); `DashboardAudioColors`
  centralizes RTA thresholds. BANDS/AVG labels and selected values use the same neutral
`onSurfaceVariant`. The dashboard settings row above SPL provides BANDS (1/1, 1/3, 1/6 only in 0.6.1) and AVG
  **None/Fast(0.5 s)/Slow(2 s)**, persisted through the existing `RtaSettings`. Fresh default
  averaging is None in `RtaSettings.Default` and in `UserPreferencesRepository.readRtaSettings`.
- **Touch-only shared cursor:** `DashboardModules` owns one `cursorHz` state and resolves the
  nearest current band via `RtaMath`. RTA's press/drag gestures report the selected band level;
  RTA draws a 0.75 dp vertical frequency line and a 0.75 dp horizontal dBFS line plus a level pip
  and shows `CURSOR freq · level dBFS`; Spectro receives only the vertical frequency line.
  Releasing/cancelling clears the state and header, and hiding RTA clears it too. The value is
  `rememberSaveable` (configuration survival only), not written to preferences; no persistent
  marker or recomposition of other screens is involved. Fine-band RTA bar widths/gaps scale with the band cell (no forced
  2 dp minimum). No frosted-glass/backdrop-blur components remain.
- **0.5.2 additions:** `DashboardAnalysisControls` is a three-way equal-column row — BANDS,
  AVG, and SPL `WEIGHT` (Z/A/C). The WEIGHT dropdown persists `preferences.spl.weighting`
  via `MainViewModel.updateSplSettings { it.copy(weighting = option) }`; the existing
  `DashboardSpl.from(lastSpl, preferences.spl, calibration)` therefore feeds the live value and
  `SPL X FAST/SLOW` descriptor from the chosen frequency-weighted native detector. It is shown
  whenever any dashboard module is visible (even if RTA is hidden); the dashboard does not add
  SPL time-weighting controls. `LiveDashboardRoute` resolves the host Activity from
  `LocalContext`, adds `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` in a
  `DisposableEffect(activity)` while the route is composed, and on dispose clears it only if this
  route added it. The flag is not a DataStore setting or background service.

## 4. Engine lifecycle and error handling

`EngineCore` is platform-neutral and owns only state/telemetry. Its state machine is
`Idle → Starting → Running → Error → Starting … → Idle` (`Unavailable` is used in Kotlin when the
native library cannot be loaded). The I/O adapter serialises start/stop/reconnect operations and
never calls a lifecycle method while a data callback can run.

`AndroidInputEngine` (`engine/android/android_input_engine.cpp`) does the following:

1. **Preference order on open**: mono float input at the requested rate, preferring
   `Exclusive + LowLatency + Unprocessed`, then `Shared + LowLatency + Unprocessed`, then
   `Shared + LowLatency + Generic`, then `Shared + None + Generic`. The actual sample rate,
   channel count, burst/callback size, sharing mode, input preset and device ID are read from the
   opened stream and published — never assumed from the request.
2. **Start/stop**: open and `requestStart()` are called on a worker thread. Closing waits for
   Oboe callbacks to finish before the control path marks the engine stopped.
3. **Disconnects**: Oboe's `onErrorAfterClose` only records an atomic error code and signals the
   supervisor; it does not close/open streams or take locks.
4. **Reconnect supervisor**: a dedicated C++ thread watches for stream errors and route-change
   signals. It closes the old stream, increments the reconnect counter, publishes `Starting`, and
   retries opening up to three times with a 250 ms back-off. A permanent failure publishes `Error`
   with an Oboe error text; a later route-change signal can retry. Stop/exit wakes the supervisor
   immediately.
5. **XRuns**: the supervisor polls Oboe's XRun counter off the real-time thread and includes it in
   telemetry. A non-zero value is a diagnostic fact, not hidden.
6. **Diagnostics**: `framesCaptured`, elapsed time, restart count, device ID, callback size and
   exclusive/shared mode are exposed through `EngineStatus` and Settings/Audio I/O.

Oboe 1.11.2 is linked from its Maven Prefab AAR using the shared C++ runtime (`c++_shared`);
the CMake target sets 16 KiB max/common page alignment for Android 15+ 16 KiB page devices.
ABIs packaged by `:core:audio` are `arm64-v8a`, `armeabi-v7a` and `x86_64`.

## 5. Audio device discovery

`AndroidAudioDeviceRepository` (in `:core:audio`) listens to
`AudioManager.registerAudioDeviceCallback` and snapshots `AudioManager.getDevices(INPUTS | OUTPUTS)`.
For each endpoint it records only platform-reported facts:

- stable-in-session device ID, product name (with semantic fallback names for built-in endpoints so
  the handset model is not shown as the microphone name);
- direction (input/output), category (built-in, USB, Bluetooth, wired, HDMI, telephony, line, other);
- channel counts and sample rates from `AudioDeviceInfo`.

The ViewModel forwards device-list changes (after the first snapshot) to the native supervisor as a
route-change hint. The Audio I/O screen marks the input as `IN USE` only when the live stream
reports that device ID.

Phase 1 does not offer per-endpoint routing. The screen and README state that routing follows
Android's active input; explicit input/output selection arrives with the Signal Generator and
dual-channel phases.

## 6. UI state and lifecycle

`MainViewModel` combines:

- `AudioEngineManager.status` (polled `StateFlow`, `WhileSubscribed(5 s)`);
- `AndroidAudioDeviceRepository.snapshot`;
- microphone permission flag/denial flag from Android;
- a bounded 48-point history of live RMS readings for the sparkline only (not session storage).

That produces `SpectraUiState`, itself shared `WhileSubscribed(5 s)`. When no screen is observing
the state, the polling loop stops and the JNI reader does not run. Screens collect with
`collectAsStateWithLifecycle`; only visible destinations do work.

Phase 2 adds `MainViewModel.rtaSpectrum` (the manager's demand-driven `StateFlow<RtaSpectrum?>`)
and `RtaRoute`, which owns only transient freeze/cursor/range state. Analysis settings come from
the persisted `UserPreferences.rta`. A `LaunchedEffect(settings)` sends each new config to
`AudioEngineManager.configureRta`; the manager's control mutex serializes native calls off the
main thread. Only the RTA screen subscribes to `rtaSpectrum`, so frames are not parsed or copied
while no RTA is visible; native RTA computation still runs while the stream is live.

Phase 3 adds `MainViewModel.splReading` (the manager's demand-driven `StateFlow<SplReading?>`),
`SplRoute`, a persisted `UserPreferences.spl` weighting/time selection, `splCalibration` and
`splRuns`. The SPL screen collects settings/calibration/runs and applies calibration only as
presentation/domain arithmetic; saving calibration/run is a ViewModel action that writes through
the repository off the main thread. The calibration dialog is the only way to set a calibration:
it uses the latest live Z·Fast reading and validates ranges before writing. A saved run is a
snapshot with the calibration record values copied inside it.

Phase 4 adds `MainViewModel.generatorStatus` and `generatorNotice` (from `SignalOutputManager`)
plus `GeneratorRoute`. The route collects the persisted `UserPreferences.generator`, renders the
real output status, and calls ViewModel methods to update atomic settings (then configure the live
mailbox), start or stop. Output survives leaving the route and backgrounding; only an explicit
stop, audio-focus loss or process end stops it. `MainViewModel.onAppBackgrounded()` stops only the
input stream.

Release 0.5.0 replaced the old Home route with `LiveDashboardRoute` and added the
`LifecycleEventEffect(ON_START)` auto-start plus the one-shot first-run permission request
described in §3.8. 0.5.1 refines that route in place (cardless graphs, four equal top actions,
banding/averaging controls above SPL, touch-only shared cursor, direct flow collection and
coalesced SPL UI). `MainActivity.onStop` continues to stop microphone input; returning to the
foreground triggers ON_START again. The dashboard does not own a separate engine or service.

**Foreground-only capture; persistent generator output:** `MainActivity.onStop()` (unless changing
configuration) calls `MainViewModel.onAppBackgrounded()`, which stops the native input stream while
leaving the independent generator output running. While active, the generator is promoted by
`GeneratorPlaybackService` to a `mediaPlayback` foreground service with an ongoing notification and
a Stop action; the service stops itself as soon as output becomes idle (including audio-focus loss
or a Stop action) and is started only while the app is foregrounded. Leaving the app, locking the
screen or receiving a call still stops microphone capture; a future foreground measurement service
for long-running capture remains future work.

Deep links are registered directly on the Navigation Compose destinations. When an existing
Activity receives a new `spectra://` intent, `MainActivity.onNewIntent → SpectraApp` forwards it to
`NavController.handleDeepLink`. The Activity is `singleTop`. A deep link that recreates the
Activity still follows the lifecycle rule above: monitoring stops and can be restarted from the UI.

## 7. Persistence

Preferences in `spectra_preferences` (Preferences DataStore):

- `theme_mode` — `dark` (default, dark-first), `light`, `system`;
- `haptics_enabled` — default `true`.
- RTA settings (`rta_fft_size`, `rta_band_resolution`, `rta_averaging`, `rta_weighting`,
  `rta_peak_hold`, `rta_view`) — defaults 8192, THIRD, HALF_SECOND, Z, peakHold=true, BANDS.
- SPL settings (`spl_weighting`, `spl_time_weighting`) — defaults A and FAST.
- SPL calibration (`spl_calibrator_level_db`, `spl_measured_level_dbfs`, `spl_calibrated_at_ms`,
  `spl_calibration_note`) — absent means uncalibrated; stored values must pass `SplCalibration`
  range validation or are treated as absent. `clearSplCalibration()` removes all four keys.
- SPL runs (`spl_runs`) — bounded newest-first string encoded by `SplRunCodec` (v1, max 20,
  numeric/enum tokens plus URL-base64 note); malformed lines are skipped. A saved run embeds the
  calibration snapshot used for that measurement.
- Generator (`generator_waveform`, `generator_sweep_curve`, `generator_frequency_hz`,
  `generator_sweep_start_hz`, `generator_sweep_end_hz`, `generator_sweep_duration_s`,
  `generator_level_dbfs_rms`, `generator_output_device_id`) — default sine 1 kHz, logarithmic
  sweep 20 Hz→20 kHz/5 s, −20 dBFS RMS, System default. Explicit device ID is stored only when
  selected; `updateGeneratorSettings(transform)` returns the normalized persisted value so the
  ViewModel can configure the native live mailbox.
- Dashboard module visibility (`dashboard_rta_enabled`, `dashboard_spl_enabled`,
  `dashboard_spectro_enabled`) — default true; `setDashboardModuleEnabled(module, enabled)` is
  one atomic edit, missing keys read as enabled.

The repository catches `IOException` and falls back to empty defaults. Unknown theme values
default to dark; unsupported FFT sizes normalize to 8192 and unknown RTA enum strings fall back to
the defaults. `updateRtaSettings(transform)` performs its read-modify-write inside one DataStore
`edit`, so rapid control changes cannot clobber each other with a stale snapshot. `setRtaSettings`
is used for direct writes; validation normalizes before writing. `updateSplSettings(transform)`
does the same for SPL weighting/time. `setSplCalibration` and `addSplRun` are single DataStore
edits; `addSplRun` reads existing runs, prepends, bounds to 20 and writes in the same edit.
`updateGeneratorSettings(transform)` normalizes within one edit; the returned value is what the
live engine receives. `setGeneratorSettings` writes normalized settings directly. Invalid text
in the UI never reaches either repository or native validation.

**Room is deliberately not added in Phases 1–4.** Session/trace entities, DAOs, migrations and export
formats need real RTA/SPL/Transfer/IR data shapes to be designed honestly. The relational store
belongs to `:core:data` (or a future `:core:database`) and is scheduled with Phase 7. Adding an empty
Room database now would only create migration debt without a user-visible capability. The bounded
SPL run list is an explicit interim preference payload, not a claim of sessions support.

## 8. Desktop reuse

`engine/dsp` is a standalone CMake project with host tests and no Android dependency. A future
desktop adapter (WASAPI/CoreAudio/ALSA/PulseAudio/JACK) needs to:

1. open the device through the desktop audio API;
2. call `EngineCore::beginStarting`, `beginRunning(format)` and `processInput(...)` with float
   interleaved blocks;
3. poll `EngineCore::telemetry()`, (for RTA) `EngineCore::rtaFrame(...)` and (for SPL)
   `EngineCore::splFrame(...)` from its UI/network layer; configure RTA via
   `EngineCore::configureRta` with a packed `RtaConfig`; SPL calibration stays in the desktop/app
   layer as a scalar offset applied to the SPL detector's dBFS outputs;
4. instantiate the same platform-neutral `SignalGenerator` on its desktop output callback, feed
   interleaved float output with reset/apply/process and fade-out semantics from
   [generator.md](generator.md), and keep its settings mailbox/telemetry adapter platform-specific;
5. keep the same callback rules and lifecycle serialisation as the Android adapters.

The FFT, Hann window, fractional-octave band aggregation, spectral weighting, averaging, peak
hold, the Phase 3 time-domain SPL weighting/detectors and the Phase 4 `SignalGenerator` now live
in `engine/dsp` as reusable C++; later instrument DSP (transfer-function estimators, IR/RT60) goes
there too while platform stream management stays in adapters. The Compose UI is Android-specific;
Phase 8 will build a desktop shell that consumes the same engine and domain concepts rather than
pretending Compose Android can be reused unchanged.

## 9. Testing architecture

| Layer | Location | What it proves |
| --- | --- | --- |
| Native host tests | `engine/dsp/tests/core_tests.cpp` | Triple-buffer correctness under concurrency; level-meter math/ballistics; engine state/telemetry lifecycle |
| Native RTA tests | `engine/dsp/tests/rta_tests.cpp` | Config packing; tone level at every FFT plan; Hann ENBW; band geometry/resolution; broadband noise calibration; averaging recurrence; peak hold; A/C references; invalid samples; EngineCore live reconfiguration |
| Native SPL tests | `engine/dsp/tests/spl_tests.cpp` | Time-domain Z/A/C responses vs IEC references at fitted rates; fallback flag; Fast/Slow step recurrence; peak/min/max; Leq; reset; invalid samples; EngineCore integration |
| Native Generator tests | `engine/dsp/tests/generator_tests.cpp` | Config validation/limits; sine RMS/frequency/stereo; fade in/out + reset determinism; live frequency/level changes and invalid-settings ignore; white/pink RMS/PRNG/PSD slope; linear/log sweep trajectory/phase continuity; max-level safety over 20 s |
| Pure/JVM unit tests | `core/model/src/test`, `core/audio/src/test`, `app/src/test` | Theme fallback, route matching, RTA/SPL/Generator/Dashboard settings, SPL estimate vs calibrated rules, Spectrogram bounded history/upward age ordering/colour stops, fractional-octave row count 10/30/60/120/239 and banding-reset, audio palette thresholds, RTA math, SPL calibration validation/formatting/timestamps, run codec, telemetry parser, catalog |
| On-device Compose smoke suite | `app/src/androidTest/.../Phase1SmokeTest.kt` | Real Activity + navigation; auto-start dashboard with no input tap and no LIVE/ESTIMATE text; all three modules toggled independently; pause/resume; RTA touch cursor appears/releases; BANDS 1/6→1/3 with 1/12 and 1/24 absent; AVG Fast→None selection; RTA live/FFT/stop; SPL calibration/save/clear flow; Generator live/stop flow |
| Manual/ADB verification | `docs/phase-1-verification.md` … `docs/phase-4-verification.md`, reference docs | Input/SPL evidence, Generator final-APK Oboe stream telemetry with measured RMS/peak and Home/background stop, adaptive rails, screenshots, final APK digests |

The 5-test on-device suite ran and passed on the physical Xiaomi phone on the final 0.5.2 APK
(`OK (5 tests)`, 113.833 s), including set/cleared `FLAG_KEEP_SCREEN_ON` and SPL weighting
selection assertions. On this
OEM, installing the test APK requires an unlocked screen and tapping the MIUI "Install via USB"
confirmation; otherwise installs fail with `INSTALL_FAILED_USER_RESTRICTED`. The suite is part of the normal Gradle
connected-test flow for future CI/emulators.

## 10. Architectural decisions (ADRs)

| ID | Decision | Why |
| --- | --- | --- |
| ADR-001 | Dark-first theme default, with light/system preference | Matches the visual direction and studio/low-light use; light theme shares the same semantic tokens |
| ADR-002 | Manual `AppContainer` rather than Hilt/Koin | Small graph, fewer dependencies; keeps Phase 1 build simple and explicit |
| ADR-003 | Platform-neutral C++ core with Android adapter | Reuse on Windows/Linux/macOS; protects algorithm code from Android API churn |
| ADR-004 | Triple buffer instead of a queue of measurement frames | UI cares about the newest state; latest-wins avoids unbounded buffers and back-pressure on audio |
| ADR-005 | The Phase 1 input monitor stays relative dBFS, explicitly not calibrated SPL; Phase 3 adds weighting/calibration only as a separate SPL instrument | At the foundation stage there was no weighting/calibration track, so labelling avoided false precision; the raw monitor keeps that meaning |
| ADR-006 | Planned instruments show honest overview, no fake controls | Trust is a professional-tool requirement; disabled-looking live UIs are misleading |
| ADR-007 | DataStore for Phase 1; Room for Phase 7 | Preferences fit key/value storage; relational schema needs real measurement models first |
| ADR-008 | Six-icon vocabulary (5 primary nav + back) | User-requested calm, typographic interface; no decorative icon noise |
| ADR-009 | Foreground-only microphone and explicit start | Conservative privacy baseline before a measurement foreground service is justified |
| ADR-010 | `spectra://` deep links + debug-only automation extra | Deep links are a real convenience; the extra stays debug-only and never bypasses Android permission |
| ADR-011 | RTA has its own fixed-capacity `TripleBuffer<RtaFrame>` and 16-double JNI header | Keeps heavy spectrum frames separate from the high-rate telemetry monitor; no torn frames, no audio-thread waits |
| ADR-012 | Tone-calibrated FFT trace vs PSD-integrated octave bands | A full-scale sine reads −3.01 dBFS in both, while broadband band levels stay physically calibrated without ENBW inflation |
| ADR-013 | Omit fractional-octave bands narrower than one FFT bin | Honest resolution beats interpolating impossible detail; UI shows the resulting low-frequency start indirectly via band counts |
| ADR-014 | Pack RTA config into one atomic and apply in the audio callback | Live FFT/weighting/averaging changes do not reopen the stream or block; bounded state reset happens between frames |
| ADR-015 | Persist analysis settings; keep range/cursor/freeze transient | Retains the measurement setup without pretending viewport concerns are instrument configuration |
| ADR-016 | SPL uses time-domain weighting detectors, not the RTA's frequency-domain bin weighting | SPL needs time response and a defined Fast/Slow/Peak/Leq chain; the RTA's A/C is spectral display weighting with different semantics |
| ADR-017 | Fit the analog A/C prototype at bilinear-warped frequencies for common sample rates; disclose fallback | Plain bilinear droops badly near 20 kHz at 48 kHz; fitting removes the warp without a higher-rate callback/oversampling path |
| ADR-018 | Native SPL publishes relative dBFS only; calibration is a separate Kotlin/model scalar | Keeps the audio path calibration-free, makes Clear/Edit immediate, and makes “no dB SPL without a valid calibration” a domain invariant rather than a UI convention |
| ADR-019 | Gate calibration on a live Z·Fast reading; snapshot calibration into each saved run | Prevents calibrating silence/stale input, avoids unweighted/weighted mismatches at 1 kHz, and keeps history truthful after recalibration |
| ADR-020 | Bounded DataStore run list until Room sessions | Gives a real Save run/Clear history capability in Phase 3 without prematurely fixing a relational schema |
| ADR-021 | Separate `SignalGenerator`/`AndroidOutputEngine` path from `EngineCore` input | Output has its own sample clock, format/routing lifecycle and callbacks; sharing input callback state would add avoidable coupling/races |
| ADR-022 | Generator level is digital stream dBFS RMS; tone and noise follow different ceilings | RMS is useful for noise and tones alike, but a noise crest factor needs more headroom; target plus hard ±0.98 FS ceiling says exactly what is produced without claiming acoustic SPL |
| ADR-023 | 20 ms linear fade envelope + 10 ms level smoothing; control waits for silence before close | Soft boundaries avoid startup/stop clicks; deterministic wait confirmation prevents closing on a still-live envelope; smoothing limited to engine-applied level changes |
| ADR-024 | Settings mailbox + 18-double telemetry triple buffer; no callback mutex | Keeps control-to-audio configuration non-blocking and reports actual opened stream facts after fallbacks; measured stream RMS/peak requires cumulative audio-thread accumulators |
| ADR-025 | Lock level/waveform/sweep/route while live; only sine frequency is hot-editable | Avoids transitions that cannot be guaranteed click-free and prevents rerouting a live signal; frequency change preserves phase and is a safe useful live control |
| ADR-026 | Stop on any audio-focus loss; generator output persists across routes and backgrounding | A test generator is an explicit output instrument; once started it keeps playing until the user stops it or focus is lost, with a dock stop control available from any top-level page |
| ADR-027 | Generator has no debug-start or debug-level extra; verification uses real UI/ADB tap | Avoids bypassing the high-level safety confirmation and ensures final evidence exercises the actual control path |

## 11. Release 0.5 / Phase 4 → Phase 5 extension points

Phase 2 implemented the RTA pipeline where Phase 1 left room: FFT/octave-band processing inside
`EngineCore::processInput` (after the level meter), an immutable `RtaFrame` through a dedicated
triple buffer, JNI transport, a Compose canvas/controls with persisted settings and native
accuracy tests. Keep `EngineCore` free of Android/JNI, `AndroidInputEngine` about I/O only, and UI
state separate from measurement buffers.

Phase 3 implemented the SPL pipeline where Phase 2 left room: time-domain Z/A/C weighting and
Fast/Slow/Peak detectors in `SplAnalyzer`, a dedicated lock-free frame path, explicit calibration
storage and bounded saved runs. Keep `EngineCore` free of Android/JNI and keep calibration in the
app/domain layer. The RTA frequency-domain weighting and the SPL time-domain weighting are
deliberately separate contracts.

Phase 4 implemented the platform-neutral `SignalGenerator` and the separate Oboe output adapter,
with an explicit route/format lifecycle, 20 ms fades, bounded RMS levels, high-level confirmation,
audio focus and the real Generator workspace. Input `EngineCore` remains untouched and independent.
The Generator DSP can be reused later for transfer-function excitation, but Phase 5 must first add
true **dual-channel input** capture/alignment through external interfaces and independent
reference/measurement streams. Do not repurpose the single-channel input `EngineCore` or its RTA
frame as a two-channel transfer measurement; new synchronization/coherence/delay contracts and
tests are required. The Generator's output path may serve as an excitation source once route and
input lifecycle coordination is proven.

Deferred Phase 2–4 items (digital input gain trim, acoustic/lab calibration validation, Impulse
detector, SPL-specific frame-time trace, Generator acoustic/loopback validation, forced focus/
disconnect tests and sustained xrun soak) remain recorded in the roadmap rather than implied as
delivered.
