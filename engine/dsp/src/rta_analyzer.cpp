#include "spectra/rta_analyzer.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace spectra {
namespace {

constexpr double kTwoPi = 6.283185307179586476925286766559;
constexpr double kMinPower = 1.0e-12;  // -120 dBFS as mean-square power
constexpr double kMinBandHz = 20.0;
constexpr double kMaxBandHz = 20000.0;
constexpr double kBandCandidateMinCentreHz = 16.0;
constexpr double kBandCandidateMaxCentreHz = 24000.0;
constexpr std::array<std::uint32_t, kRtaFftOptionCount> kFftSizes = {2048, 4096, 8192, 16384};
constexpr std::array<std::uint32_t, 5> kBandFractions = {1, 3, 6, 12, 24};
constexpr std::array<std::uint32_t, 3> kAveragingMillis = {0, 500, 2000};

constexpr double kAWeightF1 = 20.598997;
constexpr double kAWeightF2 = 107.65265;
constexpr double kAWeightF3 = 737.86223;
constexpr double kAWeightF4 = 12194.217;
constexpr double kAWeightF1Sq = kAWeightF1 * kAWeightF1;
constexpr double kAWeightF2Sq = kAWeightF2 * kAWeightF2;
constexpr double kAWeightF3Sq = kAWeightF3 * kAWeightF3;
constexpr double kAWeightF4Sq = kAWeightF4 * kAWeightF4;
// IEC 61672 reference normalization terms: 2.00 dB for A and 0.06 dB for C.
constexpr double kAWeightNormalizationSquared = 1.5848931924611136;  // 10^(2.00/10)
constexpr double kCWeightNormalizationSquared = 1.013911386153495;   // 10^(0.06/10)

int indexOfFft(const std::uint32_t size) noexcept {
    for (std::size_t i = 0; i < kFftSizes.size(); ++i) {
        if (kFftSizes[i] == size) return static_cast<int>(i);
    }
    return -1;
}

int indexOfBandFraction(const std::uint32_t fraction) noexcept {
    for (std::size_t i = 0; i < kBandFractions.size(); ++i) {
        if (kBandFractions[i] == fraction) return static_cast<int>(i);
    }
    return -1;
}

int indexOfAveraging(const std::uint32_t millis) noexcept {
    for (std::size_t i = 0; i < kAveragingMillis.size(); ++i) {
        if (kAveragingMillis[i] == millis) return static_cast<int>(i);
    }
    return -1;
}

float powerToFloorClampedDb(const double power) noexcept {
    if (!(power > kMinPower)) return kRtaFloorDb;
    const double db = 10.0 * std::log10(power);
    return static_cast<float>(std::max(db, static_cast<double>(kRtaFloorDb)));
}

}  // namespace

bool isValidRtaConfig(const RtaConfig& config) noexcept {
    if (indexOfFft(config.fftSize) < 0) return false;
    if (indexOfBandFraction(config.bandFraction) < 0) return false;
    if (indexOfAveraging(config.averagingMillis) < 0) return false;
    const std::uint32_t weighting = static_cast<std::uint32_t>(config.weighting);
    return weighting <= static_cast<std::uint32_t>(RtaWeighting::C);
}

std::uint32_t packRtaConfig(const RtaConfig& config) noexcept {
    if (!isValidRtaConfig(config)) return kRtaInvalidConfig;
    const auto fft = static_cast<std::uint32_t>(indexOfFft(config.fftSize));
    const auto band = static_cast<std::uint32_t>(indexOfBandFraction(config.bandFraction));
    const auto averaging = static_cast<std::uint32_t>(indexOfAveraging(config.averagingMillis));
    const auto weighting = static_cast<std::uint32_t>(config.weighting);
    return (fft & 0x3u) | ((band & 0x7u) << 2) | ((averaging & 0x3u) << 5) |
           ((weighting & 0x3u) << 7) | ((config.peakHold ? 1u : 0u) << 9);
}

RtaConfig unpackRtaConfig(const std::uint32_t packed) noexcept {
    RtaConfig config{};
    if (packed == kRtaInvalidConfig) return config;
    const std::uint32_t fft = packed & 0x3u;
    const std::uint32_t band = (packed >> 2) & 0x7u;
    const std::uint32_t averaging = (packed >> 5) & 0x3u;
    const std::uint32_t weighting = (packed >> 7) & 0x3u;
    if (fft >= kFftSizes.size() || band >= kBandFractions.size() ||
        averaging >= kAveragingMillis.size() || weighting > static_cast<std::uint32_t>(RtaWeighting::C)) {
        return config;
    }
    config.fftSize = kFftSizes[fft];
    config.bandFraction = kBandFractions[band];
    config.averagingMillis = kAveragingMillis[averaging];
    config.weighting = static_cast<RtaWeighting>(weighting);
    config.peakHold = ((packed >> 9) & 0x1u) != 0u;
    return config;
}

