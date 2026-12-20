#include "spectra/level_analyzer.hpp"

#include <algorithm>
#include <cmath>
#include <limits>

namespace spectra {
namespace {

constexpr double kPowerFloor = 1.0e-12;  // -120 dBFS expressed as mean square
constexpr double kAmplitudeFloor = 1.0e-6;

double sanitizeTimeConstant(float value) noexcept {
    if (!std::isfinite(value) || value <= 0.0f) {
        return 0.001;
    }
    return static_cast<double>(value);
}

}  // namespace

LevelAnalyzer::LevelAnalyzer(LevelAnalyzerConfig config) noexcept : config_(config) {}

void LevelAnalyzer::reset() noexcept {
    power_ = 0.0;
    peakLinear_ = 0.0;
    initialized_ = false;
}

LevelReadings LevelAnalyzer::process(const float* interleavedSamples,
                                     std::uint32_t frames,
                                     std::uint32_t channels,
                                     std::uint32_t sampleRate) noexcept {
    if (interleavedSamples == nullptr || frames == 0 || channels == 0 || sampleRate == 0) {
        return current();
    }

    const std::uint64_t sampleCount64 =
        static_cast<std::uint64_t>(frames) * static_cast<std::uint64_t>(channels);
    if (sampleCount64 > static_cast<std::uint64_t>(std::numeric_limits<std::size_t>::max())) {
        return current();
    }
    const auto sampleCount = static_cast<std::size_t>(sampleCount64);

    double sumSquares = 0.0;
    float blockPeak = 0.0f;
    std::size_t finiteSamples = 0;

    for (std::size_t i = 0; i < sampleCount; ++i) {
        const float sample = interleavedSamples[i];
        if (!std::isfinite(sample)) {
            continue;
        }
        const float magnitude = std::fabs(sample);
        blockPeak = std::max(blockPeak, magnitude);
        const double wide = static_cast<double>(sample);
        sumSquares += wide * wide;
        ++finiteSamples;
    }

    const double blockPower =
        finiteSamples == 0 ? 0.0 : sumSquares / static_cast<double>(finiteSamples);
    const double blockDuration =
        static_cast<double>(frames) / static_cast<double>(sampleRate);

    if (!initialized_) {
        // Start from the first block instead of attacking from an artificial zero.
        power_ = blockPower;
        peakLinear_ = static_cast<double>(blockPeak);
        initialized_ = true;
    } else {
        const double rmsAlpha = 1.0 - std::exp(
            -blockDuration / sanitizeTimeConstant(config_.rmsTimeConstantSeconds));
        power_ += rmsAlpha * (blockPower - power_);
        if (power_ < 0.0) {
            power_ = 0.0;
        }
        const double peakDecay = std::exp(
            -blockDuration / sanitizeTimeConstant(config_.peakDecayTimeConstantSeconds));
        peakLinear_ = std::max(static_cast<double>(blockPeak), peakLinear_ * peakDecay);
    }

    return current();
}

LevelReadings LevelAnalyzer::current() const noexcept {
    LevelReadings readings{};
    if (peakLinear_ > kAmplitudeFloor) {
        readings.peakDb = static_cast<float>(
            std::max(static_cast<double>(kFloorDb), 20.0 * std::log10(peakLinear_)));
    } else {
        readings.peakDb = kFloorDb;
    }

    if (power_ > kPowerFloor) {
        readings.rmsDb = static_cast<float>(
            std::max(static_cast<double>(kFloorDb), 10.0 * std::log10(power_)));
    } else {
        readings.rmsDb = kFloorDb;
    }
    return readings;
}

}  // namespace spectra
