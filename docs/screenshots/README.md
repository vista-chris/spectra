# Verified device screenshots

Captures are from a Xiaomi 24117RN76G running Android 16 (API 36), 1080×2400 @ 450 dpi unless
noted. **Current release `0.13.0` captures are 30 / 43 / 54 from the signed release APK
(30 / 43 canvas-blended black studio dock with softer accent Play glow,
centered 66 dp app-accent play at icon level with symmetric radial halo), 54 (cardless Analyze),
55 (cardless RTA), 56 (cardless SPL), 57 (Signal Generator via center Play), and 58 (real mid-transition Play ripple
frame captured during the focused animation test)** from runs on the final APK. Screenshot 54
reflects 18 sp titles plus the full two-sentence descriptions and even glow from 0.13.0; 55/56
are debug captures of the same 0.13.0 UI sources, 57/58 are previous release/test frames of the
unchanged UI. Earlier 0.10.x
captures (restored prior page designs) and 0.9.0 Phase 7 captures (51–53, 04-sessions-empty, 02)
and older captures remain below as history.

## Current 0.13.0 — fuller descriptions, even Play glow, app-wide Reveal animation

| File | Context |
| --- | --- |
| [30-dashboard-home-primary.png](30-dashboard-home-primary.png), [43-dashboard-segmented-top.png](43-dashboard-segmented-top.png) | Home with final black canvas-blended dock, no light bar/border, app accent (warm gold on dark) for selected Home and the centered play circle; Play is at the same vertical level as other icons. Tabs: Home · Analyze · center Play · Sessions · Settings; no Tools. |
| [54-analyze-redesign.png](54-analyze-redesign.png) | Signed-release 0.13.0 cardless Analyze/Measurements: `INSTRUMENTS` overline, title, four quiet flat rows with 18 sp titles and the full two-sentence instrument descriptions, app-accent arrows, and one symmetric soft accent halo around the 66 dp Play button. All pages animate their content in using the Settings Reveal style. No hero, phase story/progress, badges or cards. |
| [55-rta-redesign.png](55-rta-redesign.png) | Cardless Real-Time Analyzer: graph and compact Peak/Cursor readouts directly on canvas; flat segmented control blocks; hint essays, status pill, footer and Phase progress removed. |
| [56-spl-redesign.png](56-spl-redesign.png) | Cardless SPL Meter: live value, metrics, calibration, controls and history directly on canvas; hint/footer essays, disclaimer, status pill and Phase progress removed. Functional calibration guidance kept. |
| [57-generator-via-play.png](57-generator-via-play.png) | Signal Generator reached from the centered app-accent Play button. |
| [58-play-ripple-transition.png](58-play-ripple-transition.png) | Real captured mid-transition frame (~90 ms): three staggered concentric app-accent ripple arcs radiating from the bottom-center Play button over the fading veil; destination Signal Generator visible underneath. Transient test-frame evidence. |

## Previous 0.9.0 — Phase 7 Sessions & Reporting

| File | Context |
| --- | --- |
| [51-session-detail-empty.png](51-session-detail-empty.png) | Real Room-created session **QA Room** on final 0.9.0, notes edited to `Front wall test · USB input · edited`, 0 traces; Edit/Delete session, CSV/SVG export buttons, export destination hint and honest no-traces state. |
| [52-session-compare.png](52-session-compare.png) | After saving two frozen real Transfer H1 traces from the Transfer workspace: 2 saved trace cards, both selected, color legend and **COMPARE OVERLAY** drawing measured H1 magnitude from Room-persisted payloads. |
| [53-session-export.png](53-session-export.png) | After **Export SVG report**: green full output path in app external Documents/spectra-exports; both CSV and SVG were written on device. |
| [04-sessions-empty.png](04-sessions-empty.png) | Fresh-library empty state on final 0.9.0: "No saved sessions yet", New session and Explore the instruments. |
| [02-measurements.png](02-measurements.png) | Phase 7 Measurements hero "Keep the evidence." with copy for Room persistence, notes, overlays and CSV/SVG reports. |

## Previous 0.8.0 — Phase 6 Impulse Response

