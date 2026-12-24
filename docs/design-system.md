# SPECTRA design system

SPECTRA's visual language pairs a quiet, typographic dark workspace with precise monospaced
readouts and a small, consistent accent vocabulary. It is inspired by the restraint of modern
professional tools, not by copying another analyzer's interface.

## 1. Principles

- **Dark-first, not dark-only.** `#09090B` is the default canvas; System and Light are real
  alternatives built from the same semantic tokens.
- **Typography first.** Headings, labels, status and actions are legible without pictograms.
  Measurements always use JetBrains Mono.
- **One accent per context.** Warm gold is the global action/selection colour since 0.5.1. Green,
  violet and amber are reserved for measured SPL, transfer/impulse and warning contexts; they are
  never decorative confetti.
- **Quiet elevation.** No drop shadows: surfaces step up through colour and a single hairline
  border. This reads cleanly on OLED and in dim studios.
- **Motion serves comprehension.** Feedback, spatial transitions and state indication only. No
  looping animation competes with measurement data; only a live status dot pulses.
- **Minimal icons.** Only five navigation glyphs and the back affordance use pictograms. Cards,
  notices, status and secondary actions are typographic.

## 2. Colour tokens

### Dark (default)

| Token | Value | Use |
| --- | --- | --- |
| `canvas` / background | `#09090B` | App canvas, graph wells |
| `surface` | `#18181B` | Cards, navigation surfaces |
| `raisedSurface` / surface variant | `#27272A` | Icon-free controls, segmented track, badges |
| `border` / outline | `#3F3F46` | Hairlines, card borders |
| `borderStrong` | `#52525B` | Rare emphasis |
| `textPrimary` | `#FAFAFA` | Headings, key values |
| `textSecondary` | `#A1A1AA` | Body copy, labels, metadata |
| `textTertiary` | `#71717A` | De-emphasised hints |
| `primary` | `#F5B85C` | CamLink-like warm gold: selection, links, active accents, RTA trace |
| `primaryStrong` | `#E2A84A` | Stronger gold; dark ink `#22170A` on gold, `onPrimary` |
| `success` | `#22C55E` | Live input, in-use badge |
| `warning` | `#F59E0B` | Caution, uncalibrated state, impulse accent |
| `error` | `#EF4444` | Input errors |
| transfer accent | `#A78BFA` | Planned Transfer Function / session identity |
| generator accent | `#38BDF8` | Planned Signal Generator |

### Light

| Token | Value |
| --- | --- |
| canvas | `#F6F6F7` |
| surface | `#FFFFFF` |
| raisedSurface / border | `#F1F1F3` / `#D4D4D8` |
| textPrimary / textSecondary | `#18181B` / `#52525B` |
| primary / primaryStrong | `#8A5A06` / `#7A4F00` (deeper gold for light-surface contrast; white `onPrimary`) |
| success / warning / error | `#16A34A` / `#D97706` / `#DC2626` |
| transfer / generator accents | `#7C3AED` / `#0891B2` |

Material 3 roles (`primary`, `onSurface`, `surfaceVariant`, `outlineVariant`, `surfaceContainer*`,
…) are mapped from these tokens in `core/designsystem/theme/Color.kt`. Instrument-specific
accents live in `SpectraAccents`, not in Material's semantic primary. `SpectraAccents.blue` is a
legacy field name now mapped to the gold `SpectraAccent` in dark (`#8A5A06` in light); audio data
green/yellow/red remain separate `SpectraAudio*` tokens. Supporting golds: `#FFD596`
(bright), `#E2A84A` (strong).

## 3. Typography

Bundled static font resources make typography independent of network/Google Play Services:

- **Inter** — UI copy, headings, buttons, labels. Weights 400 / 500 / 600 / 700.
- **JetBrains Mono** — all numeric measurement readouts, sample rates, frame counts, dBFS values,
  phase labels, version/meta strings. Weights 400 / 500 / 600.

Key scales:

| Role | Type | Notes |
| --- | --- | --- |
| Page hero | Inter 30 sp / 36 sp, semibold, −0.5 sp tracking | Top-level page titles |
| Card title | Inter 16 sp / 22 sp, semibold | Section/row headings |
| Body | Inter 14 sp / 21 sp, regular | Supporting copy |
| Caption/meta | Inter 12 sp / 17 sp or JetBrains Mono 10.5 sp | Metadata and status |
| Overline | Inter 10.5 sp, semibold, 1.25 sp tracking, uppercase | Section labels |
| Hero reading | JetBrains Mono 36 sp / 42 sp, medium, −1.1 sp tracking | Live RMS value |
| Metric | JetBrains Mono 17 sp / 23 sp, medium | Sample rate, frames, metrics |
| Badge/meta mono | JetBrains Mono 10.5 sp | Phase labels, inline metadata |

