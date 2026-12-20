# SPECTRA 0.8.0 — Phase 6 Impulse Response

**Release:** 0.8.0, versionCode 11. APK: [SPECTRA-0.8.0-debug.apk](../SPECTRA-0.8.0-debug.apk)
(33,681,220 bytes, SHA-256
`E54FB85C99C3CB55313746E917C5C5210EC93ACC66F0C5668A04A30AF21FD636`).

This continues directly from Phase 5's separate dual-channel H1 path. Phase 6 adds a time-domain
**Impulse Response** workspace derived only from the measured H1; it never substitutes synthetic IR
or fills a missing response with fake data.

## 1. Phase 6 delivered

### IR reconstruction (`feature/impulse/ImpulseMath.kt`)
- Takes one live/frozen **dual-channel `TransferSpectrum`** (channel 1 reference, channel 2
  measurement). Mono or a frame with no bin above the coherence gate returns `null` — no IR is
  shown.
- Excludes every bin with **coherence < 0.50** (configurable gate), converts the remaining H1
  magnitude (dB) and wrapped phase to complex values, Hermitian-mirrors the spectrum and performs
  a radix-2 **inverse FFT** to get the bipolar, uncalibrated time-domain IR.
- `TransferFrame` stores positive bins 1..N/2−1 and has no measured DC/Nyquist bin. The missing
  real edge coefficients are estimated from the nearest measured bin magnitude (or zero when
  gated) so the inverse transform does not introduce an alternating edge error. This is a stated
  reconstruction approximation, not measured DC data.
- Default 8K FFT at 48 kHz gives a **170.7 ms** captured IR window; 16K gives 341.3 ms. Longer
  decay than the window is explicitly unavailable, not extrapolated.

### Energy-time curve, arrival, reflections, decay
- **ETC** = 10 log10 of smoothed squared IR energy relative to its peak. Smoothing is a centered
  triangular **0.8 ms** energy window at 48 kHz. This bridges oscillatory zeros in band-limited
  IRs without the circular Hilbert tail that an analytic-signal envelope leaves at the end of a
  short captured window.
- **Arrival time**: index of the ETC peak, shown as ms and sample index. No arbitrary «direct
  onset» threshold is claimed; it is the direct energy peak.
- **Reflections**: local ETC maxima after the direct arrival, threshold −24 dB relative to peak,
  at least 0.5 ms after direct and ≥0.8 ms apart, top 6 sorted by time. Shown as relative ms,
  relative dB, and extra path distance using c = 343 m/s. This is peak finding on the bounded
  measured window, not a claim to identify every room reflection.
- **RT60 estimates** via Schroeder backward integration of the ETC energy from direct arrival to
  the window end:
  - **EDT** fit over 0…−10 dB;
  - **T20** fit over −5…−25 dB, converted to −60 dB slope;
  - **T30** fit over −5…−35 dB, converted to −60 dB slope.
  A fit requires at least 12 samples in range and the decay to reach the lower threshold inside
  the window. The hero «RT60 ESTIMATE» uses **T30**, falling back to **T20** with a "limited decay
  range" label; EDT-only or insufficient decay displays «—» rather than inventing a value. The
  decay row always shows EDT/T20/T30 separately with «— = threshold not reached inside this IR
  window».

### App surface
- New cardless **ImpulseRoute / ImpulseDeck** (`feature/impulse/ImpulseScreen.kt`) reachable from
  **Measure → Impulse Response** and the existing `spectra://instrument/impulse` route.
  `Instrument.isAvailable` now includes Impulse. Measurements hero/progress updated to Phase 6 of
  8; Generator, Instrument overview and Transfer footer progress also show the current Phase 6.
- Reuses the Phase 5 genuine stereo-capture path: entering the workspace opens the selected input
  with `preferredChannels = 2` (same capture contract as Transfer); leaving restores normal mono
  monitoring (verified on-device).
- Before capture: concise explanation, source summary (FFT size, IR window, sample rate,
  coherence gate, accepted-bin %), duplicate-channel / coherence warnings, and **Capture IR**.
- Captured result:
  - source summary and the same **Verify channels** warning for identical duplicated built-in
    channels;
  - low-coherence warning when fewer than half of measured bins pass the gate;
  - arrival time + sample, RT60/T30/T20/EDT readouts;
  - **IR/ETC chart** (`impulse-ir-graph`): violet bipolar IR over the full window, green ETC from
    0 to −60 dB, amber direct-arrival and reflection markers, time-axis labels in ms;
  - reflection rows and «No reflections above −24 dB…» empty state;
  - Recapture IR / Clear IR controls. After a Recapture, the previous captured IR and ETC are
    overlaid as thin grey traces with a `Compare · previous capture (thin grey)` legend
    (comparison is against the previous in-memory capture; identical captures overlay invisibly).