double RtaAnalyzer::bandLowerEdge(const double centreHz, const std::uint32_t fraction) noexcept {
    if (!(centreHz > 0.0) || fraction == 0) return centreHz;
    return centreHz * std::pow(2.0, -1.0 / (2.0 * static_cast<double>(fraction)));
}

double RtaAnalyzer::bandUpperEdge(const double centreHz, const std::uint32_t fraction) noexcept {
    if (!(centreHz > 0.0) || fraction == 0) return centreHz;
    return centreHz * std::pow(2.0, 1.0 / (2.0 * static_cast<double>(fraction)));
}

RtaAnalyzer::RtaAnalyzer() noexcept {
    // Periodic Hann windows for each supported FFT size (constructed on the control thread).
    for (std::size_t option = 0; option < kFftSizes.size(); ++option) {
        const std::uint32_t n = kFftSizes[option];
        double sum = 0.0;
        double sumSquares = 0.0;
        for (std::uint32_t i = 0; i < n; ++i) {
            const float w = static_cast<float>(
                0.5 * (1.0 - std::cos(kTwoPi * static_cast<double>(i) / static_cast<double>(n))));
            windows_[option][i] = w;
            sum += static_cast<double>(w);
            sumSquares += static_cast<double>(w) * static_cast<double>(w);
        }
        windowSums_[option] = static_cast<float>(sum);
        windowSumSquares_[option] = static_cast<float>(sumSquares);
    }

    // One shared twiddle table for every FFT size (all are power-of-two divisors of the max).
    for (std::uint32_t k = 0; k < kRtaMaxFft / 2; ++k) {
        const double angle = -kTwoPi * static_cast<double>(k) / static_cast<double>(kRtaMaxFft);
        twiddles_[0][k] = std::cos(angle);
        twiddles_[1][k] = std::sin(angle);
    }

    // Fractional-octave candidate bands. Runtime filtering removes bands below 20 Hz, above the
    // measured range/Nyquist, and bands narrower than one FFT bin.
    for (std::size_t fIndex = 0; fIndex < kBandFractions.size(); ++fIndex) {
        const std::uint32_t fraction = kBandFractions[fIndex];
        const int kMin = static_cast<int>(
            std::ceil(std::log2(kBandCandidateMinCentreHz / 1000.0) *
                      static_cast<double>(fraction)));
        auto count = static_cast<std::uint32_t>(0);
        for (int k = kMin; k < 400; ++k) {
            const double centre =
                1000.0 * std::pow(2.0, static_cast<double>(k) / static_cast<double>(fraction));
            if (centre > kBandCandidateMaxCentreHz) break;
            if (centre < kBandCandidateMinCentreHz) continue;
            if (count >= kRtaMaxBands) break;
            BandCandidate& candidate = bandCandidates_[fIndex][count++];
            candidate.centreHz = centre;
            candidate.lowerHz = bandLowerEdge(centre, fraction);
            candidate.upperHz = bandUpperEdge(centre, fraction);
        }
        bandCandidateCounts_[fIndex] = count;
    }
    resetProcessingState();
}

void RtaAnalyzer::resetProcessingState() noexcept {
    historyFill_ = 0;
    averageInitialized_ = false;
    sequence_ = 0;
    spectraComputed_ = 0;
    peakHoldResetRequested_.store(false, std::memory_order_relaxed);
    peakDb_.fill(kRtaFloorDb);
    bandPeakDb_.fill(kRtaFloorDb);
}

void RtaAnalyzer::clearPeaks() noexcept {
    peakDb_.fill(kRtaFloorDb);
    bandPeakDb_.fill(kRtaFloorDb);
}

void RtaAnalyzer::requestPeakHoldReset() noexcept {
    peakHoldResetRequested_.store(true, std::memory_order_release);
}