| File | Context |
| --- | --- |
| [48-impulse-response-ir.png](48-impulse-response-ir.png) | Captured IR on final 0.8.0: overline Phase 6, source summary (8K FFT, 170.7 ms window, 48 kHz, coherence ≥0.50 accepted on 100% bins), **Verify channels** warning for duplicated built-in mic, arrival **0.000 ms / sample 0**, RT60 «—» with EDT-only label, violet bipolar impulse and green ETC 0…−60 dB chart with amber direct marker and ms axis. |
| [49-impulse-decay-reflections.png](49-impulse-decay-reflections.png) | Same capture scrolled to Decay fit: EDT **0.002 s**, T20 «—», T30 «—» and note that «—» means the decay threshold was not reached inside this IR window; REFLECTIONS heading follows. |
| [50-impulse-compare.png](50-impulse-compare.png) | After **Recapture IR**: `Compare · previous capture (thin grey)` legend; previous in-memory IR/ETC is overlaid as thin grey on the live measured chart (identical built-in delta captures overlay invisibly). |
| [02-measurements.png](02-measurements.png) | Phase 6 hero "Sound, in time." with Impulse Response available. |

## Previous 0.7.0 — Phase 5 Transfer Function

| File | Context |
| --- | --- |
| [46-transfer-live-h1.png](46-transfer-live-h1.png) | Real 2-channel built-in capture on the final 0.7.0 APK: H1 magnitude, wrapped phase and coherence plots with touch crosshair/readout, estimated delay + cross-correlation confidence, FFT/averaging controls. The phone duplicated one mic into both channels, so the UI shows **Verify channels** + an explicit warning that this is not independent dual-channel data. No fake response or hidden coherence. |
| [47-transfer-captured-trace.png](47-transfer-captured-trace.png) | After Capture trace: neutral thin captured-trace overlay on magnitude and phase, Captured trace legend, captured count. |
| [43-dashboard-segmented-top.png](43-dashboard-segmented-top.png), [30-dashboard-home-primary.png](30-dashboard-home-primary.png) | 0.7.0 dashboard with the same rounded top segmented control but reduced 10 sp labels. |
| [02-measurements.png](02-measurements.png) | Phase 5 Measurements hero ("Compare in and out.") with Transfer Function available. |

## Previous 0.6.1 captures

| File | Context |
| --- | --- |
| [43-dashboard-segmented-top.png](43-dashboard-segmented-top.png) | Dashboard top on 0.6.1: rounded filled segmented control matching the attached generator selector. Selected RTA/SPL/SPECTRO segments use the dark surface pill + border + white text; PAUSE is the neutral fourth equal-width action. BANDS/AVG/WEIGHT are centered in equal thirds with equal horizontal gaps. |
| [25-dashboard-live-all.png](25-dashboard-live-all.png) | Full live dashboard after 0.6.1 top redesign with all three modules enabled, equal settings columns, SPL line, 72-frame Spectro and RTA. |
| [26-dashboard-spectro-off.png](26-dashboard-spectro-off.png), [27-dashboard-spl-off.png](27-dashboard-spl-off.png), [28-dashboard-rta-off.png](28-dashboard-rta-off.png), [29-dashboard-paused.png](29-dashboard-paused.png) | Dashboard module toggle and PAUSE→RESUME checks with the new segmented control; paused label RESUME stays neutral. |
| [35-dashboard-rta-banding-menu.png](35-dashboard-rta-banding-menu.png) | BANDS dropdown on 0.6.1: **only 1/1, 1/3, 1/6 OCT**; test asserts tags for 1/12 and 1/24 do not exist. |
| [36-dashboard-rta-banding-1-6.png](36-dashboard-rta-banding-1-6.png) | BANDS set to 1/6 OCT on the final build; adaptive RTA bars and 60-row Spectro. |
| [37-dashboard-rta-averaging-menu.png](37-dashboard-rta-averaging-menu.png), [38-dashboard-rta-averaging-fast.png](38-dashboard-rta-averaging-fast.png), [39-dashboard-spl-weighting-menu.png](39-dashboard-spl-weighting-menu.png), [40-dashboard-spl-weighting-c.png](40-dashboard-spl-weighting-c.png) | Final 0.6.1 menus/live states in the equally centered settings row. |
| [03-tools.png](03-tools.png) | Tools without the Audio I/O card; only the Signal Generator entry and routing note. |
| [44-settings-cardless.png](44-settings-cardless.png), [05-settings.png](05-settings.png) | Cardless Settings, flat like the generator, with 24 dp extra bottom padding per grouped section + the page's 16 dp spacing (≈40 dp between sections). Audio I/O remains in Settings. |

## Current 0.6.0 redesign captures