`SpectraType` (in `theme/Type.kt`) exposes the monospaced styles and overline. `MaterialTheme.
typography` exposes the text roles; `SpectraTheme.accents`/`SpectraType` are the only intended ways
to reach raw tokens from app code.

## 4. Shape, spacing, elevation

- **Radii:** small 10 dp (inner segments/thumbnails), medium 14 dp (controls, inline tiles), large
  20 dp (cards), extra-large 26 dp (sheets/modals, future), pill for badges/status.
- **Borders:** 1 dp hairline in `outlineVariant`; live/active cards may promote to a 38% alpha
  primary border. No elevation shadows.
- **Page gutters:** 20 dp compact, 32 dp medium/expanded; content width capped at 1120 dp
  (920 dp on reading/detail pages such as Audio I/O and instrument previews).
- **Vertical rhythm:** 16 dp between major lazy-list items; 4–7 dp inside label/value stacks;
  12–18 dp inside cards.
- **Cards:** mostly 16–20 dp padding. Home/quick cards use 14 dp for a compact 2-column grid.
- **Navigation surfaces:** continuous, flat rail/dock in `surface` with hairline separation; the
  compact dock has top-only 22 dp rounding.

## 5. Icon policy

After the Phase 1 UI pass, the visible icon inventory is deliberately:

1. Home
2. Measure (chart/audio lines)
3. Tools (sliders)
4. Sessions (folder)
5. Settings (settings-2)
6. Back arrow on detail screens

All other concepts use type, spacing, accent bars and status dots:

- instrument quick cards use a 22 × 3 dp accent bar + title/description/phase text;
- lists use typographic badges and phase labels, not leading icon tiles or trailing chevrons;
- Audio I/O labels use text (“Refresh”, “Audio I/O”) rather than tool icons;
- warnings/notices rely on tone-coloured containers, borders and explicit copy;
- device endpoints are described with text and badges;
- status uses a small status dot plus an all-caps text label (`LIVE`, `IDLE`, `CHECK INPUT`).

The Lucide generator script must not be expanded casually. Add a pictogram only when it removes a
real comprehension cost that typography cannot solve.

## 6. Motion

Tokens live in `core/designsystem/theme/Motion.kt`.

| Interaction | Motion | Duration/easing |
| --- | --- | --- |
| Press feedback | `pressScale`: foreground clickable shrinks to 97% | 90 ms, strong ease-out; off at 0.97 only when pressed |
| Bottom-dock selection indicator | Slide across equal-width slots | 200 ms, strong ease-in-out |
| Dock/rail icon and tint | Crossfade colour; selected icon scales to 1.05–1.06 | 150 ms, strong ease-out |
| Top-level page change | Fade only | in 180 ms / out 150 ms, strong ease-out |
| Push to detail | Fade + 8.5% horizontal slide in from trailing edge | in 260 ms, strong ease-out; exiting page fades + drifts 4.5% over 160 ms |
| Back to previous page | Reverse spatial slide from leading side | enter 260 ms, exit 160 ms |
| Bottom-dock enter/exit on detail push | Fade + small vertical slide from 35% of bar height | in 200 ms, out 160 ms |
| Dashboard/group entrance | `Reveal`: opacity 0→1 and translation 10 dp→0, max index 5 | 200 ms fade / 260 ms translate; stagger 32 ms steps, max 160 ms |
| Switch | Thumb travel 20 dp, track/thumb/border colour | 180 ms / 160 ms, strong ease-out |
| Segmented control | Selection colour/border crossfade | 170 ms, strong ease-out |
| Live status halo | Opacity pulse 0.35↔0.95 | 1,400 ms, linear, reverse repeat |

Easing: strong ease-out `CubicBezierEasing(0.23, 1, 0.32, 1)` for entrances; strong ease-in-out
`CubicBezierEasing(0.77, 0, 0.175, 1)` for spatial movement.

**Reduced motion:** `rememberSystemReducedMotion()` observes
`Settings.Global.ANIMATOR_DURATION_SCALE` (including live changes). When zero, translation, stagger
delays, press scaling and the pulsing halo are removed and animation durations become 0; short
fades may remain where instant replacement would be more jarring. No Compose animation delays
measurement updates (the live sparkline reads data directly; it is not animated as a decorative
tween). Motion decisions are evaluated before drawing the graph rules of later phases.

## 7. Shared components

Location: `core/designsystem/.../components` unless noted.