- The built-in duplicated stereo on the test phone produces a single delta at arrival 0.000 ms,
  no reflection peaks above −24 dB, no full T30 fit and an amber «Verify channels» notice. It is
  **not** presented as a valid independent room measurement.

## 2. Targeted verification

Per standing instruction **no full suite was run**. Only new/touched paths were run.

| Check | Result | Evidence |
| --- | --- | --- |
| JVM `ImpulseMathTest` — 5 synthetic tests | **5 tests, 0 failures, 0 errors, 0.142 s** | [unit log](evidence/release-0.8.0-impulse-math-unit.txt) |
| On-device `impulseResponseCapturesIrChartAndRestoresMono` | **OK (1 test), 25.166 s** | [device log](evidence/release-0.8.0-impulse-focused.txt) |
| On-device `primaryNavigationRevealsEverySection` on final 0.8.0 | **OK (1 test), 40.114 s** | [navigation log](evidence/release-0.8.0-navigation-focused.txt) |

**Reference assertions in `ImpulseMathTest`:**
1. **Known impulse/reflection train** at 48 kHz, 8192 samples: direct at 0; reflections at
   **1.0 ms** = **−6.0206 dB** = +**0.343 m**, and **3.0 ms** = **−12.0412 dB** = +**1.029 m**.
   Measured values: 1.0 ms / −6.0206 dB / 0.343 m and 3.0 ms / −12.0412 dB / 1.029 m.
2. **Known causal delay** at sample 137 (2.854 ms) recovers arrival index **137** and no
   reflections.
3. **Known exponential decay** — a zero-mean 2 kHz carrier under an envelope with
   **T60 = 0.120 s**, 8192 samples @48 kHz. Measured: EDT **0.12000002 s**, T20 **0.12000001 s**,
   T30 **0.119999886 s**. Arrival is index 24 (0.5 ms) because the centered energy window halves
   the first carrier lobe at the t=0 boundary; this boundary behaviour is documented in the test.
   Final ETC is below −86 dB inside the window.
4. **Mono / low coherence** — fewer than all bins coherent (0.2 everywhere) returns `null`; a mono
   frame returns `null`; a mixed frame with bad low bins still reconstructs with
   `reliableFraction < 1` and finite IR energy.
5. **Pure delta/reflection train** proves delay/level/distance; no reliance on injected fake IR.

**Focused device flow (fresh `pm clear`):**
Measure → Impulse Response → wait for real 2-channel input and ≥4 averaged H1 frames → Capture IR
→ `impulse-ir-graph` appears → screenshots 48/49 → Recapture IR → previous-capture compare legend
appears → screenshot 50 → Back and Home → wait until input telemetry is running with
`channelCount == 1` (stereo released, mono restored).

## 3. Screenshots

- [48-impulse-response-ir.png](screenshots/48-impulse-response-ir.png) — captured IR/ETC chart,
  arrival, RT60 estimate area, duplicate-channel warning on the built-in mic, decay readouts.
- [49-impulse-decay-reflections.png](screenshots/49-impulse-decay-reflections.png) — same capture
  with Decay fit row (EDT value; T20/T30 «—») and Reflections section.
- [50-impulse-compare.png](screenshots/50-impulse-compare.png) — after Recapture IR, showing the
  `Compare · previous capture (thin grey)` legend; the previous in-memory IR/ETC is overlaid on
  the chart (identical built-in delta captures overlay invisibly).
- [02-measurements.png](screenshots/02-measurements.png) — Phase 6 hero "Sound, in time." and
  Impulse Response marked available.
- [43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) — previous Phase 5
  reduced 10 sp top labels still present in the 0.8.0 focused navigation capture.

## 4. Honest limitations / still open for hardware sign-off

- **No external USB dual-channel interface and no physical loopback were attached during this
  run.** On-device capture therefore used the built-in mic that reports 2 channels but duplicates
  one mic (0 dB, coherence 1.00, zero delay). The app flags this as «Verify channels» and the
  resulting delta IR is not evidence of real-room accuracy.
- Independent USB/loopback validation of IR arrival, reflections and RT60 against a reference
  measurement remains open. Synthetic host-side references cover math, sign, level, delay and
  decay slope only.
- IR comes from an averaged continuous dual-channel H1; **no impulse/chirp stimulus is generated
  by this app**, no trigger/phase-lock, no fractional-sample IR alignment (the Phase 5 integer
  reference alignment can be used before capture), no windowing choices, no per-band RT60, no
  noise-floor compensation, and no session persistence/export yet. RT60 is bounded by the
  170.7/341.3 ms FFT window and is an estimate, not certified room acoustics.
- Captured IR is in-memory for the current workspace only; saving/compare/report is Phase 7 work.
- No full native/JVM/instrumentation/lint suite or tablet recapture was run for 0.8.0.
