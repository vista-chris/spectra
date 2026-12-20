#pragma once

#include <cstdint>

namespace spectra {

struct LevelAnalyzerConfig {
    /** RMS averaging time constant. 125 ms mirrors the familiar "Fast" meter feel. */
    float rmsTimeConstantSeconds = 0.125f;
    /** Linear peak-hold release time constant. */
    float peakDecayTimeConstantSeconds = 0.4f;
};

struct LevelReadings {
    float peakDb = -120.0f;
    float rmsDb = -120.0f;
};

/**
 * Relative input-health meter. Outputs dBFS, not dB SPL.
 *
 * The analyzer is intentionally small and allocation-free: future RTA/SPL blocks can feed the same
 * audio callback without coupling to UI rendering. Non-finite samples are ignored.
 */
class LevelAnalyzer {
public:
    static constexpr float kFloorDb = -120.0f;

    explicit LevelAnalyzer(LevelAnalyzerConfig config = {}) noexcept;

    void reset() noexcept;

    /**
     * Process an interleaved float block.
     *
     * @param interleavedSamples PCM float samples, frames * channels long.
     * @param frames Number of frames in the block.
     * @param channels Interleaved channel count (1 or more).
     * @param sampleRate Stream sample rate in Hz.
     */
    LevelReadings process(const float* interleavedSamples,
                          std::uint32_t frames,
                          std::uint32_t channels,
                          std::uint32_t sampleRate) noexcept;

    LevelReadings current() const noexcept;

private:
    LevelAnalyzerConfig config_{};
    double power_ = 0.0;
    double peakLinear_ = 0.0;
    bool initialized_ = false;
};

}  // namespace spectra