void RtaAnalyzer::publishEmpty() noexcept {
    publishFrame_ = RtaFrame{};
    publishFrame_.sequence = 0;
    publishFrame_.sampleRate = sampleRate_;
    publishFrame_.fftSize = fftSize_;
    publishFrame_.hopSize = hopSize_;
    publishFrame_.binCount = binCount_;
    publishFrame_.bandCount = activeBandCount_;
    publishFrame_.bandFraction = config_.bandFraction;
    publishFrame_.averagingMillis = config_.averagingMillis;
    publishFrame_.weighting = static_cast<std::uint32_t>(config_.weighting);
    publishFrame_.peakHoldEnabled = config_.peakHold ? 1u : 0u;
    publishFrame_.binSpacingHz = static_cast<float>(binSpacingHz_);
    publishFrame_.enbw = static_cast<float>(enbw_);
    publishFrame_.spectraComputed = 0;
    frameBuffer_.publish(publishFrame_);
}

void RtaAnalyzer::resetForStream() noexcept {
    sampleRate_ = 0;
    activeBandCount_ = 0;
    bandsDirty_ = true;
    resetProcessingState();
    publishEmpty();
}

void RtaAnalyzer::rebuildActiveBands() noexcept {
    activeBandCount_ = 0;
    if (sampleRate_ < 2u || fftSize_ < 2u) return;
    const double nyquist = static_cast<double>(sampleRate_) / 2.0;
    const double upperLimit = nyquist * 0.98;
    const double binWidth = binSpacingHz_;
    const std::size_t fIndex = static_cast<std::size_t>(indexOfBandFraction(config_.bandFraction));
    if (fIndex >= kBandFractions.size()) return;
    const std::uint32_t count = bandCandidateCounts_[fIndex];
    const std::uint32_t lastBinLimit = binCount_;

    for (std::uint32_t index = 0; index < count; ++index) {
        const BandCandidate& candidate = bandCandidates_[fIndex][index];
        if (candidate.lowerHz < kMinBandHz - 1.0e-9) continue;
        // Centre frequencies above the 20 kHz display ceiling are not part of the RTA set. A
        // standard high band (e.g. 16 kHz 1/1 or 20 kHz 1/3) may extend above 20 kHz; it is kept
        // while its whole width fits below the anti-alias ceiling. The graph clips at 20 kHz.
        if (candidate.centreHz > kMaxBandHz + 1.0e-9) continue;
        if (candidate.upperHz > upperLimit + 1.0e-9) continue;
        // Do not claim resolution finer than the FFT can provide.
        if (candidate.upperHz - candidate.lowerHz + 1.0e-9 < binWidth) continue;
        if (activeBandCount_ >= kRtaMaxBands) break;

        const double firstExact = candidate.lowerHz / binWidth - 0.5;
        const double lastExact = candidate.upperHz / binWidth + 0.5;
        std::int32_t firstK = static_cast<std::int32_t>(std::floor(firstExact)) + 1;
        std::int32_t lastK = static_cast<std::int32_t>(std::ceil(lastExact)) - 1;
        firstK = std::max<std::int32_t>(1, firstK);
        lastK = std::min<std::int32_t>(static_cast<std::int32_t>(lastBinLimit), lastK);
        if (firstK > lastK) continue;

        BandSpec& band = activeBands_[activeBandCount_++];
        band.centreHz = candidate.centreHz;
        band.lowerHz = candidate.lowerHz;
        band.upperHz = candidate.upperHz;
        band.firstBin = static_cast<std::uint32_t>(firstK);
        band.lastBin = static_cast<std::uint32_t>(lastK);
    }
}

double RtaAnalyzer::weightingGainSquared(const std::uint32_t bin,
                                         const double binSpacing) const noexcept {
    if (config_.weighting == RtaWeighting::Z) return 1.0;
    const double f = static_cast<double>(bin) * binSpacing;
    if (!(f > 0.0)) return 1.0;
    const double f2 = f * f;
    const double q1 = f2 + kAWeightF1Sq;
    const double q4 = f2 + kAWeightF4Sq;
    if (config_.weighting == RtaWeighting::C) {
        const double response = (kAWeightF4Sq * f2) / (q1 * q4);
        return response * response * kCWeightNormalizationSquared;
    }
    const double q2 = f2 + kAWeightF2Sq;
    const double q3 = f2 + kAWeightF3Sq;
    const double response = (kAWeightF4Sq * f2 * f2) / (q1 * std::sqrt(q2 * q3) * q4);
    return response * response * kAWeightNormalizationSquared;
}

