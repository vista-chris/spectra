# SPECTRA 0.6.0 — Signal Generator / Settings / microphone redesign

**Release:** 0.6.0, versionCode 8. APK: [SPECTRA-0.6.0-debug.apk](../SPECTRA-0.6.0-debug.apk)
(32,690,839 bytes, SHA-256
`282C4D79C0FCAE78244F08BA4397DE9196FF634CDB24BEE6933CF0FCA84794BC`).

## What changed

### Signal Generator
- The **sine frequency selector is now a horizontal logarithmic ruler** from 20 Hz to 20 kHz
  (major ticks 20/50/100/200/500/1k/2k/5k/10k/20k). Drag/tap tunes it; it also exposes accessible
  progress semantics (`SetProgress`). A large mono readout shows the tuned frequency. Sine tuning
  remains available while output is active.
- The transport is a **round Play button** beside the signal summary. It shows a gold triangle and
  “Start output” caption when stopped and a stop square / “Stop output” caption when active. It is
  disabled when there is no valid/available route or when high-level acknowledgement is required.
- The **Level (dBFS RMS)** control is a **horizontal fader** (`Slider`) with −80.0 and waveform
  maximum endpoints (tone −4.0, noise −18.0 dBFS RMS), a large numeric readout and lock while
  active. The high-level confirmation remains.
- **ACTUAL OUTPUT is removed from the generator page.** No stream facts are shown on the screen.
- **OUTPUT ROUTING is removed from the generator page** and moved to **Settings → Signal Generator
  output**, shown as a filled form-style dropdown (`SpectraFormSelector`) with System default +
  Android-reported outputs and channel/sample-rate detail. It is disabled while output is active.
  The saved-route-missing warning points the user to Settings instead of a now-removed card.
- **Generator cards/borders are removed**: the controls sit directly on the page background.
- The sweep/noise controls, safety notes, footer and DataStore persistence remain. Sine frequency
  updates through the ruler while playing; level/waveform/sweep lock until Stop.

### General
- **LIVE and IDLE pills are removed app-wide.** `EngineStatusPill` and the RTA status pill return
  no UI for RUNNING/IDLE; only transient/attention states (CONNECTING, CHECK INPUT, UNAVAILABLE)
  keep a status pill. The generator no longer has a generator-status pill. Tools/Settings input
  summaries no longer begin with “Live ·” or say “Idle”.
- **Settings → Microphone** is a new form selector for the input microphone. It lists real capture
  endpoints (built-in, USB, wired, Bluetooth, line), with **Automatic** first. Automatic selects the
  top built-in mic when multiple built-in mics exist, otherwise the back/top-edge built-in mic,
  then bottom, then any other built-in in stable ID order. With only one built-in mic Android's
  default is left alone. Explicit selections persist in DataStore and restart a running input.
- Android's `AudioDeviceInfo.address` is now carried on `AudioDevice` and exposed built-in input
  names (`Top microphone`, `Back microphone`, `Bottom microphone`) come from that address, so the
  multiple built-in microphones are distinguishable in Settings and the Audio I/O inventory.
- Native input path: `AndroidInputEngine.start(preferredSampleRate, requestedDeviceId)` passes the
  chosen ID into Oboe's `setDeviceId`. If that endpoint cannot be opened, it falls back to Android's
  default input; telemetry reports the device actually opened. Supervisor reconnect retains the
  requested ID and also has a default-input fallback.

## Verification performed (targeted only)

Per instruction, **no full JVM/native/instrumentation suite was run** for this incremental update.
Only the specific new/changed behavior was checked.

| Check | Result | Evidence |
| --- | --- | --- |
| New `MicrophoneSelectionTest` (6 tests) | PASS | [model unit log](evidence/release-0.6.0-model-unit-focused.txt) |
| Updated `GeneratorMathTest` incl. ruler log mapping/snap (8 tests) | PASS | [generator unit log](evidence/release-0.6.0-generator-unit-focused.txt) |
| On-device `generatorUsesRulerPlayFaderAndSettingsRouting` | **OK (1 test), 17.206 s** | [instrumentation log](evidence/release-0.6.0-generator-focused.txt) |
| On-device `microphoneSettingsPreferTopAndSwitchInput` | **OK (1 test), 9.303 s** | [instrumentation log](evidence/release-0.6.0-microphone-focused.txt) |
| On-device RTA + SPL tests after badge removal | **OK (2 tests), 43.045 s** | [instrumentation log](evidence/release-0.6.0-badges-focused.txt) |

Commands used (Gradle 8.x wrapper, JDK 21, Android SDK at `C:\Users\CHURCH\camlink-tools\sdk`):

