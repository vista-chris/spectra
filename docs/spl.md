# SPECTRA SPL — measurement reference

Phase 3 adds a real, calibrated **Sound Pressure Level** meter (app `0.3.0`) to the Phase 1 input
foundation and Phase 2 RTA. This reference records the detectors, calibration arithmetic, UI
behaviour, persistence and deliberate limits. It is a measurement aid, **not a certified sound
level meter**.

## 1. What the user gets

- **Real time-domain frequency weighting:** Z (true bypass), A and C implemented as causal IIR
  filters on the live input samples. A/C are not cosmetic labels or frequency-domain RTA bins.
- **Fast and Slow RMS detectors:** 125 ms and 1 s exponential time constants over the weighted
  signal. Peak is also computed separately as the largest absolute weighted sample since reset.
- **Leq, max, min, peak and elapsed time:** Leq is the energy average of the selected frequency
  weighting over the current interval; max/min are extrema of the selected Fast/Slow level.
- **Explicit calibration workflow:** capture a live Z-weighted Fast reading for a known reference
  (for example a 94 dB, 1 kHz acoustic calibrator), store an offset, edit/recalibrate it, or clear
  it. SPL is **never shown without a valid active calibration**.
- **Truthful uncalibrated state:** SPL cards show an em dash; the live reference is shown only in
  **dBFS**. A/C/Z weighting and Fast/Slow still operate and update; no dB SPL is fabricated.
- **Bounded saved runs:** an explicit **Save run** snapshots the calibrated interval (Leq, peak,
  max, selected weighting/time mode, duration, timestamp and the calibration values used), up to
  20 newest-first entries persisted in DataStore. A saved snapshot is immutable even if the live
  calibration is later cleared or replaced.
- All existing RTA, navigation, permissions, reduced-motion and foreground-only audio lifecycle
  behaviour is unchanged.

## 2. Signal path and threading

```text
Oboe callback → EngineCore::processInput
  ├─ LevelAnalyzer (Phase 1 input monitor, relative dBFS)
  ├─ RtaAnalyzer   (Phase 2 FFT/fractional octave, independent triple buffer)
  └─ SplAnalyzer   (Phase 3 time-domain weighting + detectors)
       ├─ Z bypass / A biquad cascade / C biquad cascade
       ├─ Fast and Slow RMS detectors, peak, min/max, Leq, elapsed
       └─ TripleBuffer<SplFrame> publish once per input block

JNI nativeReadSpl (Dispatchers.IO, only while SPL screen subscribes)
  → SplReading StateFlow (new sequence at ≤20 Hz)
  → SplRoute applies SplCalibration (if any) and renders only calibrated values as dB SPL
```

`SplAnalyzer::process` is the only audio-thread entry. It uses fixed arrays/precomputed
coefficients; there is no allocation, lock, log, file I/O or JNI call in the callback. The
filter design and coefficients are prepared when the sample rate becomes known. `SPL` uses
channel 0 of the interleaved input, like the RTA.  All three weighting paths (Z, A, C) run
simultaneously, so changing the display weighting is instant and the integrated Leq for each
weighting has the same measurement start time.

`SplFrame` is a fixed POD-like structure published through its own single-writer/single-reader
`TripleBuffer<SplFrame>`. The newest complete block wins; no queue/back-pressure reaches audio.
`resetForStream()` publishes empty sequence 0 at stream start/stop/error; `requestReset()` is
thread-safe and starts a new measurement at the beginning of the next callback block (sequence
stays monotonic). The Kotlin flow emits null on empty frames, so a stopped stream cannot leave a
stale SPL reading on screen.

## 3. Frequency weighting design

IEC 61672-1 defines the A and C magnitude curves analytically from four corner frequencies:

```text
f1 = 20.598997 Hz    f2 = 107.65265 Hz    f3 = 737.86223 Hz    f4 = 12194.217 Hz

A(f) = (f4² f⁴) / ((f²+f1²) · sqrt((f²+f2²)(f²+f3²)) · (f²+f4²)) × 10^(2.00/20)
C(f) = (f4² f²) / ((f²+f1²)(f²+f4²))                              × 10^(0.06/20)
```

Their resulting analog pole/zero prototypes are:

```text
A(s) = K_A s⁴(s² + b₁s + b₀) / [(s+ω1)²(s+ω2)(s+ω3)(s+ω4)²]   (degree 6)
C(s) = K_C s²(s² + b₁s + b₀) / [(s+ω1)²(s+ω4)²]                 (degree 4)
```

The two spare finite zeros (`s² + b₁s + b₀`) start as a double zero at −2·fs (a pure digital
delay after bilinear mapping) and give the fitted prototype room to cancel the bilinear
frequency warp. Every realizable digital filter has a conjugate-symmetric response around
Nyquist, so no digital filter can track an analog curve past Nyquist.

### 3.1 Fitted prototype instead of plain bilinear

Plain bilinear transformation maps the analog response at
`2 f_s tan(π f / f_s)` to digital frequency f. At 48 kHz that is ~15.8 dB too low at the A-curve's
20 kHz point. SPECTRA instead fits the analog pole/zero prototype at the bilinear-warped
frequencies: for each sample rate, the free denominator/zero coefficients are fitted on a dense
log grid (257 points from 10 Hz to min(20 kHz, 0.995·Nyquist)) to the IEC analytic target, with
the prototype anchored at the warped 1 kHz point. The fitted prototype is then bilinear-transformed
into cascaded biquads and normalized to exactly 0 dB at 1 kHz.

This is an offline measurement-math design embedded as small coefficient tables in
`engine/dsp/src/spl_analyzer.cpp`; there is no BLAS, dynamic allocation or fit running on the audio
thread. All fitted sample rates and their measured dense-grid residuals are:

| Sample rate | Worst A residual | Worst C residual |
| ---: | ---: | ---: |
| 8 000 Hz | 0.011 dB | 0.018 dB |
| 11 025 Hz | 0.023 dB | 0.028 dB |
| 16 000 Hz | 0.044 dB | 0.047 dB |
| 22 050 Hz | 0.066 dB | 0.069 dB |
| 32 000 Hz | 0.076 dB | 0.077 dB |
| 44 100 Hz | 0.033 dB | 0.036 dB |
| 48 000 Hz | 0.065 dB | 0.066 dB |
| 64 000 Hz | 0.003 dB | 0.003 dB |
| 88 200 Hz | 0.001 dB | 0.001 dB |
| 96 000 Hz | <0.001 dB | <0.001 dB |
| 176 400 / 192 000 / 384 000 Hz | <0.001 dB | <0.001 dB |

These are residuals against the analytic design goal over the stated fit band, not a compliance
test or a traceable calibration of the microphone/phone. Native host tests additionally feed
synthesized tones at 20, 100, 1000, 10000 and 20000 Hz (48 kHz), and 100/1k/10k Hz at 44.1 and
96 kHz, and check the C++ A/C responses against the same formulas within ±0.22 dB.

Other sample rates use the **plain bilinear prototype** (no fit) and set `SplFrame.weightingFit = 0`.
The SPL UI then shows a warning that high-frequency weighting accuracy may be reduced. At tested
48 kHz and other fitted rates the notice is absent. The preferred input request is 48 kHz; the
phone's actual stream was 48.0 kHz.

### 3.2 Biquad processing

Each analog quadratic or linear factor is converted with the bilinear substitution
`s = 2fs (1 − z⁻¹)/(1 + z⁻¹)`. A has three cascaded biquads (spare numerator quadratic/one
denominator pair, s²/second denominator pair, s²/two linear poles). C has two biquads. Every
section is normalized by its own a0; one section's numerator is additionally scaled so the whole
cascade is exactly 0 dB at 1 kHz. Direct-form-II-transposed state is carried in doubles.

Z is a true bypass (`y = x`), with no hidden high-pass; DC therefore contributes to Z levels as
the input presents it. Android's input path and the phone microphone themselves roll off below
the audible band. The weighting state is reset with the measurement interval.

## 4. Time weighting and metrics

All level outputs are derived from the mean-square of the frequency-weighted sample stream. The
floor is **−120 dBFS**. Non-finite input samples are treated as zero and do not poison detector
state.

