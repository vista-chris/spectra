# SPECTRA delivery roadmap

The product is built in narrow, validated phases. A phase is only marked complete when its
user-facing surface is real, its accuracy/performance claims are tested, and the previous phases
still pass.

| Phase | Scope | Status |
| --- | --- | --- |
| **1 · Foundation** | Architecture, design system, adaptive navigation, dashboard, audio engine foundation, device detection | **Complete** — [verified](phase-1-verification.md) |
| **2 · RTA** | Live Hann FFT, fractional-octave bands, weighting, averaging, peak hold, graph, cursor/peak, freeze, controls and persistence | **Complete** — [reference](rta.md) · [verified](phase-2-verification.md) |
| **3 · SPL** | Time-domain Z/A/C weighting, Fast/Slow/Peak, Leq, explicit calibration record, bounded saved runs | **Complete** — [reference](spl.md) · [verified](phase-3-verification.md) |
| **4 · Signal Generator** | Sine, pink/white noise, phase-continuous sweeps, explicit output routing, audio focus, soft fades and ceiling safeguards | **Complete** — [reference](generator.md) · [verified](phase-4-verification.md) |
| **5 · Transfer Function** | Dual-channel magnitude/phase/coherence, delay estimation, averaging, alignment, trace capture/compare | **Delivered in 0.7.0** — [verified](release-0.7.0-verification.md) (external USB/loopback hardware validation remains open) |
| **6 · Impulse Response** | IR/ETC, arrival time, reflections, decay analysis, RT60, capture/compare | **Delivered in 0.8.0** — [verified](release-0.8.0-verification.md) (external USB/loopback hardware validation and persistence remain open) |
| **7 · Sessions & reporting** | Room database, create/name/organise sessions, notes, traces, compare, reopen, CSV + visual report | **Delivered in 0.9.0** — [verified](release-0.9.0-verification.md) (SPL/RTA migration, cross-session compare and PDF/share remain open) |
| **8 · Desktop** | Reuse the C++ core with Windows/Linux/macOS audio I/O and a native desktop shell | **Next** |

## Phase 2 — Real-Time Analyzer (delivered)

Delivered in app `0.2.0` on the Phase 1 foundation:

- **Native RTA core (`RtaAnalyzer`, C++17):** periodic Hann window, radix-2 FFT, 50% overlap,
  2048/4096/8192/16384 sizes; PSD normalization and documented tone/ENBW conventions; exact
  fractional-octave bands at 1/1, 1/3 and 1/6 (0.6.1 removed 1/12 and 1/24); spectral A/C weighting; exponential
  power averaging (0.5 s, 2 s); per-bin/per-band peak hold with 12 dB/s decay and reset.
- **Lock-free transport:** dedicated RTA triple buffer next to the telemetry buffer; single
  packable config applied by the audio callback without reopening the input stream; JNI reader
  gives a flat reusable double buffer.
- **UI (`feature/rta`):** real Bands/FFT Canvas, log frequency 20 Hz–20 kHz, 60/90/120 dB ranges,
  automatic peak and tap cursor readouts, metadata, Stop input, Freeze/Resume, honest state panels.
- **Controls & persistence:** Z/A/C, 2K/4K/8K/16K, Off/0.5 s/2 s, five band resolutions, peak-hold
  switch + Reset, Bands/FFT view; all six settings persisted via atomic DataStore updates.
- **Tests/device:** 10 RTA native cases; on-device instrumentation; live frame statistics and RTA
  captures. See [Phase 2 verification](phase-2-verification.md).

Deferred from the Phase 2 preliminary plan and recorded as such: digital input-gain trim (Oboe/
Android owns input gain; an unlabeled digital gain would not be a calibrated control),
Perfetto/Macrobenchmark, a pink-noise-specific slope test and external hardware/tone-generator
cross-checks. The absolute-level ground truth was synthetic native fixtures plus the real phone
input path; no calibrated acoustic source was available.

## Phase 3 — SPL Meter (delivered)

Delivered in app `0.3.0` on the Phase 1/2 input and RTA foundation:

- **Native `SplAnalyzer` (C++17):** true time-domain Z bypass and A/C IIR weighting. For 13 common
  sample rates the analog pole/zero prototype is fitted against the IEC 61672-1 analytic magnitude
  at the bilinear-warped frequencies and converted to cascaded biquads (48 kHz dense-grid residual
  ≤0.066 dB). Other rates fall back to plain bilinear and set `weightingFit=0` so the UI warns.
- **Detectors:** Fast 125 ms and Slow 1 s RMS detectors, instantaneous weighted peak, power-domain
  min/max tracking, energy-average Leq, −120 dBFS floor, invalid-sample sanitisation, elapsed time
  and per-block sequence. All three weightings run concurrently.
- **Lock-free transport:** dedicated `TripleBuffer<SplFrame>` and a 32-double JNI frame consumed
  by `AudioEngineManager.splReading` only while the SPL route is visible (≤20 Hz). No allocation,
  lock, log or JNI in the audio callback.
- **Calibration:** `SplCalibration` offset = known dB SPL − live Z·Fast dBFS; validated
  calibrator range 40–160 dB SPL, measured range −110…+20 dBFS, note up to 200 chars; explicit
  dialog, Edit/Recalibrate and Clear. Persisted in DataStore; all values reset to em dashes when
  uncalibrated or below floor. dB SPL is never shown without a valid calibration.
- **SPL workspace:** large calibrated readout with weighting/time mode and badge; Max, Min, Peak,
  Leq, Elapsed; Reset; Save run; Stop input; calibration card; Z/A/C and Fast/Slow controls;
  honest off/starting/permission/error/waiting/uncalibrated states; Phase 3 progress.
- **Bounded history:** explicit `Save run` snapshots (timestamp, duration, weighting, time
  weighting, Leq, peak, max and the calibration used), max 20 newest-first, via versioned
  `SplRunCodec` stored in DataStore. Snapshot calibration remains valid after live Clear/Edit.
  Not Room yet; no export/automatic saving.
- **Tests/device:** 7 new SPL native cases; 38 JVM tests; instrumentation now 4 tests including the
  complete SPL uncalibrated → live → calibration dialog → CALIBRATED → C/Slow → Save run → Clear
  calibration → UNCALIBRATED → Stop flow; final `OK (4 tests)`. See
  [Phase 3 verification](phase-3-verification.md) and [SPL reference](spl.md).

Deferred or not delivered in Phase 3: Impulse (I) detector, SEL/percentile statistics, physical
acoustic-calibrator validation or a class claim, input-gain trim, spectral SPL breakdown,
CSV/report export/Room sessions, and SPL-specific frame-time profiling. The calibration record is
one scalar offset; screenshots' 94.0 dB reference is a synthetic live reference used for UI/logic
testing, not an acoustic calibrator measurement.

### Phase 3 exit gate — met

- [x] Known synthetic levels/weighting and detector time constants meet documented tolerances
  (A/C references within ±0.22 dB in native tests; Fast/Slow recurrence within 0.01 dB).
- [x] Calibration can be set, applied, edited/validated and cleared; live uncalibrated state shows
  em dashes and never a dB SPL number.
- [x] Start/Stop/reset/Leq over a real input is exercised in native/instrumented tests and
  screenshots; saved run history and snapshots are verified.
- [x] Existing Phase 1/2 suites remain green: 3/3 native executables, 38 JVM tests, lint 0 errors,
  instrumentation 4/4.

## Phase 4 — Signal Generator (delivered)

Delivered in app `0.4.0` on the Phase 1–3 foundation:

- **Native `SignalGenerator` (`engine/dsp`):** seeded white noise, normalized pink noise (Paul
  Kellet filter, PSD slope host-tested via RTA), phase-continuous sine, and linear/logarithmic
  looping sweeps with 0.45×fs frequency guard. RMS-target dBFS levels; tone ceiling −4 dBFS RMS,
  noise ceiling −18 dBFS RMS, hard sample ceiling ±0.98 FS; 20 ms linear fades, 10 ms level
  smoothing, finite/invalid-value guards and deterministic reset.
- **Separate Oboe output engine (`AndroidOutputEngine`):** its own output stream and supervisor,
  System default or explicit Android endpoint via `setDeviceId`, Exclusive/LowLatency stereo
  attempts with shared/mono fallbacks. It reports actual sample rate/channels/burst/sharing/device,
  frames, elapsed time, measured digital RMS/Peak, xruns and clipped count. Stop requests a fade
  and waits for silence before closing; route-change hints fade/reopen; disconnect errors retry
  with bounded backoff; Oboe callbacks never take a control mutex.
