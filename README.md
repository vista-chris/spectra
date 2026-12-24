# SPECTRA

**Professional audio measurement & analysis for Android — built in validated phases.**

SPECTRA is an original, dark-first measurement workspace for live-sound engineers, system
technicians, studio engineers and acoustic professionals. Phase 1 established the architecture,
design system, adaptive shell and a real audio engine foundation. Phase 2 added a real live
Real-Time Analyzer. Phase 3 added an explicitly calibrated SPL meter. Phase 4 added a real Signal
Generator on a separate Oboe output path, with output routing, level safeguards and soft fades.
**Release 0.6.0 redesigns the Signal Generator around a sine frequency ruler, a round Play/Stop
button and a horizontal dBFS RMS fader; removes ACTUAL OUTPUT; moves output routing to a Settings
form selector; removes card borders so controls blend with the background; removes LIVE/IDLE
status badges app-wide; and adds microphone selection in Settings with top-mic preference.**
**Release 0.6.1** restyles the dashboard top controls as the same rounded segmented control used
by the generator; centers BANDS/AVG/WEIGHT equally above SPL; removes the duplicate Audio I/O entry
from Tools (Audio I/O lives in Settings); makes Settings cardless like the generator with generous
section spacing; and removes the **1/12 and 1/24 OCT** band choices (now 1/1, 1/3, 1/6 only).
**Release 0.7.0 continues to Phase 5 — Transfer Function:** a real native dual-channel H1
analyzer (magnitude, wrapped phase, coherence, delay estimation, optional reference alignment and
explicit trace capture) with a cardless graph workspace and honest duplicated-channel / incoherent
warnings. The dashboard top segmented labels were reduced to 10 sp.
**Release 0.8.0 continues to Phase 6 — Impulse Response:** coherence-gated H1→IR inverse FFT,
bipolar IR + smoothed energy-time curve chart, direct arrival, relative reflection peaks and
bounded EDT/T20/T30 Schroeder decay estimates, with the same dual-channel capture and honest
built-in duplicated-channel warning.
**Release 0.9.0 continues to Phase 7 — Sessions & Reporting:** real Room v2 library
(sessions/traces relation with explicit v1→v2 migration), saving frozen measured Transfer/Impulse
payloads, names/notes, reopen, same-kind compare overlay, full-sample CSV export and
self-contained SVG graphical report.
**Release 0.10.0 — Studio redesign:** reference-style soft light phone dock (Home · Analyze ·
centered accent-colour Play button · Sessions · Settings), Play opens the real Signal Generator,
Tools page removed, and Analyze / Real-Time Analyzer / SPL screens redesigned while keeping the
active app palette (no forced white page background).
**Release 0.10.1 — design revert + dock polish:** previous Measurements/Analyze, Real-Time
Analyzer and SPL designs restored; the compact studio dock remains — canvas-blended black,
app-accent selected tab and **66 dp center Play at the same icon level** (opens Signal Generator),
Tools removed.
**Release 0.11.0 — cardless studio + Play ripples:** Measurements is now a minimal flat list
(no hero, phase story, progress, badges or cards); RTA and SPL are rebuilt as cardless
canvas-first workspaces like the Signal Generator; pressing the center Play button sends three
accent ripples outward from the button while the dashboard fades into the Signal Generator page
(300 ms, reduced-motion aware).
**Release 0.11.1 — final polish:** Analyze instrument-row titles reduced to 18 sp and the centered
66 dp Play button gets a stronger app-accent shadow/glow; cardless pages, dock and ripple
transition are unchanged.
**Release 0.12.0 — signed release + polish:** short one-line descriptions restored under each
Analyze instrument (13 sp), Play glow softened to a quiet accent halo, and a signed, non-debuggable
release APK is published in [`releases/`](releases/SPECTRA-0.12.0-release.apk).
**Release 0.13.0 — final motion/visual polish:** Play glow is a single perfectly even radial halo
(no clipped/offset shadow); Analyze shows the full two-sentence description for every instrument;
all pages now use the Settings-style staggered `Reveal` entrance (Home modules, Analyze, RTA, SPL,
Generator, Sessions, Transfer, Impulse; existing Settings/Devices/Overview animations retained).

![SPECTRA live dashboard with SPL, Spectro and RTA](docs/screenshots/25-dashboard-live-all.png)

![SPECTRA Signal Generator playing with frequency ruler and level fader](docs/screenshots/22-generator-live-sine.png)

> **SPECTRA 0.13.0** (cardless Analyze/RTA/SPL + Play ripple transition + app-wide Reveal). The main page opens the
> shared microphone automatically after Android permission and shows SPL, Spectro and RTA without a
> Start tap. The unbadged SPL number without calibration is still an **estimate** at the fixed
> +120 dB phone-mic reference; use the full SPL workspace for calibrated dB SPL. Phase 5–7
> (Transfer Function, Impulse Response and Sessions/Reporting) are delivered. Independent external
> USB/loopback hardware validation and Phase 8 Desktop remain open. See
> [Live dashboard reference](docs/live-dashboard.md),
> [0.13.0 verification](docs/release-0.13.0-verification.md), [0.12.0 verification](docs/release-0.12.0-verification.md), [0.11.1 verification](docs/release-0.11.1-verification.md), [0.11.0 verification](docs/release-0.11.0-verification.md), [0.10.1 verification](docs/release-0.10.1-verification.md), [0.9.0 verification](docs/release-0.9.0-verification.md),
> [0.8.0 verification](docs/release-0.8.0-verification.md),
> [0.7.0 verification](docs/release-0.7.0-verification.md), [0.6.1 verification](docs/release-0.6.1-verification.md), [0.6.0 verification](docs/release-0.6.0-verification.md), [Roadmap](docs/roadmap.md),
> [Generator reference](docs/generator.md), [SPL reference](docs/spl.md) and [RTA reference](docs/rta.md).