| Component | Responsibility |
| --- | --- |
| `SpectraTheme` + `SpectraColors`/`SpectraAccents` | Theme resolution (`ThemeMode`), Material 3 schemes, light/dark tokens, system bar icon appearance, motion composition local |
| `SpectraMark` | Original five-bar prism mark used in branding, rail and launcher |
| `SpectraCard` | Flat hairline card; optional single accessible click target, press feedback and clipped ripple; no elevation |
| `SectionLabel` | Uppercase tracked overline for hierarchy |
| `SpectraBadge` | Compact semantic pill (phase, in-use, status metadata) with tone colours; no icon by default |
| `SpectraButton` | Primary/Secondary/Ghost actions; 46 dp minimum height; tactile press; loading-safe; text-first, optional icon support for future phases |
| `SpectraTextAction` | Inline or header text action (View all, Audio I/O, Refresh) |
| `SpectraIconButton` | Circular icon button; Phase 1 uses it only for the back affordance |
| `SpectraSwitch` | Accessible toggle with animated thumb/track, 50 × 30 dp |
| `SpectraSegmentedControl<T>` | Equal-width single-choice control with selectable-group semantics (used for theme) |
| `SpectraTopAppBar` | Compact detail header: optional back, title/subtitle, text/icon actions |
| `SpectraInlineNotice` | Text-first tone notice (info/success/warning/error) with optional future icon hook; no default pictogram |
| `StatusDot` | Small indicator with optional pulsing halo for live engine state |
| `pressScale` modifier | Reusable interaction transform for any custom clickable |
| `SpectraPage` | Shared LazyColumn frame, responsive gutters, max width and bottom inset |
| `SpectraPageHeader` | Overline + page title + descriptive subtitle |
| `AdaptiveGrid` | Fixed-column grid inside one lazy item; avoids nested scrolling |
| `Reveal` | Layout-stable staggered entrance (opacity + translation only) |
| `PhaseProgress` | 8-segment phase rail with progress semantics |

App-level components in `app/.../ui/components` and `feature/home`:

- `InstrumentSummaryCard` — icon-free list row for planned instruments;
- `InstrumentArt` — deterministic, captioned illustrations for preview pages (explicitly labelled
  “not measured data”);
- `EngineSparkline` — actual live dBFS history trace, fixed −90…0 dBFS window;
- `EngineStatusPill` — status dot + text pill;
- `InputActionButton` — single truthful next action for each engine/permission state;
- `EngineMonitorCard` — live relative input monitor (numbers, real trace, device, sample rate,
  action, disclaimer);
- `QuickAccessCard` — accent bar, title, short description, phase label; no icons.

## 8. Responsive behaviour

`SpectraApp` measures available width with `BoxWithConstraints`:

| Width class | Shell | Content |
| --- | --- | --- |
| `< 600 dp` | Top-level screens: content column + rounded bottom dock (5 equal targets, sliding indicator). Detail screens hide the dock. | 20 dp gutters; 2-column quick grid; metric grid switches to 2 columns below 300 dp card width |
| `600–999 dp` | 86 dp navigation rail with icon over short label; brand mark at top; version at bottom | 32 dp gutters; 4-column quick grid at `screenWidthDp ≥ 840`; content capped at 1120 dp |
| `≥ 1000 dp` | 232 dp expanded rail with brand lockup, full labels and `PHASE 1 · FOUNDATION` footer | Same generous gutters; line length limited by max-width frame; previews capped at 920 dp |

The system bars are drawn behind a full-bleed root surface; content is inset once with
`safeDrawingPadding()`, avoiding double inset padding from nested containers.

## 9. Accessibility and content rules

- Every actionable surface has a `Role` and visible action text; selection uses `selectable` /
  `selectableGroup` / `toggleable` semantics.
- Status is never colour-only: every coloured dot or badge has an adjacent text label.
- Icons in navigation are paired with text labels at every width; the back button has a localised
  content description.
- Live numeric readouts are monospaced and use a true minus sign with one decimal; an absence of
  data is shown as `—` and the −120 dBFS floor as `−∞`.
- Uncalibrated relative levels are always labelled as dBFS / “not calibrated SPL”; future SPL
  screens must display calibration state separately.
- Readable, sentence-case copy is preferred; all-caps is reserved for small overline labels and
  status pills. Preview pages explicitly say “Not available in this build.”
- Known follow-up for Phase 2 toolbars: dense toolbar controls should keep a 48 dp interactive
  box even when their visible icon button is smaller, and should be verified with TalkBack on real
  hardware (Phase 1 verified semantics/compile but not full TalkBack scripting).

## 10. Adding to the system

1. Add/extend semantic tokens in `theme/Color.kt` or `theme/Type.kt`; do not hard-code colours in
   screens unless the colour is data (e.g. a future trace colour).
2. Use `SpectraTheme.colors` for surfaces/text/status, `SpectraTheme.accents` for instrument
   identity, and `MaterialTheme.colorScheme` for standard Material roles.
3. Use `SpectraType` for any value with a unit or numeric measurement significance.
4. Wrap custom clickables in `pressScale` with a remembered `MutableInteractionSource`; use
   `spectra.tween` for animation specs so reduced motion is honoured.
5. Add icons only under the icon policy; new components should be text-first.
6. Cover the new screen at 360 dp, 600 dp, 1000+ dp (or use `wm size`/`wm density` simulation) and
   in both light/dark themes before shipping.

## 11. RTA surface (Phase 2)

The Real-Time Analyzer is the first data-instrument screen. It extends the Phase 1 vocabulary
without adding pictograms:

