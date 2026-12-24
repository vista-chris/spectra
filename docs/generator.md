# SPECTRA Signal Generator — Phase 4 reference

Phase 4 adds a real **output** signal path to the verified Phase 1–3 application. It generates
test signals in the native C++ core, renders them through a dedicated Oboe output stream and
exposes them through a real **Signal Generator** workspace. The generated streams are digital
stream-domain signals. No calibrated acoustic output or speaker-response correction is implied.

## 0.6.0 UI update (current)

The generator page is now **borderless and cardless**. Sine frequency is selected with a
horizontal logarithmic **ruler** (20 Hz–20 kHz, drag/tap or accessible SetProgress) with a large
readout. A round gold **Play button** (triangle → stop square while active) is the transport. The
**Level (dBFS RMS)** control is a **horizontal fader**, not a numeric text field. **ACTUAL OUTPUT
is removed** from the generator page. **OUTPUT ROUTING moved to Settings → Signal Generator
output**, where it is a filled form-style dropdown (`SpectraFormSelector`), disabled while output
is active. LIVE/IDLE badges were removed app-wide. The engine, safeguards, fade behaviour, sine
live-tuning (via the ruler) and persistence below still apply; the older screenshots/telemetry
descriptions are historical at the UI level. See [0.6.0 verification](release-0.6.0-verification.md).

## 1. Delivered capability

- **Waveforms:** sine, white noise, pink noise and phase-continuous looping sweeps (linear or
  logarithmic).
- **Frequency:** sine 20–20000 Hz; live frequency edits apply without reopening the output stream.
- **Sweeps:** start/end 20–20000 Hz with start below end; duration 0.1–60 s; linear or logarithmic
  frequency trajectory; phase-continuous looping.
- **Level:** digital stream RMS target in dBFS. Sine/sweep range −80…−4 dBFS RMS; white/pink
  noise range −80…−18 dBFS RMS. A final hard sample ceiling of 0.98 FS (≈−0.18 dBFS peak) applies.
- **Soft edges:** linear 20 ms fade-in and fade-out; level smoothing (10 ms one-pole) for engine
  settings updates; waveform-source changes retrigger a short fade-in.
- **Output routing:** System default (Android chooses) or an explicit Android output endpoint
  reported by `AudioDeviceInfo`/Oboe. While output is live the route, waveform, sweep and level
  are locked; stop output to change them. A saved route that is no longer connected blocks Start
  with an explicit warning until another route is selected.
- **Real stream facts:** actual sample rate, channel count, frames per burst, sharing mode, actual
  opened device, frames rendered, elapsed output time, measured stream RMS and peak, x-run count,
  clipped-sample count, and active/silence signal state.
- **Safe lifecycle:** audio focus is requested with `AUDIOFOCUS_GAIN` before opening; focus denial
  prevents start; any focus loss stops output and shows a notice. Output keeps playing across
  workspace navigation and while the app is backgrounded until explicitly stopped. An active
  generator is hosted by a `mediaPlayback` foreground service with an ongoing notification and a
  Stop action, while microphone capture remains foreground-only.
- **Persistence:** waveform, sweep curve/start/end/duration, frequency, level and output device ID
  are saved atomically in DataStore. Unsaved/invalid text never reaches the native engine.

## 2. Digital level convention and safeguards

0 dBFS is a digital full-scale sine peak of 1.0. The displayed/target **level is RMS**, not peak:

```text
sine/sweep amplitude = 10^(levelDbFsRms / 20) × √2
white/pink output    = unit-RMS noise sample × 10^(levelDbFsRms / 20)
```

Thus a −20 dBFS RMS sine has peak −16.99 dBFS; a −60 dBFS RMS sine has peak −56.99 dBFS. Noise is
normalized to unit RMS before the level gain. The test generator's measured telemetry confirms
this convention on the device: a −60.0 dBFS RMS sine measured RMS −60.1 dBFS / peak −57.0 dBFS,
and white noise at the same target measured RMS −60.0 dBFS with a higher Peak (−55.2 dBFS).

| Waveform class | RMS target range | Maximum target RMS | Why |
| --- | --- | --- | --- |
| Sine, sweep | −80…−4 dBFS RMS | −4 dBFS | Amplitude peaks at 0.891 FS, below the 0.98 FS ceiling |
| White, pink noise | −80…−18 dBFS RMS | −18 dBFS | Higher crest factor; keeps noise samples away from ceiling |

- A **hard sample ceiling ±0.98 FS** is applied per sample. The UI shows a live clipped-sample
  counter so a safety net activation is not hidden. No clipping was observed in tests at allowed
  levels.
