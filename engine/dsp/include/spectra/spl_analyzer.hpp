#pragma once

#include <array>
#include <atomic>
#include <cstdint>

#include "spectra/triple_buffer.hpp"

namespace spectra {

/** Frequency weighting code shared with the Kotlin model and JNI. */
enum class SplWeighting : std::uint32_t {
    Z = 0,
    A = 1,
    C = 2,
};

constexpr std::uint32_t kSplWeightingCount = 3;
constexpr std::uint32_t kSplWeightingA = static_cast<std::uint32_t>(SplWeighting::A);
constexpr std::uint32_t kSplWeightingC = static_cast<std::uint32_t>(SplWeighting::C);
constexpr float kSplFloorDb = -120.0f;
constexpr double kSplFastTimeSeconds = 0.125;
constexpr double kSplSlowTimeSeconds = 1.0;

/**
 * One immutable SPL detector snapshot. All levels are relative dBFS of the frequency-weighted
 * signal. Calibration is a separate scalar offset applied by the app, so the audio/native path
 * never assumes a microphone sensitivity and cannot accidentally present uncalibrated data as SPL.
 *
 * Conventions:
 *  - fastDb / slowDb: RMS-based exponential detectors with 125 ms / 1 s time constants, computed
 *    on the frequency-weighted signal (IEC-style F/S detector behaviour).
 *  - fastMaxDb / fastMinDb / slowMaxDb / slowMinDb: extrema of the corresponding time-weighted
 *    levels since reset. Power-domain extrema are tracked to avoid missing intra-block peaks.
 *  - peakDb: maximum absolute frequency-weighted sample since reset (instantaneous peak, not an
 *    F/S RMS level). A full-scale sine reads about 0 dBFS peak and -3.01 dBFS RMS.
 *  - leqDb: 10 log10(mean square of the frequency-weighted signal over the measurement interval).
 *  - elapsedMillis: sample count / sample rate since reset, rounded down.
 */
struct SplFrame {
    std::uint64_t sequence = 0;
    std::uint32_t sampleRate = 0;
    std::uint64_t sampleCount = 0;
    std::uint64_t elapsedMillis = 0;
    float floorDb = kSplFloorDb;
    std::uint32_t weightingFit = 0;
    std::array<float, kSplWeightingCount> fastDb{};
    std::array<float, kSplWeightingCount> slowDb{};
    std::array<float, kSplWeightingCount> fastMaxDb{};
    std::array<float, kSplWeightingCount> slowMaxDb{};
    std::array<float, kSplWeightingCount> fastMinDb{};
    std::array<float, kSplWeightingCount> slowMinDb{};
    std::array<float, kSplWeightingCount> peakDb{};
    std::array<float, kSplWeightingCount> leqDb{};
};

/**
 * Real-time Sound Pressure Level detector (relative to full scale).
 *
 * Input is channel 0 of the interleaved float stream. Z is a true bypass; A and C are real
 * time-domain IIR filters (cascaded second-order sections). For common sample rates the analog
 * pole/zero prototype is fitted against the IEC 61672-1 analytic curve at the bilinear-warped
 * frequencies, then bilinear-transformed; this keeps the digital magnitude response accurate
 * across 20 Hz-20 kHz instead of the plain bilinear design's high-frequency droop. See
 * docs/spl.md for the fitted design and measured tolerances. Other sample rates use the plain
 * bilinear prototype and set weightingFit=0 so the UI can disclose reduced high-frequency accuracy.
 *
 * Threading:
 *  - process() is the audio-thread entry point; it never allocates, locks, logs or calls JNI.
 *  - resetForStream() is a control-thread operation and must only run while no callback is live.
 *  - requestReset() is thread-safe; the next process() block begins a new measurement interval.
 *  - loadLatest() is single-reader and lock-free (latest complete frame wins).
 */
class SplAnalyzer {
public:
    SplAnalyzer() noexcept;
    SplAnalyzer(const SplAnalyzer&) = delete;
    SplAnalyzer& operator=(const SplAnalyzer&) = delete;

    void process(const float* interleavedSamples,
                 std::uint32_t frames,
                 std::uint32_t channels,
                 std::uint32_t sampleRate) noexcept;

    bool loadLatest(SplFrame& out) noexcept;

    /** Begin a fresh measurement interval at the next audio block (sequence stays monotonic). */
    void requestReset() noexcept;

    /** Reset the stream epoch and publish an empty frame. Call only with no callback live. */
    void resetForStream() noexcept;

private:
    static constexpr std::uint32_t kMaxSectionsPerWeighting = 3;

    struct Biquad {
        double b0 = 1.0;
        double b1 = 0.0;
        double b2 = 0.0;
        double a1 = 0.0;
        double a2 = 0.0;
        double s1 = 0.0;
        double s2 = 0.0;

        double process(double x) noexcept {
            const double y = b0 * x + s1;
            s1 = b1 * x - a1 * y + s2;
            s2 = b2 * x - a2 * y;
            return y;
        }
    };

    struct WeightingFilter {
        std::array<Biquad, kMaxSectionsPerWeighting> sections{};
        std::uint32_t count = 0;
    };

    void configureForRate(std::uint32_t sampleRate) noexcept;
    void resetFilters() noexcept;
    void resetMeasurementState() noexcept;
    void publishEmpty() noexcept;
    void buildWeightingFilters(std::uint32_t sampleRate) noexcept;
    static float powerToDb(double power) noexcept;

    std::array<WeightingFilter, kSplWeightingCount> filters_{};
    std::array<double, kSplWeightingCount> fastPower_{};
    std::array<double, kSplWeightingCount> slowPower_{};
    std::array<double, kSplWeightingCount> energy_{};
    std::array<double, kSplWeightingCount> peakPower_{};
    std::array<double, kSplWeightingCount> fastMaxPower_{};
    std::array<double, kSplWeightingCount> slowMaxPower_{};
    std::array<double, kSplWeightingCount> fastMinPower_{};
    std::array<double, kSplWeightingCount> slowMinPower_{};

    std::uint32_t configuredRate_ = 0;
    double fastAlpha_ = 1.0;
    double slowAlpha_ = 1.0;
    bool weightingFit_ = false;
    bool measurementInitialized_ = false;
    std::uint64_t sampleCount_ = 0;
    std::uint64_t sequence_ = 0;

    SplFrame publishFrame_{};
    TripleBuffer<SplFrame> frameBuffer_{};
    std::atomic<bool> resetRequested_{false};
};

}  // namespace spectra