- **Surface:** one full-width graph card (`SpectraCard`, 16 dp padding) on the shared `SpectraPage`
  frame (1000 dp max content width). Top app bar title is the existing “Real-Time Analyzer” string
  with the standard back affordance. On wide screens the shell still shows the adaptive rail; on
  phones the detail route hides the bottom dock and relies on back.
- **Graph header:** `LIVE SPECTRUM` overline, title (`1/3-octave spectrum`, `Hann FFT spectrum`, or
  the A/C-weighted title), and the same dot + text status pill pattern as the input monitor. The
  frozen state uses the amber accent and explicitly says `FROZEN`.
- **Plot:** default height 272 dp on compact widths, 320 dp at `≥ 600 dp`. The inner plot uses a
  38 dp left inset for dB labels, 8 dp right, 8 dp top and 25 dp bottom for frequency labels.
  Grid lines are `outlineVariant` at 0.25–0.65 alpha. Axis labels are JetBrains Mono 9 sp in
  `onSurfaceVariant` at 82% alpha. X ticks: 20, 50, 100, 200, 500, 1k, 2k, 5k, 10k, 20k Hz; the
  compact chart labels 20, 100, 1k and 20k to avoid crowding. Y ticks: 0, −20, −40, −60 for the
  60 dB range; 0, −30, −60, −90 for 90 dB; 0, −30, −60, −90, −120 for 120 dB. Values use a true
  minus sign (`−`).
- **Data ink:** the interactive gold accent (`accents.blue`, legacy field name) is the measured
  trace: rounded vertical bars with a subtle top-to-bottom gold gradient for band mode, or a
  1.9 dp rounded line with a 22%-to-0% gold-alpha fill for FFT mode. Amber (`accents.amber`) is reserved for peak-hold ticks on bars or a
  dashed 1.15 dp line on FFT. The cursor is a 55%-alpha neutral vertical line with a surface-fill
  / accent-centre dot. There is no decorative fill or shadow in the plot. Bars use real band
  widths from the exact centre/edge geometry (gap 1.4 dp only when bars are wide enough and
  count < 90; otherwise no gap).
- **Chart semantics:** the Canvas carries a concise content description with live/frozen state and
  the automatic peak reading. The same values are also present as real text readouts, so the
  screen does not depend on reading the Canvas visually. Tapping the chart places a cursor; it does
  not block vertical scrolling.
- **Readouts:** a hairline separates the plot/actions from two equal columns: `PEAK` and `CURSOR`.
  Each value is two mono lines — frequency first, then `−xx.x dBFS` or `−∞ dBFS` — preventing the
  unit from wrapping mid-line at 360 dp. Empty cursor copy is body small onSurfaceVariant. A
  `Clear` text action appears beside the cursor label once a cursor exists. The footer always says
  `Relative dBFS · not calibrated SPL.`
- **Actions:** `Stop input` (only while input is running/starting) and `Freeze`/`Resume` are
  typographic text actions in a right-aligned row below the metadata. Metadata uses the 10.5 sp
  mono style: `48.0 kHz · 8K FFT · 1/3 octave` or `48.0 kHz · 8K FFT · 5.86 Hz bin`. No icons.
- **Idle / waiting / error panels:** a 14 dp rounded inset panel on the `spectrum.background`
  tone with hairline border, centered title (titleMedium) and body (bodySmall) no wider than
  330 dp. The only primary action is `InputActionButton`, which truthfully reflects permission,
  running/starting, error retry or engine-unavailable state. No trace, axis data, or placeholder
  bars appear before real input frames exist. While starting/waiting the copy explains that a
  window is being collected.
- **Controls:** two cards under the `ANALYSIS` overline.
  - View card: `DISPLAY` segmented Bands / FFT; `AMPLITUDE RANGE` segmented 60 / 90 / 120 dB.
  - Analysis card: `WEIGHTING` Z / A / C with hint; `FFT SIZE` 2K / 4K / 8K / 16K with Hann,
    50%-overlap hint; `AVERAGING` Off / 0.5 s / 2 s with exponential-power hint; `BANDS`
    1/1, 1/3, 1/6 with omitted-bands hint, disabled while FFT display is active (1/12 and 1/24 removed in 0.6.1);
    `PEAK HOLD` row with 12 dB/s or Off description, Reset text action and `SpectraSwitch`; a
    final hairline + note that settings are saved and apply immediately to the running FFT.
  - All controls use the existing segmented, switch, text action and card components; labels are
    sentence case via component defaults; overline section labels use the established tracking.
- **Phase footer:** short explanatory note (native engine, Hann, 50% overlap, omitted bands,
  relative dBFS) followed by `PhaseProgress(current = 2, total = 8)`.
- **Persistence & motion:** segmented selection and switch animations use the existing motion
  tokens; the live chart itself is not tweened — it redraws from the newest complete snapshot.
  Reduced-motion handling covers the shared controls. RTA settings persist; range/cursor/freeze
  are transient screen state.
