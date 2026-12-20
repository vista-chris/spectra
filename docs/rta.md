# SPECTRA RTA — measurement reference

Phase 2 adds a real, live Real-Time Analyzer to the verified Phase 1 input foundation. This
document records the signal-processing conventions, controls and limits so later phases (SPL,
transfer function, reporting) can build on the same definitions without ambiguity.

## 1. What the user gets

- Live fractional-octave RTA bars in **1/1, 1/3 and 1/6-octave** resolutions. (1/12 and 1/24
  were removed from the app in 0.6.1; the table below is historical native-core capability.)
- Switchable **Hann FFT line** display of the measured spectrum.
- **2K / 4K / 8K / 16K** FFT sizes with **50% overlap**.
- **Z (unweighted), A and C weighting** applied to the frequency spectrum.
- **Off / 0.5 s / 2 s** exponential power averaging.
- **Peak hold** with 12 dB/s decay and an explicit **Reset**.
- **Freeze / Resume** of the displayed trace without stopping the measurement.
- Tap-to-place **cursor** with frequency/level readout, plus an automatic **peak** readout.
- 60 / 90 / 120 dB display ranges on a 20 Hz–20 kHz logarithmic frequency axis.
- Truthful **IDLE / LIVE / STARTING / CHECK INPUT / FROZEN** states and disabled-looking fake data
  never appears. If the input is off, the graph area says so and offers the relevant input action.

All levels are **relative dBFS**, never calibrated SPL. A-weighting or C-weighting here is a
frequency-domain spectrum weighting; it is not the Phase 3 SPL time-weighting/calibration chain.

## 2. Signal path

```text
Oboe callback (audio thread)
  AndroidInputEngine::onAudioReady
    ├─ EngineCore::processInput → LevelAnalyzer (existing input monitor)
    └─ RtaAnalyzer::process (same callback, after the level meter)
         ├─ append channel 0 sample to the sliding window history
         ├─ at every N-sample frame: periodic Hann → radix-2 FFT
         ├─ single-sided PSD per bin → weighting gain² → exponential power average
         ├─ tone-calibrated FFT trace + ENBW-corrected fractional-octave band power
         └─ per-bin/band peak hold → TripleBuffer<RtaFrame>

JNI reader (Dispatchers.IO only, demand-driven by RTA screen)
  NativeInputEngine.nativeReadRta → reusable DoubleArray
    → RtaSpectrum (Kotlin model)
    → AudioEngineManager.rtaSpectrum StateFlow (≤20 Hz, new sequences only)
    → RtaRoute / RtaChart Canvas
```

The RTA runs inside the existing single-channel engine input. If a future adapter opens more than
one channel, Phase 2 uses channel 0; multichannel selection/averaging is not exposed. No extra
microphone permission or audio stream is created.

The FFT graph is computed on the audio thread only at frame boundaries and never allocates, takes
a lock, logs, or calls JNI. Large windows/twiddle tables/band candidates are prepared once in the
`RtaAnalyzer` constructor. A configuration change clears bounded buffers on the next audio block
and publishes a sequence-0 frame while the new history fills.

## 3. FFT conventions

- Window: periodic **Hann**, `w[n] = 0.5·(1 − cos(2πn/N))`, normalized by `Σw²`.
- FFT: radix-2, in-place, normalized for a single-sided spectrum. Positive bins `k = 1 … N/2−1`
  are retained; DC and Nyquist are excluded from the RTA display and band power.
- Overlap: 50%. After a frame, the last `N/2` samples are kept and the next `N/2` samples complete
  the following frame.
- Sample rate and FFT size both come from the actual running stream/settings. All tables below
  are for the phone's confirmed 48 kHz input.

| FFT size | Bin spacing | Hop | New frames/s | Display range coverage |
| ---: | ---: | ---: | ---: | --- |
| 2048 | 23.4375 Hz | 1024 | 46.875 | 20 Hz–20 kHz graph; bass resolved only to FFT limit |
| 4096 | 11.71875 Hz | 2048 | 23.4375 | same |
| 8192 (default) | 5.859375 Hz | 4096 | 11.71875 | same |
| 16384 | 2.9296875 Hz | 8192 | 5.859375 | same |