| File | Context |
| --- | --- |
| [21-generator-idle.png](21-generator-idle.png) | Signal Generator stopped, final 0.6.1 build: cardless page, OUTPUT SIGNAL summary, round gold Play button, WAVEFORM selector, **log frequency ruler** 20 Hz–20 kHz, **horizontal Level (dBFS RMS) fader**, no ACTUAL OUTPUT / OUTPUT ROUTING / LIVE / IDLE. |
| [22-generator-live-sine.png](22-generator-live-sine.png) | Playing at −60.0 dBFS RMS: play triangle becomes stop square with “Stop output” caption; level fader disabled; ruler still enabled. No actual-output facts. |
| [23-generator-stopped.png](23-generator-stopped.png) | After the live ruler set 2 kHz and Stop: back to Start output, no idle pill. |
| [41-settings-generator-output-selector.png](41-settings-generator-output-selector.png) | Final 0.6.1 Settings → **Signal Generator output** form dropdown open after the cardless/spacing redesign; System default + Built-in speaker, Earpiece, Telephony, Other with channel/rate detail. Microphone section above shows `Automatic — Back microphone`. |
| [42-settings-microphone-selector.png](42-settings-microphone-selector.png) | Settings → **Microphone** form dropdown open after filtering to capture endpoints: Automatic — Back microphone, Back microphone, Bottom microphone (address-labelled built-ins). |
| [07-rta-live-bands.png](07-rta-live-bands.png), [08-rta-live-fft.png](08-rta-live-fft.png), [09-spl-uncalibrated.png](09-spl-uncalibrated.png), [10-spl-calibration-dialog.png](10-spl-calibration-dialog.png), [11-spl-live-calibrated.png](11-spl-live-calibrated.png), [12-spl-calibrated-run.png](12-spl-calibrated-run.png) | RTA/SPL checks refreshed after LIVE/IDLE pill removal (focused 2-test run). |

## Retained 0.5.2 captures not yet refreshed
| File | Context |
| --- | --- |
| [31-dashboard-tablet.png](31-dashboard-tablet.png) | Retained 0.5.2 tablet-width capture (older gold top actions). Its layout is superseded by the 0.6.1 segmented top; a tablet recapture was not part of the targeted 0.6.1 verification. |
### Final-release visual notes

- **Gold chrome, green/yellow/red data.** Interactive accent is CamLink-like gold
  `#F5B85C` (`#E2A84A` strong, `#FFD596` bright); it appears on the enabled top actions, bottom
  navigation selection, `OPEN` text + redirect glyph and theme/launcher mark. Measured data uses
  only green `#22C55E`, yellow `#FACC15`, red `#EF4444` (SPL line/value, RTA bars/peak pip,
  Spectro intensity). RTA presentation thresholds −36/−12 dBFS and SPL presentation bands
  85/105 dB are not safety limits. BANDS/AVG/WEIGHT labels and selected values intentionally use the same
  neutral `onSurfaceVariant` grey, not gold.
- **Two graphs, one axis.** Spectro and RTA both use the 20 Hz–20 kHz log frequency mapping,
  27 dp/4 dp plot insets and 31/63/125/250/500/1k/2k/4k/8k/16k tick positions. The visible full
  range is 20 Hz–20 kHz while labels remain at the familiar positions. Spectro spans the full
  range with a small outer alpha feather; newest FFT frame is at the bottom and older frames move
  upward (72-frame history).
- **Banding is shared and trimmed in 0.6.1.** Spectro row counts are 10/30/60 for 1/1, 1/3 and
  1/6; changing banding resets its history to the new geometry. RTA bars reflect 1/6 with a local
  16K FFT and adaptive bar gap; the saved workspace FFT is unchanged. 1/12 and 1/24 are removed
  from the model, both RTA/dashboard selectors and deep-link resolution, and bands below one
  native FFT bin remain omitted rather than invented.
- **Touch-only crosshair.** Instrumentation presses the RTA chart (pointer down), waits for the
  `CURSOR` readout to become present, then lifts the pointer and waits for `CURSOR` to clear.
  While held, the shared cursor draws a thin 0.75 dp vertical frequency line on RTA (and the same
  vertical line on Spectro) plus a 0.75 dp horizontal dBFS line + level marker on RTA only.
  There is deliberately no captured held-finger screenshot: Compose test capture cannot freeze
  mid-gesture without perturbing the test clock; the passing assertions are the evidence.
- **SPL honesty.** Without calibration, the unbadged dashboard value is the fixed +120 dB
  phone-mic estimate; the status is still in accessibility text and is never saved as
  calibration. The full SPL workspace remains the gate for calibrated dB SPL and runs and still
  shows em dashes when uncalibrated. `CALIBRATED` remains visible when a valid saved Phase 3
  calibration exists. No physical acoustic calibrator/external hardware was used; device media
  volume was 0 during Phase 4/0.5 verification. See
  [0.5.2 verification](../release-0.5.2-verification.md) and
  [Live dashboard reference](../live-dashboard.md).
- **Screen awake.** While the dashboard is displayed the Activity window carries
  `FLAG_KEEP_SCREEN_ON`; instrumentation asserted it set on the dashboard and cleared after
  navigating to Measure. A final-APK `dumpsys window` capture shows `fl=KEEP_SCREEN_ON` on the
  MainActivity window. Other screens keep the normal system timeout.