- **Copy rules:** never call RTA levels “SPL” or “dB(A) SPL”. A/C-weighted state is shown in the
  graph title (e.g. `A-weighted 1/6-octave spectrum`) while units stay relative dBFS. State
  panels carry no claim beyond what the engine has actually established (off, starting, waiting
  for first frame, error, frozen + input stopped notice).

## 12. SPL surface (Phase 3)

The SPL screen is a numeric instrument, not a chart. It extends the same design vocabulary and
keeps the icon count unchanged (five primary destinations + back only).

- **Hero card.** Overline `SOUND PRESSURE LEVEL`; title line is the actual mode, e.g.
  `A-weighted · Fast` or the uncalibrated `C-weighted · Slow · relative`; the standard
  `EngineStatusPill` sits at the top right. Under it is a `SpectraBadge`: green `CALIBRATED` when a
  valid calibration exists, amber `UNCALIBRATED` plus “Calibration required” otherwise. The large
  readout uses `SpectraType.numberHero` (JetBrains Mono 36 sp): a one-decimal dB SPL number only
  when calibrated and above floor; otherwise the em-dash `—` in muted onSurfaceVariant. The unit
  `dB SPL` is attached only in the calibrated state. No fake number is ever placed here.
- **State vocabulary inside the hero:** IDLE/permission/error/unavailable use the shared
  `InputActionButton` (Enable microphone / Open settings / Start input / Try again / Engine
  unavailable) with titleSmall/bodySmall copy; STARTING has a waiting title plus the same action;
  RUNNING with no frame yet has “Waiting for the first measurement block”; a calibrated live
  reading at/below floor shows `Below measurement floor` in amber. When running, a right-aligned
  typographic action row is `Reset`, `Save run`, `Stop input` (Save run only enabled when
  calibrated and a real non-silent interval exists). Elapsed time follows as an overline label +
  `numberMedium`.
- **Metrics.** Two columns after a hairline: MAX / MIN row, PEAK / LEQ row. `SectionLabel`
  overlines, `SpectraType.numberMedium` values, unit `dB SPL` in meta only when calibrated; em
  dash when calibration/readout is unavailable. Max/Min follow the selected Fast/Slow; Peak is
  the instantaneous weighted sample maximum; Leq is energy-average since reset. A bodySmall note
  states those definitions. The whole block appears only while a live reading exists.
- **Calibration card.** `CALIBRATION` overline; title `Calibration active` / `No active
  calibration`; active state shows the reference line (`94.0 dB SPL at −55.4 dBFS · Z · Fast`),
  an offset line with the green numeric offset, `Set` date, optional `Note: …`. The lower section
  is always `LIVE REFERENCE · Z · FAST` with the live reading in numberLarge dBFS, an amber floor
  warning when it is too low, or a start-input note when no live reference exists. Actions:
  primary/secondary `Calibrate` or `Edit calibration` (enabled only when live reference is above
  −110 dBFS), plus `Clear calibration` text action when active (always available). Ends with the
  non-certification disclaimer in bodySmall.
- **Calibration dialog.** Centered surface on `surface`, 24 dp corner radius, max 540 dp wide,
  18 dp screen margin, vertical scroll if needed. Content: titleLarge `Set SPL calibration`;
  short explanation; `MEASURED REFERENCE · Z · FAST` + live numberLarge dBFS (or waiting copy /
  amber floor error); `OutlinedTextField` for calibrator level (default `94.0`, decimal keyboard,
  inline 40–160 range error); optional note field (max 200 chars); red save-failed line; right-
  aligned `Cancel` text action and `Save calibration` primary button. Save is disabled unless
  calibrator level is valid and the measured live reference is usable. The dialog is a real
  measurement capture step, never a free-form offset editor.
- **Analysis card.** `FREQUENCY WEIGHTING` segmented Z / A / C with hint (“A is typical for
  environmental SPL…”); `TIME WEIGHTING` segmented Fast / Slow with hint (“Fast uses a 125 ms RMS
  detector. Slow uses 1 s. Peak is the largest weighted sample since reset.”). If the live native
  frame was produced at a non-fitted sample rate, an amber `SpectraInlineNotice` explains the
  plain-bilinear weighting fallback. The mode title and metrics always reflect the selection
  immediately; settings persist.
- **Saved runs section.** `SAVED RUNS` overline with a `Clear history` text action when non-empty.
  Empty state is a single bodySmall sentence in a normal card. Non-empty state is one card with
  newest-first rows separated by hairlines: first line `LCeq · 93.5 dB SPL` in numberMedium plus
  timestamp in meta on the right; second line `Peak 116.5 · Max 96.8 dB SPL`; third line
  `C-weighted · Slow · 0:12.0`. The calibration snapshot lives in the saved record, not repeated
  on the row.
