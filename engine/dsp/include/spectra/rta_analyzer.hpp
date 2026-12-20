#pragma once

#include <array>
#include <atomic>
#include <cstdint>

#include "spectra/triple_buffer.hpp"

namespace spectra {

/** Frequency-domain weighting applied to each FFT bin before averaging and band aggregation. */
enum class RtaWeighting : std::uint32_t {
    Z = 0,
    A = 1,
    C = 2,
};

struct RtaConfig {
    std::uint32_t fftSize = 8192;
    /** Denominator of a fractional octave: 1, 3, 6, 12 or 24. */
    std::uint32_t bandFraction = 3;
    /** Exponential power-averaging time constant. 0 = no averaging. */
    std::uint32_t averagingMillis = 500;
    RtaWeighting weighting = RtaWeighting::Z;
    bool peakHold = true;
};

constexpr std::uint32_t kRtaMinFft = 2048;
constexpr std::uint32_t kRtaMaxFft = 16384;
constexpr std::uint32_t kRtaFftOptionCount = 4;
constexpr std::uint32_t kRtaMaxBins = kRtaMaxFft / 2 - 1;  // positive bins, excluding Nyquist
constexpr std::uint32_t kRtaMaxBands = 256;
constexpr std::uint32_t kRtaInvalidConfig = 0xFFFFFFFFu;
constexpr float kRtaFloorDb = -120.0f;
constexpr float kRtaPeakHoldDecayDbPerSecond = 12.0f;

bool isValidRtaConfig(const RtaConfig& config) noexcept;

/** Pack a configuration into one lock-free atomic. Returns kRtaInvalidConfig when invalid. */
std::uint32_t packRtaConfig(const RtaConfig& config) noexcept;

RtaConfig unpackRtaConfig(std::uint32_t packed) noexcept;

/**
 * One immutable RTA snapshot. Arrays are sized for the largest FFT so this remains a trivially
 * copyable POD-like value suitable for TripleBuffer. Readers must honour binCount/bandCount.
 *
 * Level conventions:
 *  - spectrumDb / peakHoldDb are tone-calibrated relative dBFS: a bin-centred full-scale sine is
 *    about -3.01 dBFS. The Hann equivalent-noise-bandwidth factor (1.5) has been included.
 *  - bandDb / bandPeakDb come from integrating the PSD over each fractional-octave band, so
 *    broadband noise power in a band is not inflated by the window ENBW.
 *  - bass bands narrower than one FFT bin are omitted rather than interpolated as if measured.
 */
struct RtaFrame {
    std::uint64_t sequence = 0;
    std::uint32_t sampleRate = 0;
    std::uint32_t fftSize = 0;
    std::uint32_t hopSize = 0;
    std::uint32_t binCount = 0;
    std::uint32_t bandCount = 0;
    std::uint32_t bandFraction = 0;
    std::uint32_t averagingMillis = 0;
    std::uint32_t weighting = 0;
    std::uint32_t peakHoldEnabled = 0;
    float binSpacingHz = 0.0f;
    float enbw = 1.5f;
    std::uint64_t spectraComputed = 0;
    std::array<float, kRtaMaxBins> spectrumDb{};
    std::array<float, kRtaMaxBins> peakHoldDb{};
    std::array<float, kRtaMaxBands> bandDb{};
    std::array<float, kRtaMaxBands> bandPeakDb{};
    std::array<float, kRtaMaxBands> bandCentreHz{};
};

/**
 * Real-time analyzer: periodic Hann window, real-input FFT, fractional-octave aggregation,
 * exponential PSD averaging, frequency-domain A/C weighting and per-bin/band peak hold.
 *
 * Threading:
 *  - process() is called only by the audio thread and never allocates, locks, logs or calls JNI.
 *  - resetForStream()/loadLatest() are the control/reader operations. resetForStream() must only be
 *    called while no process() callback can run; loadLatest() is single-reader.
 *  - requestPeakHoldReset() is thread-safe and consumed by the audio thread.
 *
 * All large scratch arrays are sized once. Configuration changes are detected inside process()
 * and simply clear bounded buffers; no memory is allocated after construction.
 */
class RtaAnalyzer {
public:
    RtaAnalyzer() noexcept;
    RtaAnalyzer(const RtaAnalyzer&) = delete;
    RtaAnalyzer& operator=(const RtaAnalyzer&) = delete;