### 3.1 Two level conventions (why FFT and bands differ in normalization)

Let `X[k]` be the complex FFT of the windowed frame and `Σw²` the window energy. The single-sided
mean-square PSD estimate for bin `k` is:

```text
P[k] = 2·|X[k]|² / (N · Σw²)                      [mean square per bin]
```

`Σ P[k]` over the positive bins equals the signal's mean-square power (Parseval) when the whole
signal sits in those bins — this is the quantity used for **fractional-octave band aggregation**.
For a bin-centred full-scale sine, a single PSD bin is `−4.77 dBFS`; summing the main lobe recovers
`−3.01 dBFS` RMS. If we displayed raw PSD bins, every noise-like bin trace would read lower by the
window's equivalent noise bandwidth.

For the **FFT trace** SPECTRA displays tone-calibrated levels:

```text
ENBW = N·Σw² / (Σw)² = 1.5 for Hann
SdB[k] = 10·log10(P[k] · ENBW)                    [relative dBFS]
```

So a bin-centred full-scale sine reads about **−3.01 dBFS**, matching the input monitor's RMS
meaning, while broadband noise in a fractional-octave band is not inflated by the ENBW factor.
Hann scalloping still applies between bins; a tone between bins reads lower than its true RMS.
This is normal FFT analyzer behaviour and is why the left/right band levels remain the primary
broadband measurement.

Level floor is **−120 dBFS**. Powers below 1e−12 mean-square are clamped; values above are
converted with `10·log10`. Non-finite input samples are treated as zero for that sample. The
native values are floats; JNI widens to doubles for transport only.

### 3.2 Fractional-octave bands

Exact band centres follow the base-2 fractional-octave series:

```text
fc(k) = 1000 Hz · 2^(k/b)
lower = fc · 2^(−1/(2b))        upper = fc · 2^(+1/(2b))
```

where `b` is 1, 3, 6, 12 or 24. The familiar nominal labels (31.5 Hz, 1 kHz, 20 kHz…) are the
rounded display names of this exact series. Band power integrates the averaged PSD using the
overlap of each FFT bin's frequency cell with the band:

```text
cell(k)  = [(k−0.5)·Δf, (k+0.5)·Δf]        Δf = sampleRate / N
Bband    = Σ P[k] · overlap(cell(k), band) / Δf
band_dB  = 10·log10(max(Bband, 1e−12))
```

This preserves broadband noise power per Hz and a bin-centred tone's full main-lobe power when
the band contains it.

**Resolution honesty.** A band is only included when:

- its lower edge is at least 20 Hz and its centre is at most 20 kHz;
- its upper edge fits below 98% of Nyquist (its bar can extend past the 20 kHz graph edge, where
  it is clipped);
- its width is at least one FFT bin.

The low-frequency start therefore depends on the selected resolution and FFT size. Bands below
that limit are omitted, not fabricated by interpolation. Exact counts at 48 kHz:

| Resolution | 2048 FFT | 4096 FFT | 8192 FFT | 16384 FFT |
| --- | --- | --- | --- | --- |
| 1/1 octave | 9 bands, from 62.5 Hz | 10, from 31.3 Hz | 10, from 31.3 Hz | 10, from 31.3 Hz |
| 1/3 octave | 22, from 125 Hz | 25, from 62.5 Hz | 28, from 31.3 Hz | 29, from 24.8 Hz |
| 1/6 octave | 39, from 222.7 Hz | 45, from 111.4 Hz | 51, from 55.7 Hz | 57, from 27.8 Hz |

The first column is the resolved low-frequency start, not a claim that energy below it is absent.
At 8192/48 kHz the default 1/3-octave mode resolves 28 bands from 31.3 Hz through 20 kHz.

## 4. Weighting