- **Footer.** bodySmall non-certification note; meta weighting-design note; PhaseProgress current
  3 of 8. At simulated expanded width the shared navigation rail shows `PHASE 3 · CALIBRATED SPL`
  and `v0.3.0`; the same content cards stretch to the wide page max width.
- **Copy and honesty rules.**
  - Never display a numeric dB SPL value or a `dB SPL` unit without an active validated
    calibration. Uncalibrated live input is shown explicitly as a Z·Fast dBFS reference for the
    calibration workflow.
  - Calibrated values may be shown only from live data above the −120 dBFS floor; otherwise em
    dash and optional “Below measurement floor”.
  - “Peak” means instantaneous weighted sample peak; “Max/Min” follow the selected time weighting;
    “Leq” is energy-average for the selected frequency weighting. Do not interchange these labels.
  - Never call the phone or this feature a certified/class-rated sound level meter. Calibration
    disclaimer and footer appear in the UI; every instrument screenshot using synthetic reference
    values is labelled as such in docs/evidence.
  - Calibration is one offset. The UI does not offer free-form offset entry, microphone-response
    calibration, or unlabeled gain controls.

## 13. Signal Generator surface (Phase 4)

The Generator is a control-and-telemetry instrument, not a decorative waveform display. It uses
the same compact/expanded page, cards, overline labels, segmented controls, typographic fields,
buttons and quiet accent colours. No graph, fake trace or new icon was added.

- **Hero (`OUTPUT SIGNAL`).** TitleMedium waveform summary (e.g. `1 kHz sine`, `White noise`,
  `20 Hz → 20 kHz log sweep`), a local `GeneratorStatusPill` mirroring EngineStatusPill (green
  LIVE, amber CONNECTING, red OUTPUT ERROR/UNAVAILABLE, neutral IDLE), and a `numberHero` target
  level with `dBFS RMS` in titleSmall (never `dB SPL`). The state title/body explains idle
  (no stream open), live, error, starting or unavailable. Primary button is `Start output` or
  `Stop output`. When a sine/sweep level is at/above −6 dBFS RMS while stopped, an amber
  `SpectraInlineNotice` plus `SpectraSwitch` row (“I understand this may produce a loud test
  signal.”) must be acknowledged before Start. Audio-focus notices are amber `SpectraInlineNotice`
  rows inside the same card.