- **Audio focus & lifecycle:** `AUDIOFOCUS_GAIN` before open, explicit denial/loss notices, abandon
  on stop, foreground-only output; leaving the Generator route or backgrounding stops it. No
  mutable audio state is shared with the separate input engine.
- **Real Generator workspace:** OUTPUT SIGNAL hero with target dBFS RMS, status pill, high-level
  confirmation, Start/Stop; ACTUAL OUTPUT real telemetry; WAVEFORM (Sine/White/Pink/Sweep),
  frequency, numeric sweep start/end/duration/curve, level and inline validation; radio-semantic
  routing rows for System default and Android-reported outputs; lock notice, safety footer and
  PhaseProgress 4/8.
- **Persistence:** waveform/curve/frequency/sweep/level/route in DataStore with atomic update and
  safe normalization. Invalid fields are not written; last valid value remains active.
- **Tests/device:** 7 new native generator cases (total 31 in 4 executables); 54 JVM tests;
  instrumentation 5/5 including explicit Built-in speaker selection and live sine frequency
  change; real final-APK Oboe output stream telemetry and Home/background stop; see
  [Phase 4 verification](phase-4-verification.md) and [generator.md](generator.md).

Deferred or not device-validated: calibrated acoustic output/speaker measurement, external
hardware loopback/oscilloscope, forcing another app's audio focus or physically unplugging a route,
one-shot sweep trigger, WAV record/playback, generator history/reports, output metering
integration, sustained xrun soak and a dedicated output Perfetto trace. The verification phone
media volume was 0, so audibility/speaker quality was not judged by ear.

### Phase 4 exit gate — met

- [x] Native generator fixtures cover sine amplitude/frequency, noise statistics/PSD slope, fade
  continuity, live level/frequency changes, sweep trajectory and safety ceilings; all pass.
- [x] Real output stream opens on an explicitly selected Built-in speaker route, actual format
  and measured digital stream telemetry are shown; records show 48 kHz/2 ch/960-frame Shared,
  0 xruns/0 clipped and measured RMS matching the −60 dBFS RMS target.
- [x] Start/Stop and lifecycle loss are covered: instrumentation Stop returns to IDLE; final-APK
  Home/relaunch shows no stream; fades and audio-focus handling are implemented.
- [x] UI never claims calibrated acoustic output: every screen labels levels as digital dBFS RMS
  and footer/help text states the limits.
- [x] Existing suites stay green: 4/4 native executables, 54 JVM tests, lint 0 errors, 5/5
  instrumentation.

## Release 0.5.0 — Live Dashboard (delivered baseline)

Delivered on the Phase 4 engine foundation before starting Phase 5:

- **Live main page:** real compact RTA, an SPL gauge that reads on first open, and a real
  FFT-derived Spectro waterfall in one page — with persistent RTA/SPL/Spectro visibility toggles
  and Pause/Resume. The old Home quick-card stack was retired. See
  [live-dashboard.md](live-dashboard.md) and [release-0.5.1-verification.md](release-0.5.1-verification.md).
- **Automatic microphone/input:** the normal Android consent dialog is requested automatically
  when missing; after Allow (or on any later foreground start) the real foreground-only Oboe input
  opens with no Start tap. Backgrounding still stops it; returning auto-starts it. Manual controls
  remain in the full workspaces.
- **SPL immediately reads honestly:** valid saved calibration → `CALIBRATED`; otherwise an
  `ESTIMATE` using a fixed +120 dB phone-mic reference. (0.5.1 later removes the visible badge;
  see below.) The full SPL workspace still requires calibration for dB SPL/runs.
- **Spectro orientation and audio colours:** newest FFT frame enters at the bottom and older rows
  move upward (72-frame log-frequency history; 0.5.0 used 31.5 Hz–16 kHz). Green/yellow/red is
  one shared audio data palette across SPL gauge, RTA bars and Spectro intensity; 0.5.0
  interactive chrome was primary blue (0.5.1 changes it to gold).
