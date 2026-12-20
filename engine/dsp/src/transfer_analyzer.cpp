#include "spectra/transfer_analyzer.hpp"

#include <algorithm>
#include <cmath>

namespace spectra {
namespace {

constexpr double kTwoPi = 6.283185307179586476925286766559;
constexpr std::array<std::uint32_t, kTransferFftOptionCount> kFftSizes = {2048, 4096, 8192, 16384};
constexpr std::array<std::uint32_t, kTransferAveragingOptionCount> kAveragingMillis = {500, 2000};

int fftIndex(const std::uint32_t size) noexcept {
    for (std::size_t i = 0; i < kFftSizes.size(); ++i) {
        if (kFftSizes[i] == size) return static_cast<int>(i);
    }
    return -1;
}

int averagingIndex(const std::uint32_t millis) noexcept {
    for (std::size_t i = 0; i < kAveragingMillis.size(); ++i) {
        if (kAveragingMillis[i] == millis) return static_cast<int>(i);
    }
    return -1;
}

}  // namespace

bool isValidTransferConfig(const TransferConfig& config) noexcept {
    return fftIndex(config.fftSize) >= 0 && averagingIndex(config.averagingMillis) >= 0;
}

std::uint32_t packTransferConfig(const TransferConfig& config) noexcept {
    if (!isValidTransferConfig(config)) return kTransferInvalidConfig;
    const auto fft = static_cast<std::uint32_t>(fftIndex(config.fftSize));
    const auto averaging = static_cast<std::uint32_t>(averagingIndex(config.averagingMillis));
    return (fft & 0x3u) | ((averaging & 0x1u) << 2) | ((config.alignmentEnabled ? 1u : 0u) << 3);
}

TransferConfig unpackTransferConfig(const std::uint32_t packed) noexcept {
    TransferConfig config{};
    if (packed == kTransferInvalidConfig) return config;
    const std::uint32_t fft = packed & 0x3u;
    const std::uint32_t averaging = (packed >> 2) & 0x1u;
    if (fft >= kFftSizes.size() || averaging >= kAveragingMillis.size()) return config;
    config.fftSize = kFftSizes[fft];
    config.averagingMillis = kAveragingMillis[averaging];
    config.alignmentEnabled = ((packed >> 3) & 0x1u) != 0u;
    return config;
}

TransferAnalyzer::TransferAnalyzer() noexcept {
    for (std::uint32_t k = 0; k < kTransferMaxFft / 2; ++k) {
        const double angle = -kTwoPi * static_cast<double>(k) / static_cast<double>(kTransferMaxFft);
        twiddlesCos_[k] = std::cos(angle);
        twiddlesSin_[k] = std::sin(angle);
    }
    resetProcessingState();
    publishEmpty();
}

void TransferAnalyzer::applyConfigAndRate(const std::uint32_t packedConfig,
                                          const std::uint32_t sampleRate) noexcept {
    if (packedConfig == appliedPacked_ && sampleRate == sampleRate_) return;
    config_ = unpackTransferConfig(packedConfig);
    if (!isValidTransferConfig(config_)) config_ = TransferConfig{};
    appliedPacked_ = packedConfig;
    sampleRate_ = sampleRate;
    fftSize_ = config_.fftSize;
    hopSize_ = fftSize_ / 2;
    binCount_ = fftSize_ / 2 - 1;
    binSpacingHz_ = static_cast<double>(sampleRate_) / static_cast<double>(fftSize_);
    for (std::uint32_t i = 0; i < fftSize_; ++i) {
        window_[i] = static_cast<float>(
            0.5 * (1.0 - std::cos(kTwoPi * static_cast<double>(i) /
                                  static_cast<double>(fftSize_))));
    }
    const double hopMillis = 1000.0 * static_cast<double>(hopSize_) /
                             static_cast<double>(std::max<std::uint32_t>(1u, sampleRate_));
    averageAlpha_ = std::exp(-hopMillis / static_cast<double>(config_.averagingMillis));
    averageAlpha_ = std::clamp(averageAlpha_, 0.0, 1.0);
    resetProcessingState();
    publishEmpty();
}

void TransferAnalyzer::resetProcessingState() noexcept {
    averagesInitialized_ = false;
    alignmentCaptured_ = false;
    alignmentLagSamples_ = 0;
    measuredLagSamples_ = 0;
    delayConfidence_ = 0.0f;
    samplesSinceFrame_ = 0;
    historyWritten_ = 0;
    sequence_ = 0;
    spectraComputed_ = 0;
    resetRequested_.store(false, std::memory_order_relaxed);
    historyX_.fill(0.0f);
    historyY_.fill(0.0f);
    avgSxx_.fill(0.0);
    avgSyy_.fill(0.0);
    avgSxyRe_.fill(0.0);
    avgSxyIm_.fill(0.0);
}

void TransferAnalyzer::resetAverages() noexcept {
    averagesInitialized_ = false;
    avgSxx_.fill(0.0);
    avgSyy_.fill(0.0);
    avgSxyRe_.fill(0.0);
    avgSxyIm_.fill(0.0);
}

void TransferAnalyzer::publishEmpty() noexcept {
    publishFrame_ = TransferFrame{};
    publishFrame_.sequence = 0;
    publishFrame_.sampleRate = sampleRate_;
    publishFrame_.fftSize = fftSize_;
    publishFrame_.hopSize = hopSize_;
    publishFrame_.binCount = binCount_;
    publishFrame_.averagingMillis = config_.averagingMillis;
    publishFrame_.alignmentEnabled = config_.alignmentEnabled ? 1u : 0u;
    publishFrame_.binSpacingHz = static_cast<float>(binSpacingHz_);
    frameBuffer_.publish(publishFrame_);
}

void TransferAnalyzer::resetForStream() noexcept {
    appliedPacked_ = kTransferInvalidConfig;
    sampleRate_ = 0;
    fftSize_ = 0;
    hopSize_ = 0;
    binCount_ = 0;
    binSpacingHz_ = 0.0;
    resetProcessingState();
    publishEmpty();
}

void TransferAnalyzer::requestReset() noexcept {
    resetRequested_.store(true, std::memory_order_release);
}

bool TransferAnalyzer::loadLatest(TransferFrame& out) noexcept {
    return frameBuffer_.loadLatest(out);
}

void TransferAnalyzer::fft(std::array<double, kTransferMaxFft>& real,
                           std::array<double, kTransferMaxFft>& imag,
                           const bool inverse) noexcept {
    const std::uint32_t n = fftSize_;
    for (std::uint32_t i = 1, j = 0; i < n; ++i) {
        std::uint32_t bit = n >> 1;
        for (; (j & bit) != 0; bit >>= 1) j ^= bit;
        j ^= bit;
        if (i < j) {
            std::swap(real[i], real[j]);
            std::swap(imag[i], imag[j]);
        }
    }
    for (std::uint32_t len = 2; len <= n; len <<= 1) {
        const std::uint32_t half = len >> 1;
        const std::uint32_t step = kTransferMaxFft / len;
        for (std::uint32_t block = 0; block < n; block += len) {
            for (std::uint32_t j = 0; j < half; ++j) {
                const std::uint32_t twiddle = j * step;
                const double wr = twiddlesCos_[twiddle];
                const double wi = inverse ? -twiddlesSin_[twiddle] : twiddlesSin_[twiddle];
                const std::uint32_t a = block + j;
                const std::uint32_t b = a + half;
                const double tr = wr * real[b] - wi * imag[b];
                const double ti = wr * imag[b] + wi * real[b];
                real[b] = real[a] - tr;
                imag[b] = imag[a] - ti;
                real[a] += tr;
                imag[a] += ti;
            }
        }
    }
    if (inverse) {
        const double scale = 1.0 / static_cast<double>(n);
        for (std::uint32_t i = 0; i < n; ++i) {
            real[i] *= scale;
            imag[i] *= scale;
        }
    }
}

void TransferAnalyzer::inverseSpectrum(const std::array<double, kTransferMaxBins>& real,
                                       const std::array<double, kTransferMaxBins>& imag,
                                       const bool hasImaginary) noexcept {
    const std::uint32_t n = fftSize_;
    std::fill(ifftRe_.begin(), ifftRe_.begin() + n, 0.0);
    std::fill(ifftIm_.begin(), ifftIm_.begin() + n, 0.0);
    for (std::uint32_t k = 1; k <= binCount_; ++k) {
        const double re = real[k - 1];
        const double im = hasImaginary ? imag[k - 1] : 0.0;
        ifftRe_[k] = re;
        ifftIm_[k] = im;
        ifftRe_[n - k] = re;
        ifftIm_[n - k] = hasImaginary ? -im : 0.0;
    }
    fft(ifftRe_, ifftIm_, true);
}

void TransferAnalyzer::estimateDelay() noexcept {
    measuredLagSamples_ = 0;
    delayConfidence_ = 0.0f;
    if (!averagesInitialized_ || fftSize_ < 4u) return;
    const std::uint32_t maxLag = std::min(kMaxDelaySamples, fftSize_ / 4u);

    inverseSpectrum(avgSxyRe_, avgSxyIm_, true);
    double peakPower = -1.0;
    std::int32_t peakLag = 0;
    for (std::int32_t lag = -static_cast<std::int32_t>(maxLag);
         lag <= static_cast<std::int32_t>(maxLag); ++lag) {
        const std::uint32_t index =
            lag >= 0 ? static_cast<std::uint32_t>(lag)
                     : fftSize_ - static_cast<std::uint32_t>(-lag);
        const double re = ifftRe_[index];
        const double im = ifftIm_[index];
        const double power = re * re + im * im;
        if (power > peakPower) {
            peakPower = power;
            peakLag = lag;
        }
    }

    const std::array<double, kTransferMaxBins> zeroImag{};
    inverseSpectrum(avgSxx_, zeroImag, false);
    const double autoX = ifftRe_[0];
    inverseSpectrum(avgSyy_, zeroImag, false);
    const double autoY = ifftRe_[0];
    const double denominator = std::sqrt(std::max(0.0, autoX) * std::max(0.0, autoY));
    const double confidence =
        denominator > 1.0e-20 ? std::sqrt(std::max(0.0, peakPower)) / denominator : 0.0;
    measuredLagSamples_ = peakLag;
    delayConfidence_ = static_cast<float>(std::clamp(confidence, 0.0, 1.0));
}

void TransferAnalyzer::processFrame(const bool allowAlignmentCapture) noexcept {
    const std::uint32_t n = fftSize_;
    if (n == 0 || binCount_ == 0) return;
    const std::int32_t maxLag = static_cast<std::int32_t>(
        std::min(kMaxDelaySamples, fftSize_ / 4u));
    const std::int32_t appliedLag = config_.alignmentEnabled
                                        ? std::clamp(alignmentLagSamples_, -maxLag, maxLag)
                                        : 0;
    const std::int32_t xAgeOffset = std::max(appliedLag, 0);
    const std::int32_t yAgeOffset = std::max(-appliedLag, 0);
    if (historyWritten_ < static_cast<std::uint64_t>(fftSize_) +
                                static_cast<std::uint64_t>(std::max(xAgeOffset, yAgeOffset))) {
        return;
    }

    std::fill(fftXi_.begin(), fftXi_.begin() + n, 0.0);
    std::fill(fftYi_.begin(), fftYi_.begin() + n, 0.0);
    for (std::uint32_t i = 0; i < n; ++i) {
        const std::int64_t ageX = static_cast<std::int64_t>(n - 1 - i) + xAgeOffset;
        const std::int64_t ageY = static_cast<std::int64_t>(n - 1 - i) + yAgeOffset;
        if (ageX < 0 || ageY < 0 || static_cast<std::uint64_t>(ageX) >= historyWritten_ ||
            static_cast<std::uint64_t>(ageY) >= historyWritten_) {
            return;
        }
        const std::size_t indexX = static_cast<std::size_t>(
            (historyWritten_ - 1u - static_cast<std::uint64_t>(ageX)) % kHistoryCapacity);
        const std::size_t indexY = static_cast<std::size_t>(
            (historyWritten_ - 1u - static_cast<std::uint64_t>(ageY)) % kHistoryCapacity);
        const double window = static_cast<double>(window_[i]);
        fftXr_[i] = static_cast<double>(historyX_[indexX]) * window;
        fftYr_[i] = static_cast<double>(historyY_[indexY]) * window;
    }
    fft(fftXr_, fftXi_, false);
    fft(fftYr_, fftYi_, false);

    const double freshWeight = averagesInitialized_ ? (1.0 - averageAlpha_) : 1.0;
    const double retainedWeight = averagesInitialized_ ? averageAlpha_ : 0.0;
    for (std::uint32_t k = 1; k <= binCount_; ++k) {
        const std::uint32_t index = k - 1;
        const double xr = fftXr_[k];
        const double xi = fftXi_[k];
        const double yr = fftYr_[k];
        const double yi = fftYi_[k];
        const double freshXx = xr * xr + xi * xi;
        const double freshYy = yr * yr + yi * yi;
        const double freshSxyRe = xr * yr + xi * yi;       // conj(X) * Y
        const double freshSxyIm = xr * yi - xi * yr;
        avgSxx_[index] = retainedWeight * avgSxx_[index] + freshWeight * freshXx;
        avgSyy_[index] = retainedWeight * avgSyy_[index] + freshWeight * freshYy;
        avgSxyRe_[index] = retainedWeight * avgSxyRe_[index] + freshWeight * freshSxyRe;
        avgSxyIm_[index] = retainedWeight * avgSxyIm_[index] + freshWeight * freshSxyIm;
    }
    averagesInitialized_ = true;
    estimateDelay();

    if (config_.alignmentEnabled && !alignmentCaptured_ && allowAlignmentCapture) {
        alignmentLagSamples_ = std::clamp(measuredLagSamples_, -maxLag, maxLag);
        alignmentCaptured_ = true;
        resetAverages();
        processFrame(false);
        return;
    }

    TransferFrame frame{};
    frame.sequence = ++sequence_;
    frame.sampleRate = sampleRate_;
    frame.fftSize = fftSize_;
    frame.hopSize = hopSize_;
    frame.binCount = binCount_;
    frame.averagingMillis = config_.averagingMillis;
    frame.channelCount = 2;
    frame.alignmentEnabled = config_.alignmentEnabled ? 1u : 0u;
    frame.spectraComputed = ++spectraComputed_;
    frame.binSpacingHz = static_cast<float>(binSpacingHz_);
    frame.estimatedDelaySamples =
        config_.alignmentEnabled && alignmentCaptured_ ? alignmentLagSamples_ : measuredLagSamples_;
    frame.estimatedDelayMs = static_cast<float>(
        static_cast<double>(frame.estimatedDelaySamples) * 1000.0 /
        static_cast<double>(std::max<std::uint32_t>(1u, sampleRate_)));
    frame.delayConfidence = delayConfidence_;
    for (std::uint32_t k = 1; k <= binCount_; ++k) {
        const std::uint32_t index = k - 1;
        const double sxx = avgSxx_[index];
        const double syy = avgSyy_[index];
        const double sxyRe = avgSxyRe_[index];
        const double sxyIm = avgSxyIm_[index];
        const double sxyPower = sxyRe * sxyRe + sxyIm * sxyIm;
        const bool valid = std::isfinite(sxx) && std::isfinite(syy) &&
                           std::isfinite(sxyPower) && sxx > 1.0e-20 && syy > 1.0e-20;
        if (!valid) {
            frame.magnitudeDb[index] = kTransferFloorDb;
            frame.phaseDeg[index] = 0.0f;
            frame.coherence[index] = 0.0f;
            continue;
        }
        const double h1 = std::sqrt(sxyPower) / sxx;
        const double magnitudeDb = 20.0 * std::log10(std::max(h1, 1.0e-6));
        frame.magnitudeDb[index] = static_cast<float>(std::clamp(magnitudeDb, -120.0, 120.0));
        frame.phaseDeg[index] = static_cast<float>(
            std::atan2(sxyIm, sxyRe) * 180.0 / 3.14159265358979323846);
        frame.coherence[index] = static_cast<float>(
            std::clamp(sxyPower / (sxx * syy), 0.0, 1.0));
    }
    publishFrame_ = frame;
    frameBuffer_.publish(publishFrame_);
}

void TransferAnalyzer::process(const float* interleavedSamples,
                               const std::uint32_t frames,
                               const std::uint32_t channels,
                               const std::uint32_t sampleRate,
                               const std::uint32_t packedConfig) noexcept {
    if (interleavedSamples == nullptr || frames == 0 || channels < 2 || sampleRate < 4000 ||
        packedConfig == kTransferInvalidConfig) {
        return;
    }
    applyConfigAndRate(packedConfig, sampleRate);
    if (resetRequested_.exchange(false, std::memory_order_acq_rel)) {
        alignmentLagSamples_ = 0;
        alignmentCaptured_ = false;
        measuredLagSamples_ = 0;
        delayConfidence_ = 0.0f;
        historyWritten_ = 0;
        samplesSinceFrame_ = 0;
        resetAverages();
        sequence_ = 0;
        spectraComputed_ = 0;
        publishEmpty();
    }
    for (std::uint32_t i = 0; i < frames; ++i) {
        const std::size_t inputIndex = static_cast<std::size_t>(i) * channels;
        const float x = interleavedSamples[inputIndex];
        const float y = interleavedSamples[inputIndex + 1];
        const std::size_t historyIndex = historyWritten_ % kHistoryCapacity;
        historyX_[historyIndex] = std::isfinite(x) ? x : 0.0f;
        historyY_[historyIndex] = std::isfinite(y) ? y : 0.0f;
        ++historyWritten_;
    }
    samplesSinceFrame_ += frames;
    if (hopSize_ == 0) return;
    const std::uint32_t maxLag = std::min(kMaxDelaySamples, fftSize_ / 4u);
    while (samplesSinceFrame_ >= hopSize_ &&
           historyWritten_ >= static_cast<std::uint64_t>(fftSize_) + maxLag) {
        processFrame(true);
        samplesSinceFrame_ -= hopSize_;
    }
}

float TransferAnalyzer::historyAge(const std::uint32_t age) const noexcept {
    if (age >= historyWritten_ || age >= kHistoryCapacity) return 0.0f;
    return historyX_[(historyWritten_ - 1u - age) % kHistoryCapacity];
}

}  // namespace spectra
