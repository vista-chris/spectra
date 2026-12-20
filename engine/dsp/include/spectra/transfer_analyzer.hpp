#pragma once

#include <array>
#include <atomic>
#include <cstdint>

#include "spectra/triple_buffer.hpp"

namespace spectra {

/** FFT sizes offered by the Phase 5 transfer-function analyzer. */
constexpr std::uint32_t kTransferMinFft = 2048;
constexpr std::uint32_t kTransferMaxFft = 16384;
constexpr std::uint32_t kTransferMaxBins = kTransferMaxFft / 2 - 1;
constexpr std::uint32_t kTransferFftOptionCount = 4;
constexpr std::uint32_t kTransferAveragingOptionCount = 2;
constexpr std::uint32_t kTransferInvalidConfig = 0xFFFFFFFFu;
constexpr float kTransferFloorDb = -120.0f;

struct TransferConfig {
    /** 2048, 4096, 8192 or 16384. */
    std::uint32_t fftSize = 8192;
    /** Exponential cross-spectrum averaging time constant: 500 ms or 2000 ms. */
    std::uint32_t averagingMillis = 500;
    /** When enabled, the reference window is shifted by the measured integer delay. */
    bool alignmentEnabled = false;
};

bool isValidTransferConfig(const TransferConfig& config) noexcept;
std::uint32_t packTransferConfig(const TransferConfig& config) noexcept;
TransferConfig unpackTransferConfig(std::uint32_t packed) noexcept;

/**
 * One immutable dual-channel transfer-function snapshot. This is deliberately a separate contract
 * from RtaFrame: it needs two independently captured channels, a cross spectrum, coherence and a
 * delay estimate. Never merge it with the single-channel RTA frame.
 *
 * H1 = Sxy / Sxx where Sxy = average(conj(X) * Y) and X/Y are the windowed reference/measurement
 * FFTs. magnitudeDb is 20 log10(|H1|), phaseDeg is the wrapped angle of H1 in [-180, 180], and
 * coherence is |Sxy|^2 / (Sxx * Syy) in [0, 1]. No acoustic calibration is implied.
 */
struct TransferFrame {
    std::uint64_t sequence = 0;
    std::uint32_t sampleRate = 0;
    std::uint32_t fftSize = 0;
    std::uint32_t hopSize = 0;
    std::uint32_t binCount = 0;
    std::uint32_t averagingMillis = 0;
    std::uint32_t channelCount = 0;
    std::uint32_t alignmentEnabled = 0;
    std::uint64_t spectraComputed = 0;
    float binSpacingHz = 0.0f;
    std::int32_t estimatedDelaySamples = 0;
    float estimatedDelayMs = 0.0f;
    float delayConfidence = 0.0f;
    std::array<float, kTransferMaxBins> magnitudeDb{};
    std::array<float, kTransferMaxBins> phaseDeg{};
    std::array<float, kTransferMaxBins> coherence{};
};

/**
 * Dual-channel H1 transfer-function analyzer.
 *
 * Audio-thread contract:
 *  - process() expects interleaved stereo float input: channel 0 = reference, channel 1 = DUT.
 *    It never allocates, locks, logs or calls JNI. Larger channel counts use the first two.
 *  - loadLatest()/resetForStream() are control/reader operations; resetForStream() is called only
 *    while no audio callback can run. requestReset() is thread-safe and consumed by the audio
 *    thread on its next block.
 *  - averaged cross/auto spectra use exponential smoothing over 50%-overlap Hann blocks.
 *  - delay is the cross-correlation peak over +/- fftSize/4 samples. Optional alignment shifts the
 *    reference window by the captured integer delay; every displayed phase then refers to that
 *    aligned pair. Without two channels the frame is empty (sequence 0), never fabricated.
 */
class TransferAnalyzer {
public:
    TransferAnalyzer() noexcept;
    TransferAnalyzer(const TransferAnalyzer&) = delete;
    TransferAnalyzer& operator=(const TransferAnalyzer&) = delete;

    void process(const float* interleavedSamples,
                 std::uint32_t frames,
                 std::uint32_t channels,
                 std::uint32_t sampleRate,
                 std::uint32_t packedConfig) noexcept;

    bool loadLatest(TransferFrame& out) noexcept;

    /** Thread-safe request to clear averaged spectra and re-estimate alignment. */
    void requestReset() noexcept;

    /** Must only be called while no audio callback can run. Publishes an empty frame. */
    void resetForStream() noexcept;

private:
    static constexpr std::uint32_t kHistoryCapacity = kTransferMaxFft * 2;
    static constexpr std::uint32_t kMaxDelaySamples = kTransferMaxFft / 4;

    void applyConfigAndRate(std::uint32_t packedConfig, std::uint32_t sampleRate) noexcept;
    void resetProcessingState() noexcept;
    void resetAverages() noexcept;
    void publishEmpty() noexcept;
    void processFrame(bool allowAlignmentCapture) noexcept;
    void estimateDelay() noexcept;
    void inverseSpectrum(const std::array<double, kTransferMaxBins>& real,
                         const std::array<double, kTransferMaxBins>& imag,
                         bool hasImaginary) noexcept;
    void fft(std::array<double, kTransferMaxFft>& real,
             std::array<double, kTransferMaxFft>& imag,
             bool inverse) noexcept;
    float historyAge(std::uint32_t age) const noexcept;

    TransferConfig config_{};
    std::uint32_t appliedPacked_ = kTransferInvalidConfig;
    std::uint32_t fftSize_ = 0;
    std::uint32_t hopSize_ = 0;
    std::uint32_t binCount_ = 0;
    std::uint32_t sampleRate_ = 0;
    double binSpacingHz_ = 1.0;
    double averageAlpha_ = 1.0;
    bool averagesInitialized_ = false;
    bool alignmentCaptured_ = false;
    std::int32_t alignmentLagSamples_ = 0;
    std::int32_t measuredLagSamples_ = 0;
    float delayConfidence_ = 0.0f;
    std::uint32_t samplesSinceFrame_ = 0;
    std::uint64_t historyWritten_ = 0;
    std::uint64_t sequence_ = 0;
    std::uint64_t spectraComputed_ = 0;

    std::array<double, kTransferMaxFft / 2> twiddlesCos_{};
    std::array<double, kTransferMaxFft / 2> twiddlesSin_{};
    std::array<float, kTransferMaxFft> window_{};
    std::array<float, kHistoryCapacity> historyX_{};
    std::array<float, kHistoryCapacity> historyY_{};
    std::array<double, kTransferMaxFft> fftXr_{};
    std::array<double, kTransferMaxFft> fftXi_{};
    std::array<double, kTransferMaxFft> fftYr_{};
    std::array<double, kTransferMaxFft> fftYi_{};
    std::array<double, kTransferMaxFft> ifftRe_{};
    std::array<double, kTransferMaxFft> ifftIm_{};
    std::array<double, kTransferMaxBins> avgSxx_{};
    std::array<double, kTransferMaxBins> avgSyy_{};
    std::array<double, kTransferMaxBins> avgSxyRe_{};
    std::array<double, kTransferMaxBins> avgSxyIm_{};
    TransferFrame publishFrame_{};
    TripleBuffer<TransferFrame> frameBuffer_{};
    std::atomic<bool> resetRequested_{false};
};

}  // namespace spectra
