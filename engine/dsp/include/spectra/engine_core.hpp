#pragma once

#include <atomic>
#include <cstdint>

#include "spectra/audio_format.hpp"
#include "spectra/level_analyzer.hpp"
#include "spectra/rta_analyzer.hpp"
#include "spectra/spl_analyzer.hpp"
#include "spectra/triple_buffer.hpp"

namespace spectra {

enum class EngineState : std::uint32_t {
    Idle = 0,
    Starting = 1,
    Running = 2,
    Error = 3,
    Unavailable = 4,
};

/**
 * One immutable telemetry frame. This POD-like type is what the audio thread hands to UI/network
 * readers through TripleBuffer. Input preset is encoded as the platform enum value (diagnostic).
 */
struct EngineTelemetry {
    std::uint64_t sequence = 0;
    std::uint32_t state = 0;
    std::uint32_t sampleRate = 0;
    std::uint32_t channelCount = 0;
    std::uint32_t framesPerBurst = 0;
    std::uint32_t callbackFrames = 0;
    std::uint64_t framesCaptured = 0;
    std::uint32_t xRuns = 0;
    std::int32_t errorCode = 0;
    std::uint32_t restartCount = 0;
    std::uint32_t exclusive = 0;
    std::int32_t deviceId = 0;
    std::uint32_t inputPreset = 0;
    float peakDb = -120.0f;
    float rmsDb = -120.0f;
    std::uint64_t elapsedMillis = 0;
};

/**
 * Platform-neutral engine state and telemetry repository.
 *
 * Threading contract:
 *  - processInput() is the audio-thread entry point and is allocation-, lock- and I/O-free.
 *  - beginStarting(), beginRunning(), markStopped(), markError() and recordRestart() are control
 *    operations. The I/O adapter must not call a control operation while its data callback can run.
 *  - telemetry() is single-reader and may be called from a UI/diagnostic thread at any time.
 *
 * This strict single-writer rule keeps TripleBuffer lock-free and avoids any wait on the audio
 * thread. Phase 2's DSP graph will consume the same input blocks before publishing snapshots.
 */
class EngineCore {
public:
    EngineCore() noexcept = default;

    void beginStarting(bool freshSession) noexcept;
    void beginRunning(const AudioFormat& format) noexcept;
    void markStopped() noexcept;
    void markError(std::int32_t errorCode) noexcept;
    void recordRestart() noexcept;
    void setXRuns(std::uint32_t xRuns) noexcept;

    /**
     * Select RTA analysis parameters. Safe to call while audio is running: the packed config is
     * published atomically and applied by the audio thread on its next block. Invalid configs are
     * rejected and leave the current config untouched.
     */
    bool configureRta(const RtaConfig& config) noexcept;

    /** Ask the audio thread to restart peak-hold accumulation at the next computed frame. */
    void resetRtaPeakHold() noexcept;

    /**
     * Single-reader access to the newest RTA frame. Returns the loaded frame; an empty frame has
     * sequence 0 (no FFT frame yet, stream stopped, or config pending).
     */
    bool rtaFrame(RtaFrame& out) noexcept;

    /**
     * Single-reader access to the newest SPL detector frame. Calibration is kept out of the native
     * path by design: the detector publishes relative dBFS for Z, A and C and the app applies one
     * explicit offset.
     */
    bool splFrame(SplFrame& out) noexcept;

    /** Begin a fresh SPL measurement interval (Leq, extrema, peak and elapsed time reset). */
    void resetSplMeasurement() noexcept;

    /** Real-time entry point. Computes input metering + RTA + SPL and publishes snapshots. */
    void processInput(const float* interleavedSamples,
                      std::uint32_t frames,
                      std::uint32_t channels,
                      std::uint32_t sampleRate) noexcept;

    /** Single-reader access to the newest published telemetry. Never blocks. */
    EngineTelemetry telemetry() noexcept;

    EngineState state() const noexcept;

private:
    void publishFromControl() noexcept;
    void fillSnapshot(EngineTelemetry& snapshot) noexcept;

    std::atomic<std::uint32_t> state_{static_cast<std::uint32_t>(EngineState::Idle)};
    std::atomic<std::uint32_t> sampleRate_{0};
    std::atomic<std::uint32_t> channelCount_{0};
    std::atomic<std::uint32_t> framesPerBurst_{0};
    std::atomic<std::uint32_t> callbackFrames_{0};
    std::atomic<std::uint32_t> inputPreset_{0};
    std::atomic<std::uint32_t> exclusive_{0};
    std::atomic<std::int32_t> deviceId_{0};
    std::atomic<std::uint32_t> xRuns_{0};
    std::atomic<std::uint32_t> restartCount_{0};
    std::atomic<std::int32_t> errorCode_{0};
    std::atomic<std::uint64_t> framesCaptured_{0};
    std::atomic<float> peakDb_{-120.0f};
    std::atomic<float> rmsDb_{-120.0f};

    LevelAnalyzer levelAnalyzer_{};
    RtaAnalyzer rtaAnalyzer_{};
    SplAnalyzer splAnalyzer_{};
    std::atomic<std::uint32_t> pendingRtaConfig_{
        packRtaConfig(RtaConfig{})};
    TripleBuffer<EngineTelemetry> telemetryBuffer_{};
    EngineTelemetry lastTelemetry_{};
    std::uint64_t sequence_ = 0;
};

}  // namespace spectra