- **High-level confirmation:** sine/sweep targets at or above −6 dBFS RMS require the user to
  acknowledge “I understand this may produce a loud test signal” before Start is enabled.
  Confirmation is not persisted and resets when settings change. Noise cannot enter that band
  because its ceiling is −18 dBFS RMS.
- Limits are validated in Kotlin (`GeneratorLimits`) and again in native
  `isValidSignalSettings`. The UI normalizes out-of-range inputs rather than sending them to the
  engine; invalid text is not saved.
- **Loudness is not controlled.** Android media volume, the active route, amplifier/speakers and
  hardware protection determine the acoustic result. The app does not set or bypass system volume.
  The verification phone had media stream volume 0, so tests were inaudible even though the Oboe
  output stream and digital telemetry were real.

## 3. Native generator (`SignalGenerator`)

`engine/dsp/include/spectra/signal_generator.hpp` / `src/signal_generator.cpp` is a platform-neutral
C++17 class used only on the audio callback after control setup:

- **Reset:** `reset(sampleRate)` resets phase, sweep time, one-pole RMS gain state, fade state and
  the PRNG/pink state; sample rate is bounded to 8000–384000 Hz (defaults to 48000 if invalid).
- **Settings:** `applySettings` ignores invalid settings. First valid settings after reset start
  the 20 ms fade-in. Sine frequency changes keep phase continuous. Waveform changes reset only
  waveform state and retrigger a short fade-in. Sweep parameter changes reset sweep time but keep
  oscillator phase continuous. Live level changes use a one-pole amplitude smoother (10 ms).
- **Sine:** phase accumulator `phase += 2π f / fs`, wrapped per sample. The effective frequency is
  clamped to 0.45 × actual sample rate, so a low-rate route cannot alias above Nyquist.
- **Sweep:** `f(t)=f0+(f1−f0)·x` (linear) or `f0·(f1/f0)^x` (logarithmic), `x=t/T`, integrated by
  the same phase accumulator. When `t` wraps at duration, phase is not reset (no step in the
  waveform); frequency jumps back to the start frequency and continues to loop. It is not a
  one-shot sweep, and there is no separate trigger control.
- **White noise:** seeded `xorshift64*` produces uniform samples in [−1,1), scaled by √3 for unit
  RMS. The seed is fixed and reset per stream, so each fresh stream is reproducible.
- **Pink noise:** the same unit-RMS white source feeds the seven-state Paul Kellet filter; its
  output is normalized by 0.32970065092036416 to unit RMS. Host tests verify the resulting PSD
  slope against an averaged RTA spectrum (~−9 dB over three octaves; white reference flat).
- **Output channel handling:** one mono generated sample is duplicated to every channel. Oboe is
  asked for Float output at the route's actual stream rate.
- **Metrics for UI:** the output adapter measures cumulative peak, cumulative energy/RMS and
  ceiling hits over all samples since the stream opened. SignalActive is false only when the
  generator reports silence (after fade-out).

State is fixed-size; there is no allocation, mutex, log, file/JNI access or hidden unbounded queue
in the callback.

## 4. Oboe output adapter (`AndroidOutputEngine`)

`engine/android/android_output_engine.h/.cpp` is a separate native engine and Oboe stream from
`AndroidInputEngine`; the input engine and its telemetry/RTA/SPL state remain untouched.

### 4.1 Opening and routing

`start(preferredSampleRate=48000, deviceId, settings)` validates settings, closes any previous
stream, publishes settings into a single-writer/single-reader settings mailbox and opens a
Float output stream. Attempts, in order:

1. Exclusive, LowLatency, 2 channels
2. Shared, LowLatency, 2 channels
3. Shared, LowLatency, 1 channel
4. Shared, no performance hint, 2 channels

`deviceId=0` leaves Android/Oboe to choose the default route. A positive ID from the UI's
Android-reported output list is passed via `AudioStreamBuilder::setDeviceId`. The opened stream's
actual sample rate/channel count/device ID/sharing mode/frames per burst are published; an
endpoint's listed capabilities are not treated as an open-stream guarantee.

On return from `openStream`, the adapter checks Float format, positive channel count and sample
rate. If `requestStart` fails it closes and tries the next attempt. On complete failure the
telemetry phase is Explicit ERROR with Oboe's error code and text; no fake Running state is shown.

### 4.2 Fade-out and close

`stop()` sets an atomic stop request and waits up to 250 ms for the callback to run the 20 ms
fade to zero. The callback sets `silenceReached` once the generator becomes silent; the control
thread then stops/closes the stream and publishes Idle. If the stream is disconnected or an error
callback has already fired, it times out and closes safely. `Stop output` never simply tears down
a live nonzero waveform if callbacks are flowing.