void RtaAnalyzer::runFft() noexcept {
    const std::uint32_t n = fftSize_;
    for (std::uint32_t i = 1, j = 0; i < n; ++i) {
        std::uint32_t bit = n >> 1;
        for (; (j & bit) != 0; bit >>= 1) j ^= bit;
        j ^= bit;
        if (i < j) {
            std::swap(fftReal_[i], fftReal_[j]);
            std::swap(fftImag_[i], fftImag_[j]);
        }
    }

    for (std::uint32_t len = 2; len <= n; len <<= 1) {
        const std::uint32_t half = len >> 1;
        const std::uint32_t step = kRtaMaxFft / len;
        for (std::uint32_t block = 0; block < n; block += len) {
            for (std::uint32_t j = 0; j < half; ++j) {
                const std::uint32_t twiddleIndex = j * step;
                const double wr = twiddles_[0][twiddleIndex];
                const double wi = twiddles_[1][twiddleIndex];
                const std::uint32_t a = block + j;
                const std::uint32_t b = a + half;
                const double vr = fftReal_[b] * wr - fftImag_[b] * wi;
                const double vi = fftReal_[b] * wi + fftImag_[b] * wr;
                const double ur = fftReal_[a];
                const double ui = fftImag_[a];
                fftReal_[a] = ur + vr;
                fftImag_[a] = ui + vi;
                fftReal_[b] = ur - vr;
                fftImag_[b] = ui - vi;
            }
        }
    }
}

void RtaAnalyzer::processFrame() noexcept {
    const auto& window = windows_[static_cast<std::size_t>(fftIndex_)];
    for (std::uint32_t i = 0; i < fftSize_; ++i) {
        fftReal_[i] = static_cast<double>(history_[i]) * static_cast<double>(window[i]);
        fftImag_[i] = 0.0;
    }
    runFft();

    const double normalization =
        2.0 / (static_cast<double>(fftSize_) * static_cast<double>(windowSumSquares_[fftIndex_]));
    const std::uint32_t bins = binCount_;
    for (std::uint32_t k = 1; k <= bins; ++k) {
        const std::uint32_t index = k - 1;
        const double magnitudeSq =
            fftReal_[k] * fftReal_[k] + fftImag_[k] * fftImag_[k];
        framePower_[index] =
            magnitudeSq * normalization * weightingGainSquared(k, binSpacingHz_);
    }

    if (!averageInitialized_ || averageAlpha_ >= 0.999999) {
        for (std::uint32_t index = 0; index < bins; ++index) {
            averagedPower_[index] = framePower_[index];
        }
    } else {
        for (std::uint32_t index = 0; index < bins; ++index) {
            averagedPower_[index] += averageAlpha_ * (framePower_[index] - averagedPower_[index]);
        }
    }
    averageInitialized_ = true;

    const double hopDuration =
        static_cast<double>(hopSize_) / static_cast<double>(sampleRate_);
    const float decay =
        static_cast<float>(static_cast<double>(kRtaPeakHoldDecayDbPerSecond) * hopDuration);
    const double displayEnbw = enbw_;
    const bool peakHold = config_.peakHold;

    for (std::uint32_t index = 0; index < bins; ++index) {
        const float level = powerToFloorClampedDb(averagedPower_[index] * displayEnbw);
        publishFrame_.spectrumDb[index] = level;
        if (peakHold) {
            const float decayed = peakDb_[index] - decay;
            peakDb_[index] = std::max(level, decayed);
        } else {
            peakDb_[index] = level;
        }
        publishFrame_.peakHoldDb[index] = peakDb_[index];
    }

    for (std::uint32_t bandIndex = 0; bandIndex < activeBandCount_; ++bandIndex) {
        const BandSpec& band = activeBands_[bandIndex];
        double bandPower = 0.0;
        for (std::uint32_t k = band.firstBin; k <= band.lastBin; ++k) {
            const double cellLower =
                (static_cast<double>(k) - 0.5) * binSpacingHz_;
            const double cellUpper =
                (static_cast<double>(k) + 0.5) * binSpacingHz_;
            const double overlapLower = std::max(band.lowerHz, cellLower);
            const double overlapUpper = std::min(band.upperHz, cellUpper);
            const double width = overlapUpper - overlapLower;
            if (width <= 0.0) continue;
            bandPower += averagedPower_[k - 1] * (width / binSpacingHz_);
        }
        const float level = powerToFloorClampedDb(bandPower);
        publishFrame_.bandDb[bandIndex] = level;
        publishFrame_.bandCentreHz[bandIndex] = static_cast<float>(band.centreHz);
        if (peakHold) {
            const float decayed = bandPeakDb_[bandIndex] - decay;
            bandPeakDb_[bandIndex] = std::max(level, decayed);
        } else {
            bandPeakDb_[bandIndex] = level;
        }
        publishFrame_.bandPeakDb[bandIndex] = bandPeakDb_[bandIndex];
    }

    publishFrame_.sequence = ++sequence_;
    publishFrame_.sampleRate = sampleRate_;
    publishFrame_.fftSize = fftSize_;
    publishFrame_.hopSize = hopSize_;
    publishFrame_.binCount = bins;
    publishFrame_.bandCount = activeBandCount_;
    publishFrame_.bandFraction = config_.bandFraction;
    publishFrame_.averagingMillis = config_.averagingMillis;
    publishFrame_.weighting = static_cast<std::uint32_t>(config_.weighting);
    publishFrame_.peakHoldEnabled = peakHold ? 1u : 0u;
    publishFrame_.binSpacingHz = static_cast<float>(binSpacingHz_);
    publishFrame_.enbw = static_cast<float>(enbw_);
    publishFrame_.spectraComputed = ++spectraComputed_;
    frameBuffer_.publish(publishFrame_);
}