## What works in this build

| Capability | State in release 0.9.0 |
| --- | --- |
| Five-section phone dock (0.10.0) | **Home · Analyze · center accent Play · Sessions · Settings** — soft light rounded studio dock; Analyze = Measurements; center Play opens the Signal Generator. **Tools page removed** (`spectra://tools` removed). Tablet side rail has the four remaining top-level tabs. |
| Adaptive layout | Compact `< 600 dp`; medium rail `600–999 dp`; expanded rail `≥ 1000 dp`; dashboard stacks on phones, goes two-column at ≥720 dp content width and scrolls instruments in short landscape viewports; RTA chart height adapts at `≥ 600 dp`; Generator workspace stretches at tablet width |
| Design system | Dark-first Material 3 theme + light theme, Inter + JetBrains Mono, original mark; CamLink-like warm-gold accent (#F5B85C) on dark surfaces; flat opaque workspace surfaces; **dashboard and Settings are cardless/borderless** so controls blend into the background; rounded segmented controls. No frosted glass remains anywhere |
| **Live dashboard (0.7.0)** | **Automatic microphone start; horizontal-line SPL meter (calibrated or phone-mic estimate), smooth 20 Hz–20 kHz upward green/yellow/red Spectro, borderless live RTA and Spectro on a shared axis, touch-only RTA crosshair, top rounded segmented control for RTA / SPL / SPECTRO / PAUSE with reduced 10 sp labels, three equally centered BANDS / AVG / WEIGHT controls above SPL (1/1, 1/3, 1/6 OCT only), display kept awake while on the dashboard; no LIVE/IDLE pills or ESTIMATE label** |
| **Transfer Function (Phase 5, 0.7.0)** | **Real dual-channel capture (channel 1 reference, channel 2 DUT) into a separate native H1 analyzer:** magnitude dB, wrapped phase, ordinary coherence, cross-correlation delay estimate + confidence, optional integer-delay reference alignment; FFT 2K–16K and 0.5 s/2 s averaging; touch frequency readout; coherence quality shading; explicit in-memory captured-trace overlay (3 max); unavailable state for mono; **“Verify channels” warning** when the input looks like duplicated mono; no fabricated response for mono/incoherent input. Cardless workspace reachable from Measure → Transfer Function. |
| **Impulse Response (Phase 6, 0.8.0)** | **Time-domain IR reconstructed from real dual-channel H1:** bins below coherence 0.50 excluded; Hermitian-mirrored inverse FFT; bipolar IR + smoothed energy-time curve (0.8 ms squared-energy window); direct energy-peak arrival in ms/samples; reflection peaks above −24 dB with relative time, dB and extra distance (c=343 m/s); Schroeder EDT/T20/T30 RT60 estimates from −0/−10, −5/−25 and −5/−35 dB fits, shown «—» when the decay threshold is not reached inside the IR window; duplicate-channel and low-coherence warnings; IR bounded by the 170.7/341.3 ms FFT window. Cardless workspace under Measure → Impulse Response. |
| **Sessions & Reporting (Phase 7, 0.9.0)** | **Room 2.6.1 library** (`spectra_sessions.db`, schema v2, explicit v1→v2 notes migration, FK cascade session→traces) with real Transfer/Impulse payload BLOBs via versioned binary `TraceCodec`. Create/name sessions, edit notes, save captured Transfer/IR snapshots from their workspaces via picker/create dialog, reopen, edit/delete traces, delete sessions. Select up to 3 same-kind saved traces for a **real compare overlay** (H1 magnitude or ETC dB). **Export CSV** (every stored bin/sample + reflections/RT60) and self-contained **SVG graphical report** to app external Documents/spectra-exports with full path shown. No seeded/fake traces. |
| Live input monitor | Foreground-only Oboe input now auto-started by the dashboard after permission; real relative RMS/peak dBFS, actual sample rate and live trace remain in the full workspaces |
| RTA (Phase 2, trimmed 0.6.1) | Live fractional-octave bands at **1/1, 1/3 and 1/6 OCT only**, Hann FFT line, 2K/4K/8K/16K FFT, 50% overlap, spectral Z/A/C weighting, **None/Fast(0.5 s)/Slow(2 s) averaging** (fresh default None), peak hold + Reset, Freeze/Resume, cursor, automatic peak, 60/90/120 dB scales |
| SPL (Phase 3) | True time-domain Z/A/C weighting, Fast 125 ms and Slow 1 s RMS detectors, instantaneous peak, Max/Min, Leq, elapsed time; explicit calibration dialog, Edit/Clear, bounded saved runs (20) with calibration context |
| **Generator (Phase 4, redesigned 0.6.0)** | Real native sine, white noise, pink noise, and linear/logarithmic phase-continuous looping sweeps; 20–20000 Hz tone range; **sine frequency via horizontal log ruler, round Play/Stop button, horizontal Level dBFS RMS fader**; live sine-frequency edits without reopening; **no ACTUAL OUTPUT section, no generator cards/borders** |
| **Generator output** | Dedicated Oboe output engine, System default or explicit Android output endpoint, exclusive/low-latency attempts with shared/mono fallbacks, actual stream format/rate/channels/burst/sharing telemetry |
| **Generator safeguards** | 20 ms linear fade-in/out, 10 ms level smoothing, tone ceiling −4 dBFS RMS, noise ceiling −18 dBFS RMS, hard sample ceiling ±0.98 FS, clipped-sample counter, high-level confirmation, route/waveform/sweep/level locked while live |
| **Audio focus** | `AUDIOFOCUS_GAIN` requested before opening; denial prevents start with a notice; any focus loss stops output and shows a notice; output keeps playing across pages and in the background until stopped; the dock Play button becomes Stop while active |
| Audio engine | Independent C++17 `spectra_core`, lock-free telemetry and RTA/SPL frame buffers, Oboe input and output adapters built from source |
| Device inventory | Android-reported inputs/outputs with channel counts and sample rates; Generator can explicitly target an output endpoint and reports the actual opened device |
| Error handling | Oboe input/output configuration fallback, route/disconnect supervisor, bounded reconnect attempts, explicit error states and technical detail |
| Preferences | Theme, haptics, dashboard RTA/SPL/Spectro visibility, six RTA settings, SPL weighting/time + validated calibration + runs, Generator waveform/curve/frequency/sweep/level/route, microphone device ID, Transfer FFT/averaging/alignment persisted in DataStore with atomic updates |
| Interaction | Press feedback, animated navigation, page transitions, staggered reveals, segmented controls, switches, dialogs; LIVE and IDLE pills removed app-wide, with transient CONNECTING / CHECK INPUT / UNAVAILABLE / OUTPUT ERROR states kept |
| Reduced motion | Follows the Android animator-duration scale and removes translation, pulse and stagger motion |
| Deep links | `spectra://home`, `measurements`, `tools`, `sessions`, `settings`, `devices`, `instrument/{key}` — `rta`, `spl`, `transfer` and `generator` open real workspaces |
| Tests | 0.9.0 verification is **targeted only**: JVM `Phase7SessionUnitTest` (5 codec/export cases), on-device Room `Phase7SessionStoreTest` (2: migration + DAO/reopen/cascade), on-device sessions UI end-to-end (1: create/notes/save 2 traces/reopen/compare/export/persist) and navigation (1). 0.8.0 had targeted JVM `ImpulseMathTest` (5), device IR test + nav. Earlier 0.7.0 had targeted native transfer tests (7), model (3), device transfer/nav. Historical 0.5.2 baseline was 31 native / 73 JVM / lint 0 errors / 5 instrumentation; no full suite rerun was done for 0.6.0, 0.6.1, 0.7.0, 0.8.0 or 0.9.0. |

**Explicitly not in this build:** calibrated acoustic output or speaker measurement, acoustic
calibrator validation, one-shot sweep trigger, arbitrary phase, EQ/correction, WAV playback or
recording, generator history/reports, MIDI/external automation, background microphone capture,
independent external USB/loopback transfer/IR validation, channel swapping, generator-fed
excitation, per-band RT60, SPL/RTA trace migration, cross-session compare, PDF/share export,
Phase 8 desktop. These
belong to later phases or hardware validation and are not simulated. RTA/SPL remain separate input
instruments; using them on speaker output needs an external acoustic/loopback path.

## The Signal Generator at a glance

- **Real native signal generation.** `SignalGenerator` in `engine/dsp` produces:
  - **Sine:** phase-continuous oscillator, 20–20000 Hz requested range, limited to 0.45 × actual
    stream rate at run time.
  - **White noise:** seeded `xorshift64*` uniform generator, unit-RMS normalized, deterministic on
    every fresh stream start.
  - **Pink noise:** the same seeded source through the seven-state Paul Kellet filter, normalized
    to unit RMS. Host tests check its PSD slope against an averaged RTA spectrum.
  - **Sweep:** 20–20000 Hz start<end, 0.1–60 s duration, linear or logarithmic trajectory, phase-
    continuous looping (not one-shot); frequency guarded at 0.45 × actual stream rate.
- **Levels are digital dBFS RMS.** A −20 dBFS RMS sine peaks at −16.99 dBFS; the UI clearly labels
  these as digital stream targets, not calibrated SPL. Sine/sweep max −4.0 dBFS RMS; noise max
  −18.0 dBFS RMS; hard sample ceiling ±0.98 FS. Levels at or above −6 dBFS RMS for sine/sweep need
  an explicit “I understand this may produce a loud test signal” acknowledgement before Start.
  There is no automatic acoustic calibration, volume override or speaker response correction.
- **Routing lives in Settings 0.6.0.** The generator page no longer has an OUTPUT ROUTING card or
  ACTUAL OUTPUT facts. **Settings → Signal Generator output** is a form-style dropdown
  (`SpectraFormSelector`) listing System default plus Android-reported outputs with kind/channel/
  sample-rate detail. It is disabled while output is running. A saved route that disappears blocks
  Play with an explicit warning instead of silently falling back. Built-in speaker was explicitly
  selected from that Settings selector during on-device verification.
- **Fades and safe stop.** Every fresh stream fades in linearly over 20 ms. Stop output requests a
  20 ms fade-out; the control thread waits for silence before closing the stream. Output keeps
  playing across workspace pages and while the app is backgrounded until stopped; the center dock
  Play button switches to a Stop icon while active. Audio focus loss also stops output and shows a notice.
- **Redesigned controls 0.6.0.** The sine frequency is a horizontal logarithmic **ruler selector**
  (20 Hz–20 kHz, major ticks 20/50/100/200/500/1k/2k/5k/10k/20k, drag or accessible SetProgress)
  with a large mono readout. The transport is a prominent circular **Play button** (gold triangle;
  changes to a square and Stop label while active). The level is a **horizontal fader**
  (`Slider`, −80…−4 dBFS RMS tone / −80…−18 noise) with numeric readout. The generator has **no
  card surfaces or borders**; controls blend into the page background. Waveform, sweep curve,
  sweep start/end/duration, level and route persist in DataStore. Waveform, sweep and level lock
  while output is active; sine frequency can be changed live via the ruler without reopening the
  stream. Invalid sweep text is never saved and the last valid setting remains active.

## The Live Dashboard at a glance

- **Open and it is already listening.** `LifecycleEventEffect(ON_START)` calls the existing real
  Oboe input start whenever SPECTRA becomes visible with `RECORD_AUDIO` granted. On first run the
  normal Android permission dialog is launched automatically; after Allow, the dashboard becomes
  live with no Start tap. Backgrounding still stops input; returning to the app starts it again.
- **Three real instruments on the main page:**
  - **SPL** — a single horizontal green/yellow/red line with a white value knob, large readout,
    weighting/time descriptor and MAX. Uses the saved Phase 3 calibration when valid
    (`CALIBRATED`), otherwise reads immediately as an uncalibrated phone-mic estimate at a fixed
    `+120.0 dB` reference. The visible `ESTIMATE` badge was removed by design; the estimate is
    still disclosed in accessibility text, is never saved as calibration, and the full SPL
    workspace still requires calibration for dB SPL and runs.
  - **Spectro** — real FFT-derived waterfall on the shared **20 Hz–20 kHz** log axis, drawn
    directly on the background with bilinear smoothing and a soft outer edge fade. Each new frame
    enters at the bottom; older frames move **upwards** (72-frame bounded history). Its frequency
    rows follow the selected fractional-octave banding: 10/30/60 rows for 1/1, 1/3 and 1/6
    (1/12 and 1/24 bands were removed in 0.6.1).
  - **RTA** — borderless live fractional-octave bars on the same 20 Hz–20 kHz axis, with peak
     readout and dB grid. For 1/6 the dashboard uses a 16K analysis FFT locally and adaptive bar
     gaps so the bands are resolved instead of overlapping. Touching the graph shows
    a vertical + horizontal dBFS crosshair on RTA and the shared vertical frequency line on
    Spectro; both clear on finger-up.
- **Three equally aligned settings above SPL.** `BANDS 1/3 OCT ▾` · `AVG NONE ▾` · `WEIGHT A ▾` are
  centered in equal thirds above the meter. BANDS selects **1/1, 1/3 or 1/6 OCT** and drives both
  graphs (1/12 and 1/24 removed). AVG is
  **None / Fast / Slow** (0 ms / 0.5 s / 2 s exponential power averaging; fresh default None).
  **WEIGHT is SPL frequency weighting** — Z / A / C, fresh default A — persisted to the existing
  SPL settings and applied immediately to the weighted live SPL value/descriptor (e.g. `SPL C …`);
  time weighting Fast/Slow stays in the full SPL workspace. Labels, selected values and chevrons
  share the same neutral grey (not accent gold). All three persist to the full workspaces, and the
  row stays visible whenever any dashboard module is shown.
- **Screen stays awake on the dashboard.** The dashboard adds
  `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` to the Activity window while composed and
  clears it on leaving (unless it was already set), so the live display does not idle-timeout;
  other screens keep normal timeout and the power button still works.
- **Toggle modules on the page.** RTA, SPL and SPECTRO are four equal-weight top actions alongside
  Pause/Resume, which sits immediately after SPECTRO. Enabled modules use accent icon + text only
  (no background/border); hiding one leaves the shared input running. Visibility persists in
  DataStore (all on by default). Pause stops the single input and freezes the plots; Resume starts
  it again. There is no dashboard brand header, no LIVE pill/word and no PAUSED label.
- **Consistent audio colours.** Green / yellow / red (`#22C55E` / `#FACC15` / `#EF4444`) is one
  shared measured-level palette for the SPL meter, RTA bars/peak pip and Spectro intensity. RTA
  presentation thresholds are −36 dBFS (yellow) and −12 dBFS (red). These are presentation
  mappings only, not calibrated safety limits.
- **CamLink-like warm accent + cardless graphs.** Interactive chrome uses gold `#F5B85C`
  (`#E2A84A` / `#FFD596` supports) for the app accent, launcher mark, bottom navigation, enabled
  graph controls and background-less `↗ OPEN` actions. The dashboard has **no card surfaces**:
  its graphs and controls sit directly on the page background with theme-aware grid/axis lines.
  Other workspaces retain flat SPECTRA surfaces. Viewport adaptation covers phone portrait, wide
  two-column tablet and a scrollable short-landscape layout.

Read [Live dashboard reference](docs/live-dashboard.md) for models, auto-start lifecycle,
spectrogram math, SPL-estimate rules, accessibility and responsive details. Read the full
[Generator reference](docs/generator.md) for native DSP definitions, output engine
and JNI telemetry, audio-focus semantics, models and limits. SPL details remain in
[docs/spl.md](docs/spl.md); RTA details remain in [docs/rta.md](docs/rta.md).

## Screens

- **Home / Live dashboard** — auto-live cardless page: four equal top actions (RTA, SPL, SPECTRO,
  Pause/Resume), three-column BANDS/AVG/WEIGHT settings above SPL, horizontal SPL line, smooth 20–20k Spectro on the
  shared RTA axis, borderless fractional-octave RTA bars, touch-only shared cursor lines and
  background-less `↗ OPEN` actions to the full workspaces, and keep-screen-on while the dashboard
  is visible. No brand header, LIVE word or ESTIMATE badge.
- **Measurements** — Phase 6 hero "Sound, in time." and the real instrument lineup (RTA, SPL,
  Transfer Function and Impulse Response).
- **Transfer Function (Phase 5)** — cardless dual-channel H1 workspace: magnitude/phase/
  coherence plots with touch readout and coherence shading; delay ms/samples + correlation
  confidence; optional reference alignment; FFT 2K–16K; averaging Fast 0.5 s / Slow 2 s; Reset
  averaging; Capture trace / Captured trace overlay / Clear traces; explicit mono-unavailable and
  duplicated-channel “Verify channels” warnings. See [0.7.0 verification](docs/release-0.7.0-verification.md).
- **Impulse Response (Phase 6)** — cardless time-domain workspace: Capture IR from live dual-
  channel H1; bipolar IR + energy-time curve chart (violet IR, green ETC, amber direct/reflection
  markers); arrival time + sample; RT60 hero (T30, T20 fallback) and EDT/T20/T30 decay row;
  reflection rows with relative ms/dB/extra distance; Recapture/Clear IR with previous-capture
  thin-grey IR/ETC comparison overlay; «Verify channels» and
  low-coherence warnings. See [0.8.0 verification](docs/release-0.8.0-verification.md).
- **RTA** — live bands/FFT graph, peak/cursor readouts, Freeze, display range, weighting, FFT size,
  averaging, band resolution, peak-hold switch/Reset and phase footer.
- **SPL** — calibrated/uncalibrated hero, max/min/peak/Leq/elapsed, calibration card/dialog,
  Z/A/C and Fast/Slow controls, saved runs and phase footer.
- **Tools** — the real Signal Generator entry and routing note; the duplicate Audio I/O card was
  removed in 0.6.1.
- **Signal Generator** — cardless page with OUTPUT SIGNAL summary, round Play/Stop button,
  WAVEFORM selector, **sine frequency ruler** with large readout, **horizontal Level
  (dBFS RMS) fader**, sweep/noise controls where applicable, safety/footer. No ACTUAL OUTPUT and
  no OUTPUT ROUTING section.
- **Sessions (Phase 7)** — real Room library: empty/create state, session list with trace counts,
  detail with editable name/notes, saved trace cards (H1/IR summaries, Edit note/title, Delete),
  same-kind compare overlay (up to 3), CSV + self-contained SVG report export and delete-session
  cascade. Captured Transfer traces and IR snapshots are saved through SessionPickerDialog.
- **Settings** — **cardless, flat layout like the generator**, with generous spacing between
  section groups (the section label and content form one group). Theme, haptics, audio monitor,
  calibration and **Audio I/O** action, **microphone form selector** (Automatic top/back-built-in
  preference), **Signal Generator output form selector**, diagnostics.
- **Audio I/O** — opened from **Settings → Audio → Audio I/O**; actual input stream and
  Android-reported device inventory.

More captures are in [docs/screenshots](docs/screenshots/README.md), including the final
graph-first dashboard (25), module-off states (26–28), paused dashboard (29), primary navigation
(30), widescreen (31), banding menus/resolutions (35, 36), averaging menu/Fast (37, 38),
SPL frequency-weighting menu/C-selected (39, 40), redesigned generator idle/playing/stopped
(21, 22, 23), Settings output-route selector (41), Settings microphone selector (42), plus the
refreshed RTA/SPL captures without LIVE/IDLE badges, dashboard rounded segmented top with reduced
10 sp labels (43, 30), cardless Settings (44), Tools without Audio I/O (03), Phase 5 Measurements
(02), and the real dual-channel Transfer Function live/captured-trace captures (46, 47). The obsolete 1/24 capture was
removed with the band choice.

## Architecture at a glance

```text
:app  (Compose UI, navigation, MainViewModel, manual DI, RTA canvas, SPL UI, Generator UI)
  │
  ├── :core:designsystem  (theme, fonts, components, minimal icon set)
  ├── :core:model         (pure Kotlin: Rta*, Spl*, SplCalibration/SplRunCodec, Generator*,
  │                        GeneratorOutputStatus, UserPreferences)
  ├── :core:data          (DataStore preferences incl. atomic RTA/SPL/Generator settings,
  │                        validated calibration, bounded runs, Generator output device ID)
  └── :core:audio         (device/snapshot repo, AudioEngineManager, SignalOutputManager,
          │                 NativeInputEngine + NativeOutputEngine JNI owners; input metrics/parsers)
          ├── engine/android  AndroidInputEngine + AndroidOutputEngine + JNI — Oboe 1.11.2 prefab
          └── engine/dsp      spectra_core: EngineCore, LevelAnalyzer, RtaAnalyzer, SplAnalyzer,
                              SignalGenerator, TripleBuffer
```

The DSP core contains no Android/JNI/Oboe/UI dependency. The input callback is allocation-, lock-,
log- and JNI-free; it feeds the input meter, RTA at hop boundaries and SPL every block through
independent triple buffers. The **separate output engine** owns its own Oboe stream and
`SignalGenerator` in its output callback; control changes reach it through a lock-free settings
mailbox. No mutable state is shared between the input and output audio callbacks. Calibration is
in Kotlin/model, never in the audio thread; the Generator is digital dBFS only.

Read [Architecture](docs/architecture.md) and [Design system](docs/design-system.md) for the full
contracts and decisions.

## Build locally

### Prerequisites

- JDK 17 or newer (verified with JDK 21)
- Android SDK platform 35, build-tools 35.x, platform-tools
- NDK `27.2.12479018`, CMake `3.22.1` (SDK component)
- Android device/emulator API 26+
- `local.properties` with `sdk.dir=...` (present locally; ignored by git)

Oboe is resolved from Google Maven as a Prefab package; Gradle 8.9 is provided via the wrapper.

### Commands

```powershell
# Set JAVA_HOME and ANDROID_HOME for your machine, then:
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :core:model:test :core:audio:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug        # 0 errors
.\gradlew.bat :app:connectedDebugAndroidTest   # needs an unlocked Android device/emulator
```

Host-side C++ core tests use CMake + Ninja + a host compiler:

```powershell
cmake -S engine/dsp -B engine/dsp/build -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build engine/dsp/build
ctest --test-dir engine/dsp/build --output-on-failure
```

The runnable **signed release build** is
[releases/SPECTRA-0.13.0-release.apk](releases/SPECTRA-0.13.0-release.apk) (also
`SPECTRA-0.13.0-release.apk` in the workspace root): app `0.13.0`, versionCode 18;
28,847,747 bytes; SHA-256 `C5E6FC3B694C293DEFEF504DB0E0252FDD2E9EF0C474197799C629ADB84B919B`.
It is a non-debuggable release signed with the local SPECTRA release key (certificate details in
[0.13.0 verification](docs/release-0.13.0-verification.md)); the key/`keystore.properties` are
intentionally not committed. Release build: `./gradlew :app:assembleRelease` with local signing
properties present. The prior debug artifacts and
0.10.x/0.9.x/0.8.x/0.7.x/0.6.x/0.5.x dashboard and Phase 5–7 APKs remain as historical artifacts in the workspace root.

### Trying SPECTRA

1. Open **SPECTRA** → allow the automatically shown Android microphone permission dialog. The
   dashboard starts the real input by itself; no Start tap is needed. After a denial, use
   `Enable microphone` or `App settings`.
2. **RTA** and **SPL** work as in Phases 2/3. SPL calibration uses a live Z·Fast reference and an
   explicit known reference dB SPL.
3. **Generator:** choose the output route first in **Settings → Signal Generator output**
   (or leave System default). Then **Tools → Signal Generator**. Choose the waveform; for sine,
   drag the frequency ruler. Set the horizontal Level fader low — the default sine target is
   −20 dBFS RMS. If high-level confirmation is needed, acknowledge it before the round Play
   button. The button changes to a stop square while playing. While playing only sine frequency
   (the ruler) stays editable; Stop to alter level, waveform or sweep. The generator page shows
   no ACTUAL OUTPUT facts and no routing list.
4. **Stop** with the same round button or the center dock Stop button from any top-level page; it
   fades and closes the stream. Navigation and backgrounding leave the generator running until
   stopped. Android media volume is still under user/system control — lowering SPECTRA's digital
   level does not change Android volume. The Generator is not a calibrated acoustic source.
5. Use **Settings → Audio → Audio I/O** to inspect Android-reported endpoints and the active
   input stream. Audio I/O was removed from Tools because it was a duplicate entry point.

Deep links can open a workspace directly:

```powershell
adb shell am start -a android.intent.action.VIEW -d spectra://instrument/generator -n com.spectra.app/.MainActivity
adb shell am start -a android.intent.action.VIEW -d spectra://instrument/spl -n com.spectra.app/.MainActivity
adb shell am start -a android.intent.action.VIEW -d spectra://instrument/rta -n com.spectra.app/.MainActivity
adb shell am start -a android.intent.action.VIEW -d spectra://devices -n com.spectra.app/.MainActivity
```

### Debug-only QA hooks

Debug builds accept `--ez spectra_debug_start_input true` on the launch intent to start the input
after a normal Android permission grant. RTA debug builds also accept `--es spectra_debug_rta_view
bands|fft`, `--es spectra_debug_rta_weighting z|a|c`, `--ei spectra_debug_rta_fft
2048|4096|8192|16384`, `--ei spectra_debug_rta_band 1|3|6|12|24`, `--ei spectra_debug_rta_averaging
0|500|2000` and `--ez spectra_debug_rta_peak true|false`. SPL calibration and Generator start are
intentionally **not** settable by debug extras: verification uses the real calibration dialog/live
reference and the real Generator Start output button (ADB tap on its actual UI node for the manual
output check). These hooks are guarded by `BuildConfig.DEBUG` and never bypass Android permission.

## Repository layout

| Path | Purpose |
| --- | --- |
| `app/` | Android application: Activity, navigation shell, screens incl. `feature/rta`, `feature/spl`, `feature/generator`, `MainViewModel`, adaptive layout |
| `core/designsystem/` | Theme, typography, reusable Compose components, six-icon navigation vocabulary |
| `core/model/` | Pure Kotlin models/defaults incl. RTA/SPL/Generator settings, calibration/runs, Generator limits/status — no Android dependency |
| `core/data/` | DataStore preferences incl. atomic RTA/SPL/Generator updates, validated calibration and bounded runs |
| `core/audio/` | Device discovery, `AudioEngineManager` (input telemetry/RTA/SPL flows), `SignalOutputManager` (output status/audio focus), JNI wrappers and native build wiring |
| `engine/dsp/` | Independent C++17 DSP core (`EngineCore`, `LevelAnalyzer`, `RtaAnalyzer`, `SplAnalyzer`, `SignalGenerator`, `TripleBuffer`), CMake and host tests |
| `engine/android/` | Oboe input adapter + supervisor, separate Oboe output adapter + supervisor, JNI bridges (telemetry/RTA/SPL/Generator) and page-size link flags |
| `docs/` | Architecture, design system, [Generator reference](docs/generator.md), [SPL reference](docs/spl.md), [RTA reference](docs/rta.md), verification evidence, roadmap and screenshots |
| `scripts/fetch_lucide_icons.mjs` | Reproducible generator for the minimal icon subset |
| `licenses/` | Font and icon licences |

## Quality gates

- **0.13.0 verification is targeted, not a full suite.** Focused debug tests on same sources:
  studio navigation **OK (1 test), 23.972 s**, RTA **14.609 s**, SPL **34.602 s**, generator
  **17.882 s**, Sessions regression **27.325 s**. Signed non-debuggable 0.13.0 release installed
  and smoke-tested on device (all four complete descriptions + titles found; Play reaches real
  Signal Generator). App-wide Reveal: automatic for every SpectraPage entry after the static
  header; Home module area uses same Reveal; existing Settings/Devices/Overview reveal retained.
  Evidence, symmetric-glow details and test-only scroll fix:
  [0.13.0 verification](docs/release-0.13.0-verification.md).
- **0.12.0 verification is targeted, not a full suite.** Debug instrumentation on same sources:
  studio navigation **OK (1 test), 28.932 s**, Play ripple transition **OK (1 test), 5.133 s**.
  Signed non-debuggable release assembled and verified by `apksigner` v2; installed on Xiaomi and
  smoke-tested with fresh data: Analyze hierarchy found all eight title/description strings;
  tapping Play reached the real Signal Generator (`Signal Generator`, `OUTPUT SIGNAL`,
  `1 kHz sine`). Evidence: [0.12.0 verification](docs/release-0.12.0-verification.md).
- **0.11.1 verification is targeted, not a full suite.** Final-APK focused studio flow
  **OK (1 test), 15.231 s** and Play ripple transition **OK (1 test), 4.995 s**; screenshots
  confirm 18 sp instrument-row text and the stronger app-accent glow/shadow on the 66 dp Play
  button without changing its size. Evidence: [0.11.1 verification](docs/release-0.11.1-verification.md).
- **0.11.0 verification is targeted, not a full suite.** Cardless Analyze / RTA / SPL screens
  verified with focused studio flow **OK (1 test), 20.002 s**, RTA live bands/FFT **17.219 s**,
  SPL calibration/save/history/stop **47.910 s**, full generator routing **16.744 s**, Sessions
  regression **25.763 s**. New play-origin ripple transition test
  `playRippleTransitionAppearsWhileOpeningGenerator` **OK (1 test), 5.249 s**: captures real
  mid-transition frame, checks `nav-ripple-transition`, advances past 300 ms, confirms generator
  opens and overlay is removed. Reduced-motion skips the overlay. Evidence, screenshots and
  honest flake notes: [0.11.0 verification](docs/release-0.11.0-verification.md).
- **0.10.1 verification is targeted, not a full suite.** Final-APK focused studio test
  `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` **OK (1 test), 14.947 s** on the
  restored previous Measurements/Analyze, RTA and SPL pages; confirms Tools absent, studio dock
  present, previous Analyze hero/list cards open RTA and SPL, and centered **66 dp app-accent
  Play** opens the real Signal Generator. Dock is canvas-blended black with no border; selected
  Home/Analyze/Sessions/Settings and Play use `SpectraTheme.colors.primary` only. Evidence:
  [0.10.1 verification](docs/release-0.10.1-verification.md).
- **0.10.0 verification is targeted, not a full suite.** Final APK focused studio test
  `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` **OK (1 test), 20.414 s**:
  Tools absent, four tabs plus centered app-accent play at the same icon level, Analyze redesign,
  real RTA + SPL workspaces from their tiles, and center Play opens the real Signal Generator.
  Focused RTA (13.771 s), SPL (31.984 s), full generator (15.910 s), and Sessions regression
  (27.436 s) also passed on the 0.10.0 build. Final dock: black `canvas` colour with no border
  (blends with background), app accent for selection/play/overlines; page backgrounds remain
  active theme (dark on the test device, never forced white). Evidence and corrections:
  [0.10.0 verification](docs/release-0.10.0-verification.md).
- **0.9.0 verification is targeted, not a full suite** (per request). JVM
  `Phase7SessionUnitTest` **5 tests, 0 failures, 0 errors** (TraceCodec exact round-trip and
  corruption rejection; CSV every bin/sample + reflections/RT60; escaped self-contained SVG with
  real polylines; valid empty session export). On-device Room `Phase7SessionStoreTest`
  **OK (2 tests), 0.218 s** (raw v1→v2 migration preserves rows + adds default notes; DAO/repo
  round-trip, rename, DB close/reopen, trace delete, FK cascade). On-device
  `sessionsCreateSaveCompareExportAndPersist` **OK (1 test), 28.480 s** (create named session +
  notes, save two frozen real H1 traces from Transfer, reopen via Room, select both and draw the
  compare overlay, write real CSV+SVG to app Documents and verify files, navigate away/back and
  verify rows). On-device navigation **OK (1 test), 26.913 s**. Evidence and honest scope:
  [0.9.0 verification](docs/release-0.9.0-verification.md). Real exported samples:
  [CSV](docs/evidence/release-0.9.0-sample-session-export.csv) and
  [SVG report](docs/evidence/release-0.9.0-sample-session-report.svg).
- **0.8.0 verification is targeted, not a full suite** (per request). New JVM
  `ImpulseMathTest` **5/5 tests, 0 failures, 0 errors**: synthetic reflection train recovers
  1.0 ms / −6.02 dB / +0.343 m and 3.0 ms / −12.04 dB / +1.029 m; causal delay sample 137 is
  recovered as arrival sample 137; a known 0.120 s T60 decaying 2 kHz carrier gives EDT
  0.12000 s, T20 0.12000 s, T30 0.11999 s; mono/low-coherence frames return no IR.
  On-device `impulseResponseCapturesIrChartAndRestoresMono` **OK (1 test), 25.166 s** (including
  Recapture previous-capture comparison) and `primaryNavigationRevealsEverySection`
  **OK (1 test), 40.114 s**. Evidence and limitations:
  [0.8.0 verification](docs/release-0.8.0-verification.md). No external USB interface or physical
  loopback was attached; the phone's duplicated built-in channels produce a delta with a «Verify
  channels» warning and no claimed RT60.
- **0.7.0 verification is targeted, not a full suite** (per request). New native
  `spectra_transfer_tests` **7/7 cases PASS** (delayed-gain magnitude/phase/coherence/delay,
  frequency-dependent filter, incoherent noise, alignment, reset, mono unavailable, config
  packing). JVM `TransferModelTest` **3/3 PASS**. Focused on-device
  `transferFunctionCapturesDualChannelH1AndTrace` **OK (1 test), 21.490 s** (real 2-channel
  built-in capture, ~4 averaged frames, captured trace overlay, Back→Home restores mono channel
  count 1). Focused navigation **OK (1 test), 27.464 s** (new Phase 5 copy + 10 sp top labels).
  Evidence and limitations: [0.7.0 verification](docs/release-0.7.0-verification.md). No external
  USB interface/loopback was attached; the phone's built-in duplicated stereo channels are
  explicitly flagged “Verify channels” in the UI and in screenshot 46.
- **0.6.1 verification is targeted, not a full suite** (per request). Updated model band-list test
  `RtaSettingsTest` passed. Focused on-device tests on 0.6.1: primary navigation + dashboard
  segmented controls **OK (2 tests), 72.473 s** (includes Tools without Audio I/O, cardless
  Settings, Audio I/O in Settings, dashboard band dropdown without 1/12 or 1/24); microphone
  selector **OK (1 test), 9.734 s**; generator flow **OK (1 test), 17.826 s**; RTA workspace after
  trimming fine bands **OK (1 test), 21.042 s**. Evidence and screenshots are linked from
  [release-0.6.1-verification.md](docs/release-0.6.1-verification.md). No full JVM/native/
  instrumentation suite was run for this incremental update.
- **0.6.0 verification is targeted, not a full suite** (per request). Focused new unit tests:
  `MicrophoneSelectionTest` (6) and `GeneratorMathTest` (8) passed. Focused on-device tests:
  redesigned generator flow **OK (1 test), 17.206 s**; microphone settings/top-mic auto selection
  **OK (1 test), 9.303 s**; RTA + SPL badge-removal checks **OK (2 tests), 43.045 s**. Evidence is
  in [release-0.6.0-verification.md](docs/release-0.6.0-verification.md) and its linked files.
  No full JVM/native/instrumentation suite was run for this incremental update.
- Historical full-suite baseline from 0.5.2 remains: 4/4 native executables / 31 cases,
  73/73 JVM tests, Android lint 0 errors (67 dependency/plugin/unused-resource advisories), 5/5
  instrumentation on the physical Xiaomi 24117RN76G (Android 16/API 36). See
  [0.5.2 verification](docs/release-0.5.2-verification.md). The 0.6.0 generator/settings changes
  were compiled into the APK; no full-suite rerun was performed.
- **Manual/last full 0.5.2 checks** (still applicable until 0.6.0-specific captures replace them):
  fresh launch (no taps) produced the cardless dashboard with
  `RTA | SPL | SPECTRO | PAUSE`, `BANDS 1/3 OCT`, `AVG NONE`, `WEIGHT A`, `SPL A FAST`,
  `72 FRAMES · 20 Hz–20 kHz`, and neither `LIVE` nor `ESTIMATE`; simulated tablet width showed
  the three-column settings row above SPL and widescreen rail/two-column layout. The visible app
  window's `dumpsys window` attributes included `fl=KEEP_SCREEN_ON`; instrumentation verified
  the flag clears after navigating away. Text/flag evidence is in
  [release-0.5.2-device-dashboard.txt](docs/evidence/release-0.5.2-device-dashboard.txt).
  SPL weighting was exercised in instrumentation by selecting C (waiting for `SPL C `) and
  restoring A. Automatic first-run consent and background→foreground auto-resume were manually
  verified in the earlier 0.5.0 cycle; those permission/lifecycle code paths are unchanged.
- Earlier Phase 4 final-APK manual check: with media volume 0, a real Oboe output stream reported **48.0 kHz · 2
  ch · 960-frame burst · Shared**, **270,720 frames / 5.6 s**, **RMS −60.0 dBFS · Peak −55.2 dBFS**,
  **0 xruns · 0 clipped** for White noise at −60 target; after Android Home and relaunch the
  generator showed **IDLE / no output stream**. Raw text is in
  [docs/evidence/phase4-device-live.txt](docs/evidence/phase4-device-live.txt).
- **No physical acoustic calibration or external hardware was used.** Device media volume was 0
  throughout Phase 4/0.5 verification, so digital rendering/telemetry are real but audible speaker
  quality was not judged. Audio-focus-loss/denial and physical device-disconnect were not forced
  on device. Full 0.5.2 limitations are in [0.5.2 verification](docs/release-0.5.2-verification.md), 0.6.0 focused notes in [0.6.0 verification](docs/release-0.6.0-verification.md), and
  [Phase 4 verification](docs/phase-4-verification.md).
- Earlier phases are retained: Phase 3 SPL calibration evidence is synthetic-reference logic/UI
  validation, not a class-rated meter; Phase 2 RTA evidence remains frame/device regression
  coverage.

## Design principles used here

1. **Accuracy before surface area.** A feature is either real and clearly labelled, or shown as a
   planned instrument. Relative dBFS is never presented as calibrated SPL; Generator levels are
   digital stream dBFS RMS, not acoustic pressure. No signal is claimed from a parameter screen
   alone — ACTUAL OUTPUT reports the stream Oboe really opened.
2. **The real-time paths are sacred.** No blocking, allocation, logging or JNI in input or output
   audio callbacks. RTA frame copies happen only at hop boundaries; generator settings reach the
   output callback through a lock-free mailbox; large tables are prepared once at setup.
3. **Quiet interface, dense information when needed.** Typography, spacing and restrained accent
   colour do the work; icons are limited to five primary destinations and the back affordance.
4. **Deliberate motion.** Entrances and feedback only; movement is short, interruptible and removed
   when the system asks for reduced motion.
5. **One engine, future desktops.** Platform-neutral C++ algorithms live apart from the Android
   audio adapters so Windows, Linux and macOS can reuse input/RTA/SPL/Generator DSP in Phase 8.

## Assets & licences

- Inter — SIL Open Font License 1.1 (`licenses/OFL-Inter.txt`)
- JetBrains Mono — SIL Open Font License 1.1 (`licenses/OFL-JetBrainsMono.txt`)
- Lucide icons (six navigation/back glyphs) — ISC (`licenses/Lucide-ISC.txt`)
- Oboe 1.11.2 — Apache 2.0, consumed from Google Maven

The SPECTRA name and prism-bar identity in this repository are original project assets.