| Output | Definition |
| --- | --- |
| `fastDbFs` | One-pole RMS detector on weighted power with τ = **125 ms**: `state += (1−exp(−1/(fs·τ)))·(x²−state)` |
| `slowDbFs` | Same with τ = **1 s** |
| `peakDbFs` | `10·log10(max(x²))` since reset — largest **instantaneous** weighted sample (full-scale sine = 0 dBFS peak, −3.01 dBFS RMS) |
| `fastMaxDbFs` / `fastMinDbFs` | Extrema of the Fast detector since reset (tracked in the power domain so intra-block peaks are not missed) |
| `slowMaxDbFs` / `slowMinDbFs` | Extrema of the Slow detector since reset |
| `leqDbFs` | `10·log10(Σ x² / N)` over all weighted samples since reset (the selected weighting's Leq) |
| `elapsedMillis` | `floor(sampleCount × 1000 / sampleRate)` since reset |

The first audio block after stream start or Reset initializes both Fast and Slow detectors to that
block's mean square, avoiding a fake ramp from zero. Every subsequent sample uses the exact
exponential recurrence above; a level step after a silent first block follows
`1 − exp(−t/τ)` as verified by host tests. `requestReset()` clears filter state, detectors,
extrema, peak, energy integral and elapsed time. `Save run` does not stop or reset the live
measurement; `Reset` does not clear calibration or saved history.

Leq is computed for all three weightings over the same interval; selecting Z/A/C switches which
L{eq} and which time-weighted extrema are shown. Fast/Slow selection does not change Leq or Peak.
Peak's reference convention (instantaneous amplitude) differs from the RMS-based Fast/Slow
numbers, so Peak naturally reads higher for a sine: roughly 3 dB for the same sine amplitude.

The roadmap's Phase 3 scope names Fast/Slow/Peak. An IEC "Impulse (I)" detector is not implemented
in this phase; it is not hidden behind a label.

## 5. Calibration and SPL arithmetic

The native detector is deliberately calibration-free. It publishes **relative dBFS**; the app
holds the single user calibration and performs:

```text
offsetDb = calibratorLevelDbSpl − measuredZFastLevelDbFs
SPL(level, weighting, time) = levelDbFs[weighting, time] + offsetDb
```

- **Measured reference:** live **Z-weighted Fast** dBFS from the native frame at the moment the
  dialog's Save button is used. Z·Fast is used because a 1 kHz calibrator is normally used and
  A(1k)≈C(1k)≈Z(1k)≈0 dB; calibrating with a different-frequency reference requires correcting for
  that weighting difference. The dialog recommends a 1 kHz calibrator.
- **Allowed ranges:** calibrator/reference level 40–160 dB SPL; measured live Z Fast level between
  −110 dBFS and +20 dBFS; timestamp must be positive; at most 200 characters of note (trimmed).
  Calibration is refused if the reference is silent, not live, or below the usable range. All
  ranges are validated in the pure Kotlin model and again by the repository before write.
- **Offset persistence:** `spl_calibrator_level_db`, `spl_measured_level_dbfs`,
  `spl_calibrated_at_ms`, `spl_calibration_note` in the existing Preferences DataStore. If the
  stored values are incomplete or fail validation, the app treats the calibration as absent.
- **Display rule:** `SplMath.splDb(levelDbFs, floorDbFs, calibration)` returns null when there is
  no valid calibration or when the native level is at/below the floor. The UI then shows an em
  dash. dB SPL unit labels are attached only when a valid calibration exists; uncalibrated live
  input may be displayed as Z·Fast dBFS for calibration only.
- **Clear / change:** Clear removes the calibration keys immediately; all SPL values revert to em
  dashes in the uncalibrated state. Replacing calibration changes future readings; saved runs keep
  their original calibration snapshot.
- **Scope:** this is one scalar offset. It does not model microphone frequency response, directivity,
  wind/body effects, A/C tolerance class or a traceable acoustic calibrator. The UI and docs state
  that the phone is not certified as a sound level meter.

Example: a live Z Fast reading of −58.0 dBFS for a 94.0 dB SPL reference gives
offset = +152.0 dB. A subsequent A-weighted Fast level of −61.6 dBFS displays
−61.6 + 152.0 = 90.4 dB SPL.

## 6. Native frame / JNI layout

`nativeReadSpl(handle, out)` fills a caller-provided reusable `DoubleArray` of 32 values:

| Index | Header |
| --- | --- |
| 0 | sequence (0 = no frame) |
| 1 | sampleRate (Hz) |
| 2 | elapsedMillis |
| 3 | sampleCount |
| 4 | floorDbFs (−120) |
| 5 | weightingFit (1 = fitted IEC prototype table; 0 = plain bilinear fallback) |
| 6 | weightingCount (=3) |
| 7 | reserved |

For weighting indices Z, A, C in that order, eight values each occupy indices `8 + w*8` to
`15 + w*8`:

```text
fastDb, slowDb, fastMaxDb, slowMaxDb, fastMinDb, slowMinDb, peakDb, leqDb
```

All levels are dBFS. Kotlin's `AudioEngineManager.parseSpl` validates the header/count and maps
the 3 blocks to `SplReading.levels` (`SplLevels`). Only newer sequences are emitted; a null frame
emits null. The flow is `WhileSubscribed(5 s)` and is consumed only by the SPL route. Reading the
frame does not block audio; `nativeReadSpl` copies from the triple buffer on the IO thread.

The native tests call `SplAnalyzer` directly and through `EngineCore`; Android JNI is built by the
same CMake target used for the app.

## 7. UI notes

- **Hero card:** `SOUND PRESSURE LEVEL`, selected weighting/time mode, engine pill, badge
  `CALIBRATED` or `UNCALIBRATED`, huge numeric value (only when calibrated and above floor), optional
  unit, state/body/action truthfully chosen for off/starting/error/permission/waiting. When
  running: Reset, Save run (enabled only when a calibrated, non-silent interval exists) and Stop
  input; elapsed time; Max, Min, Peak, Leq cells.
- **Calibration card:** heading, active/no-active state, calibrator reference line, offset at a
  glance, set date, optional note, live Z·Fast reference in dBFS, Edit/Clear or Calibrate, and a
  non-certified disclaimer. Calibrate/Edit are enabled only for a live reading above the usable
  reference threshold; Clear is always available. The dialog shows the current live reference,
  a decimal calibrator-level field defaulting to 94.0, an optional note and inline validation.
- **Analysis card:** Frequency weighting segmented Z/A/C; Time weighting segmented Fast/Slow with
  detector descriptions. Settings are persisted immediately as `spl_weighting` and
  `spl_time_weighting` using atomic DataStore updates. They remain in effect when the screen is
  reopened. The fallback accuracy notice appears if the live frame's `weightingFit` is false.
- **Saved runs:** newest-first list of up to 20 cards. Each row shows the weighted Leq (LAeq/LCeq/
  LZeq), peak, selected weighting/time max, duration and timestamp. Clear history removes all
  entries. Runs are explicit snapshots; stopping input or leaving the app does not silently save.
- **Footer:** non-certification + weighting-design notes and PhaseProgress(current = 3 of 8).
- Icons stay at the Phase 1 vocabulary (five primary destinations + back). SPL actions are text;
  the only decorative surfaces are cards/hairlines, consistent with the design system.

`SplSettings`, `SplCalibration` and `SplRun` are pure Kotlin model types. `SplRunCodec` is a
versioned newline-delimited string (numeric/enum fields plus URL-base64 note), bounded to 20 runs
and tolerant of malformed lines. This is intentionally a small preference payload until the Room
session store lands in Phase 7; **no Room schema is introduced in Phase 3**.

## 8. Deliberate limits and deferred work

- Calibrated **dB SPL** is available only from a user-supplied offset and live data; no factory
  microphone calibration or acoustic calibrator is bundled or verified by this repository.
- No Impulse (I) detector, no SEL/sound-exposure, no percentile statistics (Ln), no 1/3-octave
  spectral SPL breakdown, no tone/event detection.
- No automatic gain control, microphone frequency response correction, windscreen/directivity
  correction, or external-input sensitivity profile.
- No background/foreground-service capture; no audio capture while locked/backgrounded.
- No CSV/report export or Room sessions yet; saved runs are a bounded local preference list.
- No certified instrument claim. Device frame-time tests and calibration-accuracy checks against
  a laboratory acoustic source remain outside this phase; the evidence records that gap.
- Phase 2's RTA remains unchanged in semantics (relative dBFS only; A/C there is spectral, not
  time-domain SPL weighting). The two instruments share the input stream but not calibration.