- **Design review:** the interim frosted-glass surfaces were removed; the dashboard returns to
  the previous SPECTRA flat opaque surface language with minimal/no card borders. App version
  `0.5.0`, JVM 69 tests, native 31 cases, lint 0 errors, instrumentation 5/5, plus final-APK
  manual first-run consent/auto-start/foreground-resume evidence.
- **Not part of this release:** transfer function, saving Spectro history/recordings, calibrated
  acoustic SPL without Phase 3 calibration, background service, or new native DSP changes. Phase 5
  remains next.

## Release 0.5.1 — Graph-first Live Dashboard redesign (delivered)

Delivered on the same Phase 4 engine foundation, with no new native DSP:

- **Dashboard language:** removed all dashboard cards, the brand/header section, LIVE/ESTIMATE
  labels and pill chrome. RTA, SPL, SPECTRO and Pause/Resume are four equal-weight 40 dp top
  actions (accent icon+text only, no fill/border); Pause sits after Spectro. `OPEN` actions are
  background-less gold text with a drawn redirect glyph.
- **CamLink-like gold accent:** `SpectraAccent #F5B85C` (`#E2A84A` strong, `#FFD596` bright),
  matching theme/launcher mark; green/yellow/red stays measured-data only.
- **SPL:** a single straight green/yellow/red horizontal line with white knob, value, weighting/
  time descriptor and MAX. The visible `ESTIMATE` badge is removed at the user's request; the
  uncalibrated estimate still lives in accessibility text and the full workspace gate.
- **Controls above SPL:** BANDS (1/1, 1/3, 1/6 only in 0.6.1) and AVG (None/Fast/Slow = 0/0.5/2 s). Labels and
  selected values use the same neutral grey. BANDS is shared with RTA/Spectro; default averaging
  is None fresh in model and repository.
- **Graphs:** RTA and Spectro share the 20 Hz–20 kHz log axis and tick positions (labels stay
  31…16k). Spectro spans 20 Hz–20 kHz, smooths bilinearly in frequency and time, feathers its
  outer edge, and uses fractional-octave band rows (10/30/60/120/239) according to BANDS. Fine
  RTA bands 1/6+ use a local 16K FFT for resolution and adaptive bar gaps, avoiding bar overlap.
  A touch-only shared cursor adds a 0.75 dp vertical frequency line on both graphs and a 0.75 dp
  horizontal dBFS line + pip on RTA only; release clears it.
- **Responsiveness:** direct collection of high-cadence RTA/SPL flows (no duplicate route state),
  SPL UI coalesced to ~120 ms, reused Spectrogram bitmap, default None averaging.
- **Verification:** app `0.5.1`, versionCode 6, JVM **73/73**, native 31 cases, lint **0 errors**,
  instrumentation **5/5 in 110.801 s** on the final APK (hash in release doc), final-APK manual
  fresh/phone + simulated wide captures. See
  [release-0.5.1-verification.md](release-0.5.1-verification.md).

## Release 0.5.2 — SPL frequency weighting + dashboard screen-awake (delivered)

Incremental dashboard refinement on the 0.5.1 graph-first page:

- **SPL frequency weighting in the settings row:** BANDS, AVG and WEIGHT (Z/A/C) are three
  equal-width columns above SPL with the same neutral grey label/value styling. WEIGHT persists
  to the existing SPL frequency-weighting setting and the live `SPL A/C/Z` readout/descriptor
  changes immediately. Fresh default remains A; time weighting stays in the full SPL workspace.
  The row remains available whenever any dashboard module is visible.
- **Display awake while on the dashboard:** add
  `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` to the Activity window on entering the
  dashboard, clear it on leaving unless it was already set. No background service or persistent
  setting; other screens keep normal screen timeout.
- **Version/tests:** app `0.5.1` → `0.5.2` (versionCode 7), native patch 2. Final verification:
  JVM 73/73, native 31, lint 0 errors, instrumentation 5/5 in 113.833 s including the new
  keep-screen-on set/clear and SPL weighting C→A assertions. See
  [release-0.5.2-verification.md](release-0.5.2-verification.md).

## Phase 5 — Transfer Function (delivered in 0.7.0)

- Dual-channel capture through external USB interfaces with independent input channels; reference
  and measurement streams aligned.