Z is unweighted. A and C are frequency-domain gain curves evaluated at every FFT bin and applied
as a squared gain to the PSD before averaging, band integration and peak hold. They follow the
IEC 61672 A/C formula with the standard normalizing constants:

```text
f1 = 20.598997 Hz   f2 = 107.65265 Hz   f3 = 737.86223 Hz   f4 = 12194.217 Hz

R_A(f) = f4² f⁴ / ((f²+f1²) · sqrt((f²+f2²)(f²+f3²)) · (f²+f4²))   × 10^(2.00/20)
R_C(f) = f4² f² / ((f²+f1²)(f²+f4²))                              × 10^(0.06/20)
```

The squared magnitude multiplies bin power. Reference values checked by the host tests include
A(1 kHz) ≈ 0 dB, A(100 Hz) ≈ −19.1 dB, C(100 Hz) ≈ −0.3 dB; at 20 Hz A ≈ −50.4 dB,
C ≈ −6.2 dB. Weighting is an analysis/display choice and can be changed live. A/C levels in the
RTA remain relative dBFS; they are **not** calibrated dB(A)/dB(C) SPL.

## 5. Averaging, peak hold and freeze

**Exponential power averaging** is applied to each weighted PSD bin:

```text
α = 1 − exp(−hopDuration / τ)         τ = 0.5 s or 2 s; Off ⇒ α = 1
Pavg[t] = Pavg[t−1] + α · (P[t] − Pavg[t−1])
```

The first complete frame initializes the average (no attack from zero). Band powers and the
tone-calibrated trace are derived from the averaged PSD. The effective frame rate depends on FFT
size because the overlap is always 50% (see table in §3).

**Peak hold** runs on the displayed (averaged) levels:

```text
peak[t] = max(level[t], peak[t−1] − 12 dB/s · hopDuration)
```

It decays 12 dB per second and is held separately for every FFT bin and every active band. Reset
restarts accumulation from the next computed frame's current level. Changing FFT size, weighting,
averaging, band resolution or peak-hold state resets analysis state (including peak hold).

**Freeze** is a UI-level hold of the last rendered `RtaSpectrum` object. Audio and native analysis
keep running; Resume returns to the newest frame. If the input stops while frozen, the frozen
trace stays visible with a notice until Resume. Settings changes while frozen continue to apply to
the live analysis behind it.

## 6. Live configuration protocol

`RtaConfig` contains `fftSize`, `bandFraction`, `averagingMillis`, `weighting` and `peakHold`. It is
packed into one `uint32_t` (`kRtaInvalidConfig` when invalid):

| Bits | Field |
| --- | --- |
| 0–1 | FFT option index (2048/4096/8192/16384) |
| 2–4 | band fraction index (1/3/6/12/24) |
| 5–6 | averaging index (0/500/2000 ms) |
| 7–8 | weighting code (Z=0, A=1, C=2) |
| 9 | peak-hold enabled |

Kotlin sends `configureRta(...)` through JNI. `EngineCore::configureRta` validates and atomically
stores the packed value; the audio thread compares it at its next `processInput` call. No stream
restart is needed. Changing settings clears the current FFT history/average/peak state and
publishes an empty frame (sequence 0) until the first new frame is ready. Kotlin displays the
“Waiting for the first FFT frame” state in the meantime.

`RtaAnalyzer` uses one single-writer/single-reader `TripleBuffer<RtaFrame>` for frames, separate
from the Phase 1 telemetry buffer. `RtaFrame` is fixed-capacity: 8191 positive bins and 256
bands, with active `binCount`/`bandCount` values in the header. Only complete frames are read.
The reader is the RTA poll coroutine; it stops when no RTA screen subscribes to
`AudioEngineManager.rtaSpectrum`.

### JNI read layout (`nativeReadRta`, returns count of doubles)