The Oboe output callback observes settings through `TripleBuffer<SignalSettings>`, resets the
generator on a control-set flag, applies latest settings, begins fade-out when requested and fills
the interleaved buffer. No mutex is taken in the callback. Control operations are serialized by
`controlMutex_`; the telemetry triple buffer is published only by the callback while running or by
the controller when no callback can run.

### 4.3 Output telemetry (JNI)

`NativeOutputEngine.nativeReadTelemetry` fills an 18-double array:

| Index | Field |
| --- | --- |
| 0 | sequence |
| 1 | EngineState numeric: 0 Idle, 1 Starting, 2 Running, 3 Error, 4 Unavailable |
| 2 | actual sample rate (Hz) |
| 3 | actual channel count |
| 4 | frames per burst |
| 5 | last callback frames |
| 6 | frames rendered since open |
| 7 | elapsed milliseconds from frames/rate |
| 8 | x-run count (periodic non-RT health poll) |
| 9 | Oboe error code (0 = none) |
| 10 | restart count |
| 11 | exclusive flag |
| 12 | actual opened device ID |
| 13 | signalActive (1/0) |
| 14 | clipped-sample count |
| 15 | measured cumulative peak, dBFS (floor −120) |
| 16 | measured cumulative RMS, dBFS (floor −120) |
| 17 | reserved |

Kotlin's `parseGeneratorTelemetry` maps the numeric state explicitly and exposes a separate
`GeneratorOutputStatus`; it is not confused with the input `EngineStatus`.

### 4.4 Disconnects, route changes, audio focus

- The native supervisor thread handles error callbacks and `requestRestart` hints. On a route
  change it requests a short fade, closes, increments the restart counter, then retries opening
  the same selected device/rate up to three times with a short backoff. Failed reconnects publish
  Error with the last Oboe reason. Oboe error callbacks that already closed the stream cannot fade
  a stream that no longer exists; the adapter reports the error and does not claim a clean fade.
- `SignalOutputManager` acquires audio focus for `USAGE_MEDIA`/`CONTENT_TYPE_MUSIC` before opening
  and abandons it on stop/failure. `AUDIOFOCUS_LOSS`, `LOSS_TRANSIENT` and
  `LOSS_TRANSIENT_CAN_DUCK` stop the output and set a visible `FOCUS_LOST` notice. Focus denial
  sets `FOCUS_DENIED`, leaves the engine idle and never starts the stream.
- `MainViewModel.onAppBackgrounded()` stops only the input stream. The generator keeps playing
  across workspace navigation and while the app is backgrounded until the user stops it, focus is
  lost, or the process ends. The bottom dock play control switches to a stop icon while active so
  the generator can be stopped from any top-level page.
- Device snapshot changes call `requestRestart()` (no-op when not running). Because route,
  waveform, sweep and level are locked while live, the UI cannot silently route a running signal
  elsewhere; only connecting/disconnecting hardware or focus/lifecycle events can interrupt it.

## 5. UI and state

`feature/generator/GeneratorScreen.kt` uses the Phase 1 design system and no new icon:

- **Hero (`OUTPUT SIGNAL`):** waveform summary, `GeneratorStatusPill`, large target level in
  dBFS RMS, idle/live/error copy, high-level acknowledgement switch when needed, focus notice,
  and one primary `Start output` / `Stop output` action.
- **Actual output card:** routed-to endpoint, actual stream format, rendered frames/elapsed,
  measured RMS/Peak, xruns/clipped, signal state; idle/error/unavailable copy when no stream is
  live.
- **Signal card:** WAVEFORM segmented Sine/White/Pink/Sweep; contextual frequency or sweep
  controls; LEVEL field; persistent range/help/error text and the reminder that invalid entries
  are not saved. While live, only sine frequency remains editable.
- **Output routing card:** radio-semantic rows for System default plus every Android-reported
  output with kind/channel/sample-rate facts; selected state is visually and semantically
  exposed. Rows are disabled while output is live; a missing saved endpoint shows a warning.
- **Footer:** digital-level/non-acoustic disclaimer, ceiling/safety note and PhaseProgress 4/8.

Settings are stored in the existing Preferences DataStore:

```text
generator_waveform                 SINE / WHITE_NOISE / PINK_NOISE / SWEEP
generator_sweep_curve              LINEAR / LOGARITHMIC
generator_frequency_hz             float
generator_sweep_start_hz           float
generator_sweep_end_hz             float
generator_sweep_duration_s         float
generator_level_dbfs_rms           float
generator_output_device_id         int (stored only when an explicit device is selected)
```