```powershell
.\gradlew.bat :core:model:test --tests 'com.spectra.model.MicrophoneSelectionTest'
.\gradlew.bat :app:testDebugUnitTest --tests 'com.spectra.app.feature.generator.GeneratorMathTest'
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
adb -s or5heaskjnmvqkqc shell am instrument -w -e class 'com.spectra.app.Phase1SmokeTest#generatorUsesRulerPlayFaderAndSettingsRouting' com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s or5heaskjnmvqkqc shell am instrument -w -e class 'com.spectra.app.Phase1SmokeTest#microphoneSettingsPreferTopAndSwitchInput' com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s or5heaskjnmvqkqc shell am instrument -w -e class 'com.spectra.app.Phase1SmokeTest#rtaWorkspaceShowsRealSpectrumAndStopsCleanly,com.spectra.app.Phase1SmokeTest#splWorkspaceAutoReadsCalibratesMeasuresSavesAndStops' com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
```

Device: Xiaomi 24117RN76G, Android 16/API 36, serial `or5heaskjnmvqkqc`, 1080×2400 @450 dpi.

### What the focused device tests actually asserted
- **Generator:** the Settings form selector is opened, screenshot captured, then Built-in speaker
  chosen; generator opens with play button + Start caption; `ACTUAL OUTPUT`, `OUTPUT ROUTING`,
  `LIVE`, and `IDLE` assert as absent; level fader set through accessible progress to −60 reading
  `−60.0`; Play starts and button caption becomes Stop; live ruler SetProgress changes the summary
  to `2 kHz sine` while the engine remains active; Stop returns to Start; White changes the
  summary to White noise. Screenshots `21`, `22`, `23`, `41`.
- **Microphone:** with a clean install, the test reads the real Android input inventory; on this
  phone it returned Back microphone and Bottom microphone (addresses `back` and `bottom`).
  `MicrophoneSelection.automaticDeviceId` is expected non-null and the actual Oboe status device ID
  is waited on to equal that automatic choice — i.e. **back/top-edge built-in mic**, because no
  `top`-addressed mic is exposed by this phone. The Settings mic form opens; another built-in
  (Bottom) is selected and the actual engine device ID changes to it; Automatic is chosen again
  and the engine returns to the automatic device. Screenshot `42`.
- **Badge removal:** RTA and SPL workspace checks open live workspaces, assert no exact `LIVE`
  badge text, and still complete stop/calibration/save flows. Captures `07`–`12` refreshed.
- Unit tests confirm top-preferred ordering, back fallback, explicit-choice precedence, missing
  choice fallback, external input explicit selection, microphone-position mapping, log ruler
  endpoints/round-trip and practical snap steps.

## Screenshots

- [Generator idle](screenshots/21-generator-idle.png), [playing](screenshots/22-generator-live-sine.png),
  [stopped](screenshots/23-generator-stopped.png) — borderless page, ruler, round play button,
  horizontal fader, no ACTUAL OUTPUT and no OUTPUT ROUTING.
- [Settings output selector](screenshots/41-settings-generator-output-selector.png) —
  moved OUTPUT ROUTE form dropdown in Settings.
- [Settings microphone selector](screenshots/42-settings-microphone-selector.png) — Automatic —
  Back microphone plus the phone's two built-in mics; no telephony/generic routed noise in the list.
- [RTA bands](screenshots/07-rta-live-bands.png) / [SPL uncalibrated](screenshots/09-spl-uncalibrated.png)
  — current captures without the old LIVE pill (the page's overline wording LIVE SPECTRUM is text,
  not a pill badge).

## Honest limitations / scope
- This handset exposes `back` and `bottom` built-in mic addresses, **not** a `top` address. The
  implementation's top-preferred path is covered by model unit tests; on-device default is the
  back/top-edge built-in mic. Other OEMs that report `top` will select it by the same ranking.
- Multiple-input *telephony/HDMI/other* Android sources were hidden from the Settings microphone
  form to keep it to real capture endpoints; they remain visible in the Audio I/O inventory.
- The on-device test verifies the selection reaches the Oboe device ID telemetry and restarts the
  input; it does not measure physical acoustic capture from each mic (no anechoic/acoustic source).
- No physical acoustic calibration, external hardware, audio-focus-loss force, or device-disconnect
  was used in this 0.6.0 update. Existing 0.5.2 full-suite results remain historical evidence only.
- No full suite, lint, or native host test rerun was performed for 0.6.0; the APK was compiled
  through `:app:assembleDebug :app:assembleDebugAndroidTest` and those targeted checks passed.