void RtaAnalyzer::applyConfigAndRate(const std::uint32_t packedConfig,
                                     const std::uint32_t sampleRate) noexcept {
    std::uint32_t effectivePacked = packedConfig;
    if (effectivePacked == kRtaInvalidConfig) effectivePacked = packRtaConfig(RtaConfig{});
    const RtaConfig config = unpackRtaConfig(effectivePacked);

    config_ = config;
    appliedPacked_ = effectivePacked;
    sampleRate_ = sampleRate;
    fftIndex_ = static_cast<std::uint32_t>(indexOfFft(config.fftSize));
    fftSize_ = kFftSizes[fftIndex_];
    hopSize_ = fftSize_ / 2;
    binCount_ = fftSize_ / 2 - 1;
    binSpacingHz_ = static_cast<double>(sampleRate_) / static_cast<double>(fftSize_);
    windowSum_ = static_cast<double>(windowSums_[fftIndex_]);
    windowSumSq_ = static_cast<double>(windowSumSquares_[fftIndex_]);
    enbw_ = static_cast<double>(fftSize_) * windowSumSq_ / (windowSum_ * windowSum_);

    const double hopDuration =
        static_cast<double>(hopSize_) / static_cast<double>(sampleRate_);
    if (config_.averagingMillis == 0) {
        averageAlpha_ = 1.0;
    } else {
        const double tau = static_cast<double>(config_.averagingMillis) / 1000.0;
        averageAlpha_ = 1.0 - std::exp(-hopDuration / tau);
    }

    resetProcessingState();
    rebuildActiveBands();
    publishEmpty();
}

void RtaAnalyzer::process(const float* interleavedSamples,
                          const std::uint32_t frames,
                          const std::uint32_t channels,
                          const std::uint32_t sampleRate,
                          const std::uint32_t packedConfig) noexcept {
    if (interleavedSamples == nullptr || frames == 0 || channels == 0 || sampleRate < 4000) {
        return;
    }
    const std::uint32_t effectivePacked =
        packedConfig == kRtaInvalidConfig ? packRtaConfig(RtaConfig{}) : packedConfig;
    const bool configChanged = (effectivePacked != appliedPacked_) || (sampleRate_ != sampleRate);
    if (configChanged) {
        applyConfigAndRate(effectivePacked, sampleRate);
    }

    const bool resetPeaks = peakHoldResetRequested_.exchange(false, std::memory_order_acq_rel);
    if (resetPeaks) clearPeaks();

    for (std::uint32_t i = 0; i < frames; ++i) {
        const float raw = interleavedSamples[static_cast<std::size_t>(i) * channels];
        history_[historyFill_++] = std::isfinite(raw) ? raw : 0.0f;
        if (historyFill_ == fftSize_) {
            processFrame();
            const std::uint32_t hop = hopSize_;
            std::memmove(history_.data(), history_.data() + hop,
                         static_cast<std::size_t>(hop) * sizeof(float));
            historyFill_ = hop;
        }
    }
}

bool RtaAnalyzer::loadLatest(RtaFrame& out) noexcept {
    return frameBuffer_.loadLatest(out);
}

}  // namespace spectra