`UserPreferencesRepository.updateGeneratorSettings` performs an atomic DataStore edit and returns
the persisted settings. The ViewModel pushes that value to `SignalOutputManager.configure`, which
updates the native mailbox without closing the stream. Reading applies `GeneratorLimits.normalized`
and falls back to defaults if corruption is encountered. Selecting a noise waveform clamps a
previous tone level to the noise ceiling; changes to waveform/route persist immediately.

## 6. Tests and evidence

- **Native host tests — `engine/dsp/tests/generator_tests.cpp` (7 cases):** validation/boundaries;
  sine RMS/frequency/stereo copy; fade-in/out and reset determinism; live frequency/level change
  and invalid settings ignored; white/pink statistics, PRNG determinism and PSD slope via
  `RtaAnalyzer`; linear/log sweep trajectory and phase continuity; maximum noise level no ceiling
  hits over 20 s.
- **JVM:** `GeneratorModelTest` (6) covers limits/confirmation/normalization/codes;
  `GeneratorTelemetryParserTest` (3) covers native state/field decoding; `GeneratorMathTest` (6)
  covers parsing/formatting/summaries; catalog test asserts generator is available and Transfer is
  up next. Total JVM suite 54/54.
- **On-device instrumentation:** generator test sets a quiet −60 dBFS level through the real
  Compose field, explicitly selects Built-in speaker, starts output, waits for LIVE and real
  route/stream facts, verifies measured stream-level labels, sends a live frequency edit
  (1000→2000 Hz) and waits for the `2 kHz sine` summary while Stop output remains, stops output
  and verifies Idle/no-stream, then selects White noise and verifies the new summary. Final suite:
  **OK (5 tests)**.
- **Final-APK manual check:** the final 0.4.0 APK was launched via `spectra://instrument/generator`
  with persisted Built-in speaker + White noise −60 dBFS RMS; an ADB tap on Start output produced
  `LIVE`, **48.0 kHz · 2 ch · 960-frame burst · Shared**, **270,720 frames / 5.6 s**,
  **RMS −60.0 dBFS · Peak −55.2 dBFS**, **0 xruns · 0 clipped**, signal Active; Android Home then
  deep-link relaunch showed IDLE and “No output stream is open”. Raw text is in
  [`docs/evidence/phase4-device-live.txt`](evidence/phase4-device-live.txt).
- The final passing instrumentation run is in
  [`docs/evidence/phase4-instrumented-tests.txt`](evidence/phase4-instrumented-tests.txt); screens
  21–24 are the generator captures. The device's media volume was 0 during verification.

## 7. Deliberate limits and deferred work

- **Not acoustic calibration.** All levels are digital dBFS RMS; there is no SPL calibration
  applied to the generator and no frequency-response correction for the speaker, route or
  amplifier. A −20 dBFS sine is not “94 dB at the microphone” unless an external verified chain
  says so. The Phase 3 SPL calibration does not automatically apply to generator output.
- **No hardware loopback/ear validation.** No external audio interface, oscilloscope, ADC or
  calibrated acoustic measurement was connected. The device was verified by native numerical
  tests, real Oboe stream telemetry, measured cumulative digital RMS/peak and screenshots. The
  phone's media volume was 0, so audibility/quality through its speaker was not judged by ear.
- **No audio-focus-loss or disconnect device test.** The focus-loss, denial, route-change and
  supervisor reconnect paths are implemented and code-reviewed; the final on-device suite did not
  force another app's focus request or physically unplug a route. Those remain device-lab checks.
- **No Impulse/IEC SPL weighting on generator output and no output meter integration.** RTA/SPL
  remain separate input instruments; using them on speaker output requires an acoustic or
  loopback path outside this app.
- **No one-shot sweep trigger or arbitrary start phase.** Sweeps loop continuously with the
  configured duration; sine phase begins at zero after reset. The sweep frequency is limited to
  0.45 × actual stream rate at run time.
- **No user-adjustable digital gain beyond the level field, no EQ, no file playback, no WAV
  recording, no background microphone capture service and no output-device hot-swap while live.**
  The route is locked during output; hardware events are handled by disconnect/reopen behavior.
- **No MIDI/external automation, no sweep measurement/analysis, no generator history/report,
  no Room sessions.** These belong to later phases or are out of scope.
- **No Oboe/Exclusive-mode guarantee.** The adapter tries Exclusive/LowLatency first but the
  actual stream may be Shared/LowLatency or fallback; the UI reports what actually opened.
- **One physical phone + simulated tablet width.** No other device/ABI or OEM output-routing quirks
  were tested; output routes may differ on other hardware.
- **No dedicated output-specific xrun stress trace.** x-runs and clipped counts are live telemetry
  and were 0 in the recorded run; no separate prolonged soak/Perfetto capture was performed.
