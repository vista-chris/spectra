# SPECTRA DSP core

`spectra_core` is the platform-neutral, real-time-safe foundation shared by Android today and
desktop audio back-ends later. It has no Android, JNI, Oboe, or UI dependency.

The Phase 1 library provides:

- `EngineCore`: engine state and input-health telemetry, decoupled from audio I/O.
- `LevelAnalyzer`: relative peak/RMS input metering in dBFS (not calibrated SPL).
- `TripleBuffer`: single-writer/single-reader, allocation-free measurement hand-off.
- `AudioFormat` and version headers.

## Host tests

From this directory:

```powershell
cmake -S . -B build -G Ninja -DSPECTRA_BUILD_TESTS=ON
cmake --build build
ctest --test-dir build --output-on-failure
```

The Android JNI adapter lives in `../android` and consumes this library through
`add_subdirectory`.
