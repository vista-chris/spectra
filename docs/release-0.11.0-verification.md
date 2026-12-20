# SPECTRA 0.11.0 — cardless Analyze / RTA / SPL + Play ripple transition

**Release:** 0.11.0, versionCode 15. APK: [SPECTRA-0.11.0-debug.apk](../SPECTRA-0.11.0-debug.apk)
(33,425,392 bytes, SHA-256
`815512B8BF68EE3568516E341A828E7CE16ADE95F0041181F528A877A55F7BEB`).

## 1. Measurements / Analyze — minimal cardless page

Following the cardless Signal Generator and Settings direction, `MeasurementsScreen` is now a flat
page on the canvas: overline **INSTRUMENTS**, title **Measurements**, then four large, quiet rows
with an app-accent `→`:

1. Real-Time Analyzer
2. SPL Meter
3. Transfer Function
4. Impulse Response

Removed from the page: the phase hero/card, "Keep the evidence." story, 7-of-8 progress bar,
subtitle/marketing sentence, Phase badges, "Available" labels, instrument descriptions,
monogram tiles, card containers and arrows-in-circles. Only the information needed to choose a
real instrument remains. Each row is still a Role.Button workspace link and keeps
`measurement-row-{key}` tags.

## 2. Real-Time Analyzer and SPL — cardless redesign

- **RTA:** removed all `SpectraCard` containers from the graph/readout, display/range controls and
  analysis controls. The live graph, its title/overline, compact metadata and Stop/Freeze actions
  sit directly on the page. Peak/Cursor readouts keep their compact two-column row. Analysis
  controls are flat SectionLabel + segmented-control blocks. Removed the status pill, long level
  note, all setting hint paragraphs, saved-settings note, off-state settings note, footer essay
  and Phase progress bar. Freeze pill and functional warnings/notices remain.
- **SPL:** removed all `SpectraCard` containers from the live reading, calibration, controls and
  saved-run history. Hero meter, badge, metrics, Calibrate/Clear actions and history rows sit
  directly on the canvas. Removed the EngineStatus pill, uncalibrated caption, metrics
  explanation, calibration disclaimer, control hint paragraphs, footer/weighting-fit notes and
  Phase progress bar. Functional calibration guidance and weighting fallback warning remain.
- Both keep `SpectraTopAppBar` and the existing dark/light app palette; no new colour system or
  white page background was introduced. Cards are gone, spacing is carried by section labels and
  16–18 dp row rhythm like the generator deck.

## 3. Play transition — ripples from the button

Pressing the centered app-accent Play action now:

1. Starts the real Signal Generator navigation as before.
2. Renders `PlayRippleTransition` above the whole app for **300 ms** (new
   `SpectraMotionTokens.Wave` token): **three staggered concentric accent rings** expand from the
   exact play-button origin at bottom center across the page. A soft accent bloom sits at the
   origin. Each ring fades as it grows; a canvas-coloured veil starts on the dashboard and clears
   to zero to reveal the generator page underneath.
3. Ships with **reduced-motion support**: when system animation scale is zero (or Spectra motion
   is reduced), the overlay is skipped entirely and navigation remains instant, as before.
4. Handles interruption/retrigger with a wave token; a new press cancels/restarts the `Animatable`
   via `LaunchedEffect`. The overlay consumes pointer input only during its 300 ms lifetime so the
   page underneath cannot be double-tapped; it removes itself and does not block normal input.
5. Uses only the active `SpectraTheme.colors.primary` accent and canvas colour; no bespoke colour.
   The bubble is fully faded and removed after the transition (asserted by test).

Motion gate: occasional spatial navigation → **spatial consistency / feedback**; 300 ms, accent
primary, ease-out progress with fade-to-page; no ambient/infinite animation. This replaces the
earlier horizontal-wave overlay with the user's requested play-origin ripples.

## 4. Focused verification on final APK

Per standing instruction **no full suite was run**.

| Test | Result | Evidence |
| --- | --- | --- |
| `playRippleTransitionAppearsWhileOpeningGenerator` | **OK (1 test), 5.249 s** — freezes Compose clock mid-transition, asserts `nav-ripple-transition`, captures frame 58, advances past the animation, reaches generator `OUTPUT SIGNAL`/play button, confirms overlay absent | [ripple log](evidence/release-0.11.0-ripple-focused.txt) |
| `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` | **OK (1 test), 20.002 s** — no Tools, cardless Analyze rows open real RTA/SPL then Back, center Play reaches generator | [studio log](evidence/release-0.11.0-studio-focused.txt) |
| `rtaWorkspaceShowsRealSpectrumAndStopsCleanly` | **OK (1 test), 17.219 s** — live bands/FFT, Stop input, Back | [RTA log](evidence/release-0.11.0-rta-focused.txt) |
| `splWorkspaceAutoReadsCalibratesMeasuresSavesAndStops` | **OK (1 test), 47.910 s** — auto read, calibrate, C/Slow, Save run, history, Clear calibration, Stop, Back | [SPL log](evidence/release-0.11.0-spl-focused.txt) |
| `generatorUsesRulerPlayFaderAndSettingsRouting` | **OK (1 test), 16.744 s** — full generator flow reached through Play | [generator log](evidence/release-0.11.0-generator-focused.txt) |
| `sessionsCreateSaveCompareExportAndPersist` | **OK (1 test), 25.763 s** — regression via the new flat Analyze list, save/compare/export/reopen Room traces | [sessions regression](evidence/release-0.11.0-sessions-regression.txt) |

## 5. Screenshots (final 0.11.0 build)

- [54-analyze-redesign.png](screenshots/54-analyze-redesign.png) — flat cardless Measurements
  page with four titles and accent arrows; no hero/phase/progress/cards.
- [55-rta-redesign.png](screenshots/55-rta-redesign.png) — cardless RTA live spectrum + compact
  controls directly on the canvas.
- [56-spl-redesign.png](screenshots/56-spl-redesign.png) — cardless SPL meter, calibration and
  controls directly on the canvas.
- [58-play-ripple-transition.png](screenshots/58-play-ripple-transition.png) — real captured
  mid-transition frame (~90 ms): concentric accent rings radiating from the bottom-center Play
  button over the fading dashboard/generator cross-section. This is transient test-frame evidence,
  not the everyday static page.
- [57-generator-via-play.png](screenshots/57-generator-via-play.png),
  [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png) — generator reached
  from Play and final Home dock.

## 6. Boundaries

- Presentation-only change: measurement math, audio input/generator/engine, Room schema, export
  formats and navigation routes are unchanged.
- A few focused tests were flaky on first launch immediately after a fresh install/clear (the
  initial dock/live dashboard composition), and passed on retry; the final studio test explicitly
  waits for the dock tag before clicking. This is discussed here for honesty; the app behavior was
  verified with fresh data.
- Phone compact dock only; medium/expanded rail remains the existing four-tab side rail (no Tools).