- **Device state.** Phone rotation was fixed for captures and restored after verification.
  Screens show real differing live values and room/mic conditions. The 0.5.1 session included a
  phone reboot and user unlock; final instrumentation was run awake and unlocked. Wide capture
  is simulated tablet width on the same phone, not a second device.

## Refreshed workspace captures (0.5.2 final run)

| File | Context |
| --- | --- |
| [02-measurements.png](02-measurements.png) | Measurements: Phase 4 progress and instrument lineup. |
| [03-tools.png](03-tools.png) | Tools: Audio I/O summary, Signal Generator entry and routing note. |
| [04-sessions.png](04-sessions.png) | Sessions empty state and future model. |
| [05-settings.png](05-settings.png) | Settings: theme, haptics, motion, audio context, diagnostics. |
| [07-rta-live-bands.png](07-rta-live-bands.png) | Full RTA workspace, auto-live input, real 1/3-octave bars (now gold) and PEAK. |
| [08-rta-live-fft.png](08-rta-live-fft.png) | Full RTA after Display → FFT: live Hann FFT spectrum and PEAK. |
| [09-spl-uncalibrated.png](09-spl-uncalibrated.png) | SPL workspace, automatically live but uncalibrated: em dashes, `No active calibration`. |
| [10-spl-calibration-dialog.png](10-spl-calibration-dialog.png) | SPL calibration dialog with live Z·Fast reference and calibrator field. |
| [11-spl-live-calibrated.png](11-spl-live-calibrated.png) | SPL workspace after Save calibration: CALIBRATED live reading. |
| [12-spl-calibrated-run.png](12-spl-calibrated-run.png) | C-weighted Slow selection and saved calibrated run/history. |
| [21-generator-idle.png](21-generator-idle.png) | Signal Generator idle: no output stream open, target dBFS RMS hero and controls. |
| [22-generator-live-sine.png](22-generator-live-sine.png) | Generator live: real Built-in speaker Oboe stream format, measured RMS/Peak, 0 xruns/0 clipped. |
| [23-generator-stopped.png](23-generator-stopped.png) | Generator after stop: Idle/no stream, last valid settings persisted. |

## Retained historical captures (Phases 1–4)

| File | Context |
| --- | --- |
| [01-home-live.png](01-home-live.png) | Phase 4 Home with old input monitor/quick cards — replaced on the main page by the live dashboard. |
| [06-audio-io-live.png](06-audio-io-live.png) | Phase 4 Audio I/O live input stream and Android device inventory. |
| [15-spl-uncalibrated.png](15-spl-uncalibrated.png) · [16-spl-calibration-dialog.png](16-spl-calibration-dialog.png) · [17-spl-live-calibrated.png](17-spl-live-calibrated.png) · [18-spl-calibrated-run.png](18-spl-calibrated-run.png) | Phase 3/4 SPL workspace captures. |
| [19-spl-live-uncalibrated.png](19-spl-live-uncalibrated.png) · [20-spl-tablet-expanded.png](20-spl-tablet-expanded.png) | Phase 3 uncalibrated/tablet SPL historical evidence; 20 shows v0.3.0 rail. |
| [24-generator-tablet-expanded.png](24-generator-tablet-expanded.png) | Phase 4 generator at simulated tablet width with explicit Built-in speaker selected. |
| [10-rta-controls-tall.png](10-rta-controls-tall.png) · [11-rta-a-weighted-1-24.png](11-rta-a-weighted-1-24.png) · [12-tablet-expanded-phase1.png](12-tablet-expanded-phase1.png) · [13-tablet-medium-phase1.png](13-tablet-medium-phase1.png) · [14-rta-tablet-expanded.png](14-rta-tablet-expanded.png) | Phase 1/2 historical control/tablet captures referenced by earlier verification records. |

**SPL calibration honesty note.** Calibration captures exercise calibration arithmetic using a live
Z·Fast reading and the default 94.0 dB SPL reference field; no physical acoustic calibrator was
used. This is not a certified sound level meter. See
[Phase 3 verification](../phase-3-verification.md) and [SPL reference](../spl.md).

Live values differ between moments because they are real measurements, not painted fixtures.
Instrumentation waits for the real PEAK/readouts and labels before capture. The Generator test
sets −60 dBFS RMS through the real numeric field, selects Built-in speaker, starts output, waits
for real telemetry, edits sine frequency 1000→2000 Hz while Stop output remains visible, stops
and selects White noise. See [0.5.2 verification](../release-0.5.2-verification.md).