| Doubles | Contents |
| --- | --- |
| `0..15` header | sequence, sampleRate, fftSize, hopSize, binCount, bandCount, bandFraction, binSpacingHz, averagingMillis, weightingCode, peakHoldEnabled, enbw, spectraComputed, 0, 0, 0 |
| next `binCount` | tone-calibrated `spectrumDb` (array index 0 is bin k=1) |
| next `binCount` | `peakHoldDb` |
| next `bandCount` | `bandDb` |
| next `bandCount` | `bandPeakDb` |
| next `bandCount` | `bandCentreHz` |

A zero sequence means no frame is currently available (stopped, reset, or waiting for samples).
The Kotlin parser checks header, counts, capacity and sequence before producing an immutable
`RtaSpectrum` value.

## 7. RTA screen and controls

The route is `spectra://instrument/rta` (also reached from Home's RTA card or Measurements). The
Phase 1 preview placeholder for RTA is replaced by the real workspace. Icons remain limited to
the five global destinations and the back affordance; RTA actions use text.

- **Graph card:** status pill, live band/FFT canvas, metadata (`sample rate · FFT · band or bin
  spacing`), Stop input, Freeze/Resume, automatic peak readout, tap cursor (snapped to an actual
  bin/band, with Clear) and the uncalibrated-level note.
- **View controls:** Display Bands/FFT; amplitude range 60/90/120 dB.
- **Analysis controls:** weighting Z/A/C; FFT size 2K/4K/8K/16K; averaging Off/0.5 s/2 s; band
  resolution 1/1, 1/3, 1/6 (disabled while FFT display is selected); peak-hold switch and Reset.
- **Idle states:** “Spectrum is off” placeholder with the single truthful `InputActionButton`
  (Enable microphone / Open settings / Start input / Try again / Engine unavailable), plus
  permission/error/starting copy. No chart or fabricated trace is shown before real input arrives.
- **Persistence:** all six analysis settings (FFT size, bands, averaging, weighting, peak hold,
  view) are saved through DataStore and applied when the RTA opens/starts. Read-modify-write of
  settings is atomic in DataStore so rapid taps cannot overwrite one another. Amplitude range,
  cursor and freeze are transient UI state.

The RTA graph itself is a Compose `Canvas` with no chart library. The FFT trace is drawn as the
maximum tone-calibrated bin per horizontal column (log-frequency mapping), so narrow peaks cannot
be hidden by decimation. Bars use the exact fractional-octave edges from each centre; peak hold
uses an amber tick/dashed line. The chart is purely a view of measured `RtaSpectrum` values.

## 8. Deliberately not in Phase 2

- No calibrated SPL, microphone sensitivity, SPL weighting/time response or Leq (Phase 3).
- No digital input gain/trim control. Oboe/Android owns input gain in this phase; adding an
  unlabelled digital gain would not be a calibrated instrument control. This item from the
  preliminary Phase 2 plan is intentionally deferred.
- No trace capture, saving, CSV/report export or trace comparison (Phase 7).
- No zoom/pan, user-defined markers beyond one tap cursor + automatic peak, or user bands.
- No multichannel averaging or external-interface channel selection (later dual-channel phases).
- No guarantee of absolute amplitude accuracy against an external source; Phase 2 is validated
  by native numeric fixtures (sine/noise/weighting references) and real-device live checks.

## 9. Validation summary

Native host tests (10 RTA cases) cover configuration packing/validation, 1 kHz-equivalent tone
level at every FFT size, Hann lobe/ENBW math, band counts/edge resolution rules, broadband noise
band calibration, exponential-average recurrence, peak-hold decay/reset, A/C reference values,
silence/invalid samples and live EngineCore reconfiguration. See
[`engine/dsp/tests/rta_tests.cpp`](../engine/dsp/tests/rta_tests.cpp) and
[phase-2-verification.md](phase-2-verification.md).

On the device, Compose instrumentation tests start real input, verify 1/3-octave and FFT displays
appear with a live PEAK, switch display, stop input and return. A 15-second live RTA capture
reported 2,880 frames, 0 janky frames (modern metric) and no missed vsync on the final 0.2.0 build;
this is a smoke-level frame statistic, not a frame-time guarantee for every device.