- **ACTUAL OUTPUT card.** This is always visible, but only the real Running state shows facts.
  Idle says “No output stream is open.”; starting/error/unavailable use concise state copy. A
  `GeneratorFactRow` uses a 118 dp overline label + bodySmall value with hairline separators:
  ROUTED TO (actual opened endpoint or Android default/output #), STREAM FORMAT (`48.0 kHz · 2 ch ·
  960-frame burst · Shared`), RENDERED (`50,880 frames · 0:01.0`), MEASURED STREAM LEVEL
  (`RMS −60.1 dBFS · Peak −57.0 dBFS`), HEALTH (`0 xruns · 0 clipped samples`) and SIGNAL
  (`Active` / `Silent`). Error state shows title/body and Oboe technical detail in meta style.
- **SIGNAL card.** Overline `WAVEFORM` + equal-width segmented Sine / White / Pink / Sweep (short
  labels; summary names the full signal). Beneath: contextual control(s) and hint text.
  - Sine: `OutlinedTextField` Frequency (Hz), decimal keyboard, range 20–20000 and inline error;
    hint explains live edits.
  - White/Pink: a bodySmall explanation of equal energy per Hz/octave and the lower noise ceiling.
  - Sweep: `SWEEP CURVE` segmented Linear/Logarithmic, Start (Hz) / End (Hz) side-by-side
    OutlinedTextFields, Duration (s) field, range/order errors and the phase-continuous looping
    hint.
  - Common `LEVEL (dBFS RMS)` field with inline range error using the selected waveform's maximum,
    plus the range hint and “Invalid entries are not saved; output uses the last valid value.”
  - All fields and segmented controls are disabled while output is active except sine frequency.
    Numeric text is in ASCII editable form (`-60`, `2000`) while display readouts may use a true
    minus; values are validated before entering the model/DataStore/native mailbox.
- **OUTPUT ROUTING card.** Rows are `selectable(role = RadioButton)` with a drawn circular
  radio indicator (no icon font): System default + each Android-reported output (name, kind,
  channel/sample-rate facts). Selected row uses subtle blue container+border and a filled dot;
  disabled rows are muted. While live, a hairline + hint says route/waveform/sweep/level are
  locked and sine frequency is still editable. A missing saved endpoint shows an amber inline
  notice and Start stays disabled until another route is chosen. Each route's advertised
  capabilities are labelled as reported facts; the actual opened route appears in ACTUAL OUTPUT.
- **Footer.** bodySmall: digital stream levels, playback across screens and while backgrounded
  until stopped, 20 ms fades. Meta: ceiling values (sine/sweep −4.0, noise −18.0 dBFS RMS, ±0.98 FS sample
  limit) and reminder that loudness depends on Android volume/route/hardware. `PhaseProgress`
  current 4 of 8. At expanded width the shared rail shows `PHASE 4 · SIGNAL GENERATOR` / `v0.4.0`.
- **Copy and honesty rules.**
  - Call generator levels **dBFS RMS** digital stream targets — never SPL, dBA or calibrated
    acoustic output. SPL calibration from Phase 3 does not apply to Generator output.
  - “White noise” and “Pink noise” are always named fully in titles/captions; the segment chips
    may use short White/Pink because the card label and summary disambiguate.
  - “Start output” is real start; there is no silent tone-on-at-launch. Audio focus denial/loss
    gets explicit copy; native errors show technical detail but never a fabricated Running state.
  - Keep high-level confirmation required for tone/sweep targets ≥ −6 dBFS RMS; noise has a lower
    ceiling instead. Do not add a debug extra that bypasses this confirmation or starts output.
  - “Peak” in this card is measured digital stream peak, distinct from SPL's instantaneous weighted
    sample peak; the measured RMS/Peak are accumulated over the stream since open, not a single UI
    refresh.

## 14. Live Dashboard visual language (release 0.5.0 — superseded)

> **Historical record.** Release 0.5.1 removes the dashboard cards, header/status chrome, blue
> toggles, semicircular SPL gauge, fixed 31.5/16k Spectro and separate module chips described
> below. Use section 15 for the current visual language; the rest of this section documents the
> earlier 0.5.0 baseline only.

The live dashboard intentionally returns to the previous SPECTRA surface language after the
interim frosted-glass attempt was rejected. There is no glass/backdrop blur, translucent veil,
specular bloom, ambient glow or accent-gradient surface on the dashboard. The design reuse is:

- **Flat opaque cards:** existing `SpectraCard` with `MaterialTheme.colorScheme.surface`, 22 dp
  rounded corners, standard `SectionLabel` headings and JetBrains Mono numeric readouts. Card
  borders are transparent/none to keep the UI quiet; separation comes from the tonal difference
  between the surface card and the `canvas` background, not strong strokes.
- **Restrained chrome:** RTA / SPL / Spectro module chips are flat rounded rectangles with a
  compact drawn glyph (bar trio, gauge arc, dot grid) and an overline label. On = primary-blue
  tint + low-alpha blue outline; off = neutral `raisedSurface` + muted outline/text. `OPEN`
  actions, Pause, live status and badges use the same subtle low-contrast treatment rather than
  heavy borders. The one `OPEN` action per RTA/SPL card is the nested interactive target; cards
  are not clickable containers.
- **Audio data palette (green / yellow / red):** `SpectraAudioGreen #22C55E`,
  `SpectraAudioYellow #FACC15`, `SpectraAudioRed #EF4444` are defined in `Color.kt` and centralized
  for dashboard data by `DashboardAudioColors`.
  - SPL gauge: green normal arc, yellow above 85 dB, red above 105 dB on its 30–120 dB
    presentation scale; numeric value uses its band colour. These are gauge presentation bands,
    not safety/compliance thresholds.
  - RTA: green bars below −36 dBFS, yellow from −36 dBFS, red from −12 dBFS; a small peak pip
    inherits the same level colour. Relative dBFS palette; not SPL/safety thresholds.
  - Spectro: intensity −105…−25 dB maps deep-green → green → yellow → red only (no blue, cyan or
    violet data hues). Axis labels are light neutral mono; plot wells are neutral ink.
  - Interactive primary blue is deliberately separate from this level palette: colour in audio
    data means measured level, not “this module is enabled.”
- **SPL gauge composition:** a 260° arc with green/yellow/red segments, a white knob cap, large
  centred JetBrains Mono number, descriptor (`SPL A FAST`/persisted Fast/Slow and weighting),
  `MAX` and `ESTIMATE` (yellow) or `CALIBRATED` (green) badge. The full SPL workspace remains the
  only place for calibration and saved runs; its existing uncalibrated em-dash treatment is
  unchanged. Estimate values are always labelled.
- **Spectro waterfall composition:** full-width log-frequency axis 31.5 Hz–16 kHz with fixed
  labels; time is vertical and unbounded only to 72 frames. Newest row at bottom, older rows
  move upward. The header reports `N FRAMES · 31.5 Hz–16 kHz`; no synthetic noise, no decorative
  motion; a paused/frozen chart is identified by the global `PAUSED` status and `RESUME` action.
- **Layout:** compact portrait is a fixed SPL card plus weighted Spectro/RTA cards; wide content
  (≥720 dp) becomes two columns; very short height (<560 dp) scrolls a fixed-height instrument
  column. Header and module strip stay visible. Existing `SpectraTopAppBar`, list pages and
  workspace cards are unchanged.
- **Accessibility:** module chips use `toggleable` with `Role.Switch` and content descriptions
  such as `RTA graph on`; chart canvases expose live descriptions (peak, band fraction, estimate/
  calibrated status); `OPEN` actions have explicit descriptions. Green/yellow/red is never the
  only cue: numeric values, text labels and status words are always present.

Rejected visual direction: frosted/glass cards, blur backdrops, translucent white veils and
accent-heavy card borders. Future UI reviews should preserve the flat opaque SPECTRA style.

## 15. Live Dashboard visual language (release 0.5.2 — current)

Release 0.5.2 keeps the flat, no-frosted-glass SPECTRA surface system and the 0.5.1 graph-first
dashboard, adding SPL frequency weighting and screen-awake behavior. It makes the main dashboard
**graph-first and cardless**:

- **No dashboard cards/wells.** SPL, Spectro and RTA are drawn directly on the theme background.
  Graph canvases have transparent backgrounds; grid/axis tones come from the Material scheme.
  Other workspaces keep their existing flat cards.
- **Gold interactive accent.** CamLink-like `#F5B85C` (`SpectraAccent`), with `#E2A84A` strong and
  `#FFD596` bright; dark `onPrimary` is `#22170A`, light primary/strong are `#8A5A06`/`#7A4F00`.
  The launcher mark, theme primary/containers/surface tint, bottom navigation, `OPEN` icon/text
  and enabled top controls use gold. Green/yellow/red stay measured-data only.
- **Four equal top actions.** `RTA`, `SPL`, `SPECTRO`, `PAUSE`/`RESUME`: same weight/height (40 dp),
  icon+overline text, no fill/border. Enabled = gold; disabled = neutral grey. Pause sits just
  after Spectro. No dashboard brand header, no LIVE pill/word, no PAUSED label. Pause→Resume and
  frozen plots are the paused cue.
- **Quiet settings above SPL — three equal columns.** `BANDS 1/3 OCT ▾` (left), `AVG NONE ▾`
  (centre), `WEIGHT A ▾` (right) use no card/border; label, selected value and chevron are all
  `onSurfaceVariant` neutral grey. BANDS 1/1, 1/3, 1/6 (0.6.1); AVG None (0 ms), Fast (0.5 s), Slow (2 s).
  WEIGHT is SPL frequency weighting Z/A/C (menu text `Z-WEIGHTED`, `A-WEIGHTED`,
  `C-WEIGHTED`); fresh default A. It updates the live SPL value/descriptor and persists to SPL
  settings. The row is visible whenever any dashboard module is shown. All labels/values keep
  the same neutral colour and typography; only layout column position changes.
- **Horizontal SPL strip.** Large mono value in its green/yellow/red presentation band, weighting
  and time descriptor, MAX, and one straight 30–120 dB line coloured green→yellow→red with a
  white knob. No semicircular gauge. No visible `ESTIMATE` badge; uncalibrated status remains in
  accessibility text and the full SPL workspace gate; valid calibration still shows `CALIBRATED`.
- **Two aligned, borderless graphs.** Spectro and RTA share the RTA 20 Hz–20 kHz log axis, plot
  insets and tick labels (`31…16k`, labels stay as before). Spectro spans the full 20 Hz–20 kHz
  range, smooths bilinearly in frequency and time, and feathers its outer 2.5 % alpha. Its
  fractional-octave row count follows BANDS (10/30/60/120/239). Header: `N FRAMES · 20 Hz–20 kHz`.
  RTA bars scale gap/width with each band cell; fine bandings 1/6+ use a local 16K FFT for native
  resolution; no cards, fills or plot wells.
- **Touch-only shared cursor.** Press/drag on RTA: header `CURSOR freq · level dBFS`; thin 0.75 dp
  vertical frequency line on both RTA and Spectro plus a 0.75 dp horizontal dBFS line and level
  pip on RTA only. Release/cancel clears both lines and restores the header. No persistent marker.
- **Layout preserved/adapted.** Portrait: controls, BANDS/AVG/WEIGHT, SPL strip, then weighted Spectro
  and RTA. Wide content ≥720 dp: left settings+SPL+RTA, right full-height Spectro. Short height
  <560 dp: scrollable fixed-height instrument column. Toggle hide leaves shared input running;
  all hidden gives a plain message row. `OPEN` actions are background-less gold text with a drawn
  redirect glyph, one per RTA/SPL section header.
- **Accessibility.** Toggles remain switch-semantic with on/off content descriptions; chart
  descriptions include RTA peak/fraction/relative dBFS and Spectro's live measured-frame range;
  the uncalibrated SPL accessibility description still says phone-mic estimate. Numeric values,
  descriptors and labels remain present so colour is not the only cue. Gold accent and neutral
  selected values are both still distinguishable by weight/position.
- **Screen awake.** While `LiveDashboardRoute` is composed, the Activity window has
  `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`; it is cleared when leaving unless it was
  already present on entry. This is a transient window flag, not a new visible setting or
  persistent state; other screens retain the system screen timeout.