    /** Audio-thread entry point. packedConfig is the value produced by packRtaConfig(). */
    void process(const float* interleavedSamples,
                 std::uint32_t frames,
                 std::uint32_t channels,
                 std::uint32_t sampleRate,
                 std::uint32_t packedConfig) noexcept;

    /** Reader-owned: get the newest published frame or the last one when no new frame exists. */
    bool loadLatest(RtaFrame& out) noexcept;

    /** Request a peak-hold reset; applied at the start of the next process() call. */
    void requestPeakHoldReset() noexcept;

    /** Reset the run and publish an empty frame (sequence == 0). Call only with no callback live. */
    void resetForStream() noexcept;

    RtaConfig config() const noexcept { return config_; }
    std::uint32_t packedConfig() const noexcept { return appliedPacked_; }

    /** Frequency (Hz) of the first interval of a fractional-octave band centred on centreHz. */
    static double bandLowerEdge(double centreHz, std::uint32_t fraction) noexcept;
    static double bandUpperEdge(double centreHz, std::uint32_t fraction) noexcept;

private:
    struct BandSpec {
        double centreHz = 0.0;
        double lowerHz = 0.0;
        double upperHz = 0.0;
        std::uint32_t firstBin = 0;  // absolute FFT bin index k, not array index
        std::uint32_t lastBin = 0;
    };

    struct BandCandidate {
        double centreHz = 0.0;
        double lowerHz = 0.0;
        double upperHz = 0.0;
    };

    void applyConfigAndRate(std::uint32_t packedConfig, std::uint32_t sampleRate) noexcept;
    void rebuildActiveBands() noexcept;
    void resetProcessingState() noexcept;
    void clearPeaks() noexcept;
    void processFrame() noexcept;
    void publishEmpty() noexcept;
    void runFft() noexcept;
    double weightingGainSquared(std::uint32_t bin, double binSpacing) const noexcept;

    RtaConfig config_{};
    std::uint32_t appliedPacked_ = kRtaInvalidConfig;
    std::uint32_t fftIndex_ = 0;
    std::uint32_t fftSize_ = 0;
    std::uint32_t hopSize_ = 0;
    std::uint32_t binCount_ = 0;
    std::uint32_t sampleRate_ = 0;
    double binSpacingHz_ = 1.0;
    double windowSum_ = 0.0;
    double windowSumSq_ = 0.0;
    double enbw_ = 1.5;
    double averageAlpha_ = 1.0;
    bool averageInitialized_ = false;
    std::uint64_t sequence_ = 0;
    std::uint64_t spectraComputed_ = 0;
    std::uint32_t historyFill_ = 0;

    std::array<std::array<float, kRtaMaxFft>, kRtaFftOptionCount> windows_{};
    std::array<float, kRtaFftOptionCount> windowSums_{};
    std::array<float, kRtaFftOptionCount> windowSumSquares_{};
    std::array<std::array<double, kRtaMaxFft / 2>, 2> twiddles_{};  // cos, sin of -2πk/maxFft
    std::array<std::array<BandCandidate, kRtaMaxBands>, 5> bandCandidates_{};
    std::array<std::uint32_t, 5> bandCandidateCounts_{};
    std::array<BandSpec, kRtaMaxBands> activeBands_{};
    std::uint32_t activeBandCount_ = 0;
    bool bandsDirty_ = true;

    std::array<float, kRtaMaxFft> history_{};
    std::array<double, kRtaMaxFft> fftReal_{};
    std::array<double, kRtaMaxFft> fftImag_{};
    std::array<double, kRtaMaxBins> framePower_{};
    std::array<double, kRtaMaxBins> averagedPower_{};
    std::array<float, kRtaMaxBins> peakDb_{};
    std::array<float, kRtaMaxBands> bandPeakDb_{};
    RtaFrame publishFrame_{};
    TripleBuffer<RtaFrame> frameBuffer_{};
    std::atomic<bool> peakHoldResetRequested_{false};
};

}  // namespace spectra