- Magnitude, phase, coherence, delay estimation and time alignment; averaging and trace capture.
- Validate with loopback and synthetic delay/filter fixtures before exposing results; clearly
  distinguish unaligned/incoherent data.

Delivered in 0.7.0: a separate native `TransferAnalyzer` (H1 magnitude, wrapped phase, ordinary
coherence, inverse-FFT cross-correlation delay + confidence, optional integer-delay reference
alignment), exponential averaging at 500 ms/2 s, FFT 2K–16K, atomic config/reset, a real 2-channel
input path reusing the selected microphone/USB device, and a cardless Transfer workspace with
touch readout, FFT/averaging controls, verification warnings, Reset averaging and explicit
captured-trace overlay. Host synthetic delay/gain/filter/incoherent/alignment fixtures pass
(7 cases). The built-in mic on the test phone returned identical duplicated channels; the UI marks
that "Verify channels" instead of presenting it as a valid measurement.

**Still open for full Phase 5 hardware sign-off:** an external USB interface with two genuinely
independent input channels and a physical loopback path with known delay/filter; generator-fed
excitation; channel swapping/non-default channel mapping; on-device accuracy validation of the
transfer and alignment under real hardware. See [0.7.0 verification](release-0.7.0-verification.md).

## Phase 6 — Impulse Response (delivered in 0.8.0)

- Captured IR, energy-time curve, arrival time, reflections, decay analysis, RT60 estimates and
  comparison; reference tests for known exponential decays and reflection delays.

Delivered in 0.8.0: coherence-gated H1→IR inverse FFT, bipolar IR and triangular-smoothed
energy-time curve chart, direct energy-peak arrival, −24 dB reflection peaks with extra distance,
Schroeder EDT/T20/T30 RT60 estimates bounded by the captured window, and Recapture with a
previous in-memory capture overlaid as thin-grey IR/ETC for comparison. Target JVM synthetic
references pass: known impulse/reflection delays and levels, causal delay sample, known
0.120 s T60 decaying carrier, mono/low-coherence refusal. The built-in duplicated mic is flagged
«Verify channels»; its delta IR is not claimed as a room measurement.

**Still open for full Phase 6 sign-off:** external USB interface with independent inputs and a
physical loopback/real-room reference for arrival/reflection/RT60 accuracy; a generated/triggered
impulse or chirp stimulus; per-band RT60 and noise-floor compensation; persistent saved IR
traces/session comparison/export. See [0.8.0 verification](release-0.8.0-verification.md).

## Phase 7 — Sessions & reporting (delivered in 0.9.0)

- Room 2.6.1 database v2 shipped with `sessions` / `traces` relation, FK cascade, exported schema
  and tested v1→v2 notes migration; DAO/repository persistence round-trip, rename, reopen, delete.
- Session library UI: create/name/reopen sessions, editable notes, saved trace cards with
  editable title/note/delete, session delete with confirmation/cascade, same-kind compare overlay
  (up to 3 saved traces), real CSV + self-contained SVG report export with full processed data.
- Save captured real H1 snapshots from Transfer Function and real IR snapshots from Impulse
  Response into sessions via picker or inline create. Versioned binary `TraceCodec` preserves
  every float and nullable decay value; no synthetic/seeded traces.

**Still open for full Phase 7 scope:** only Transfer and Impulse traces persist; existing DataStore
SPL runs are not migrated into Room and RTA/generator snapshots are not saved yet. No search/tags/
reorder, cross-session compare, PDF, share sheet/file import or cloud sync. Exports are saved to
app external Documents and are lost on app data clear/uninstall. See
[0.9.0 verification](release-0.9.0-verification.md).

## Phase 8 — Desktop (next)

- Reuse `engine/dsp` unchanged through a desktop adapter and a desktop UI shell for Windows,
  Linux and macOS; keep protocol/measurement semantics identical to Android where possible.

## Cross-phase definition of done

- Functional correctness over feature count; no mock measurement presented as live data.
- Documented DSP formulas/conventions and accuracy tests for every numeric feature.
- No blocking/allocation/logging in the real-time callback.
- Phone + tablet-width checks, dark/light theme pass, TalkBack/reduced-motion review where relevant.
- Lint 0 errors; host/native/unit/instrumentation tests green; evidence updated in `docs/`.
- Migration notes for the next phase and a clean working state.
