#include <algorithm>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <memory>
#include <string>
#include <vector>

#include "spectra/transfer_analyzer.hpp"

namespace {

int g_failures = 0;

void reportFailure(const char* expression, const char* file, int line, const std::string& detail) {
    ++g_failures;
    std::cerr << "FAIL " << file << ":" << line << "  " << expression;
    if (!detail.empty()) std::cerr << "  [" << detail << "]";
    std::cerr << "\n";
}

#define CHECK(expression)                                                      \
    do {                                                                       \
        if (!(expression)) reportFailure(#expression, __FILE__, __LINE__, {}); \
    } while (false)

#define CHECK_NEAR(actual, expected, tolerance)                                \
    do {                                                                       \
        const double a = static_cast<double>(actual);                          \
        const double e = static_cast<double>(expected);                        \
        if (!(std::fabs(a - e) <= (tolerance))) {                              \
            reportFailure(#actual " ~= " #expected, __FILE__, __LINE__,        \
                          std::to_string(a) + " vs " + std::to_string(e));     \
        }                                                                      \
    } while (false)

constexpr double kPi = 3.1415926535897932384626433832795;
constexpr double kTwoPi = 6.283185307179586476925286766559;
constexpr std::uint32_t kRate = 48000;

std::vector<float> noise(const std::size_t count, std::uint64_t seed) {
    std::vector<float> out(count);
    std::uint64_t state = seed;
    for (std::size_t i = 0; i < count; ++i) {
        state = state * 6364136223846793005ULL + 1442695040888963407ULL;
        const std::uint32_t bits = static_cast<std::uint32_t>(state >> 32);
        out[i] = static_cast<float>((static_cast<double>(bits) / 4294967295.0) * 2.0 - 1.0);
    }
    return out;
}

std::vector<float> delayedGain(const std::vector<float>& x, const std::size_t delay,
                               const float gain) {
    std::vector<float> y(x.size(), 0.0f);
    for (std::size_t i = delay; i < x.size(); ++i) y[i] = gain * x[i - delay];
    return y;
}

void feed(spectra::TransferAnalyzer& analyzer, const std::vector<float>& x,
          const std::vector<float>& y, const std::uint32_t packed,
          const std::size_t blockFrames = 512) {
    std::vector<float> interleaved(blockFrames * 2, 0.0f);
    for (std::size_t start = 0; start < x.size(); start += blockFrames) {
        const std::size_t count = std::min<std::size_t>(blockFrames, x.size() - start);
        interleaved.resize(count * 2);
        for (std::size_t i = 0; i < count; ++i) {
            interleaved[i * 2] = x[start + i];
            interleaved[i * 2 + 1] = y[start + i];
        }
        analyzer.process(interleaved.data(), static_cast<std::uint32_t>(count), 2, kRate, packed);
    }
}

double wrappedDegrees(const double degrees) {
    double value = std::fmod(degrees + 180.0, 360.0);
    if (value < 0.0) value += 360.0;
    return value - 180.0;
}

std::uint32_t binForFrequency(const spectra::TransferFrame& frame, const double hz) {
    const auto k = static_cast<std::uint32_t>(
        std::llround(hz / static_cast<double>(frame.binSpacingHz)));
    return std::max<std::uint32_t>(1u, std::min<std::uint32_t>(frame.binCount, k));
}

void testConfigPacking() {
    spectra::TransferConfig config{};
    config.fftSize = 4096;
    config.averagingMillis = 2000;
    config.alignmentEnabled = true;
    const std::uint32_t packed = spectra::packTransferConfig(config);
    CHECK(packed != spectra::kTransferInvalidConfig);
    const auto unpacked = spectra::unpackTransferConfig(packed);
    CHECK(unpacked.fftSize == 4096u);
    CHECK(unpacked.averagingMillis == 2000u);
    CHECK(unpacked.alignmentEnabled);
    CHECK(spectra::packTransferConfig(spectra::TransferConfig{2048, 500, false}) !=
          spectra::kTransferInvalidConfig);
    CHECK(spectra::packTransferConfig(spectra::TransferConfig{1000, 500, false}) ==
          spectra::kTransferInvalidConfig);
    CHECK(spectra::packTransferConfig(spectra::TransferConfig{8192, 100, false}) ==
          spectra::kTransferInvalidConfig);
}

void testMonoInputPublishesNoTransfer() {
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    auto x = noise(48000, 7);
    std::vector<float> mono = x;
    analyzer->process(mono.data(), static_cast<std::uint32_t>(mono.size()), 1, kRate,
                      spectra::packTransferConfig(spectra::TransferConfig{2048, 500, false}));
    spectra::TransferFrame frame{};
    analyzer->loadLatest(frame);
    CHECK(frame.sequence == 0u);
    CHECK(frame.binCount == 0u);
}

void testDelayedGainMagnitudePhaseCoherenceAndDelay() {
    spectra::TransferConfig config{};
    config.fftSize = 4096;
    config.averagingMillis = 500;
    config.alignmentEnabled = false;
    const auto packed = spectra::packTransferConfig(config);
    constexpr std::size_t delay = 73;
    const auto x = noise(240000, 1234);
    const auto y = delayedGain(x, delay, 0.5f);
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    feed(*analyzer, x, y, packed);
    spectra::TransferFrame frame{};
    analyzer->loadLatest(frame);
    CHECK(frame.sequence > 0u);
    CHECK(frame.channelCount == 2u);
    CHECK(frame.fftSize == 4096u);
    CHECK(frame.alignmentEnabled == 0u);
    CHECK(frame.spectraComputed > 20u);
    CHECK_NEAR(frame.estimatedDelaySamples, delay, 1);
    CHECK(frame.delayConfidence > 0.8f);

    for (const double hz : {500.0, 1000.0, 3000.0, 8000.0}) {
        const std::uint32_t bin = binForFrequency(frame, hz);
        const auto index = bin - 1;
        CHECK_NEAR(frame.magnitudeDb[index], -6.0206, 0.15);
        CHECK(frame.coherence[index] > 0.97f);
        const double actualHz = static_cast<double>(bin) * frame.binSpacingHz;
        const double expectedPhase =
            wrappedDegrees(-360.0 * actualHz * static_cast<double>(delay) / kRate);
        CHECK_NEAR(wrappedDegrees(frame.phaseDeg[index] - expectedPhase), 0.0, 2.0);
    }
}

void testFrequencyDependentFilter() {
    spectra::TransferConfig config{};
    config.fftSize = 8192;
    config.averagingMillis = 500;
    const auto packed = spectra::packTransferConfig(config);
    constexpr std::size_t delay = 20;
    const auto x = noise(360000, 99);
    auto y = delayedGain(x, delay, 0.5f);
    // y[n] = 0.5 * (x[n-20] + x[n-40]): H(f) = 0.5*(1+e^-j2pi f 20/fs).
    const auto secondTap = delayedGain(x, delay * 2, 0.5f);
    for (std::size_t i = 0; i < y.size(); ++i) y[i] += secondTap[i];
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    feed(*analyzer, x, y, packed);
    spectra::TransferFrame frame{};
    analyzer->loadLatest(frame);
    CHECK(frame.sequence > 0u);
    for (const double hz : {500.0, 1000.0, 4000.0}) {
        const std::uint32_t bin = binForFrequency(frame, hz);
        const auto index = bin - 1;
        const double actualHz = static_cast<double>(bin) * frame.binSpacingHz;
        const double magnitude = std::fabs(std::cos(kPi * actualHz * 20.0 / kRate));
        const double expectedDb = 20.0 * std::log10(std::max(magnitude, 1.0e-6));
        CHECK_NEAR(frame.magnitudeDb[index], expectedDb, 0.35);
        CHECK(frame.coherence[index] > 0.95f);
    }
}

void testIndependentNoiseIsIncoherent() {
    spectra::TransferConfig config{};
    config.fftSize = 4096;
    config.averagingMillis = 2000;
    const auto packed = spectra::packTransferConfig(config);
    const auto x = noise(360000, 5);
    const auto y = noise(360000, 17);
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    feed(*analyzer, x, y, packed);
    spectra::TransferFrame frame{};
    analyzer->loadLatest(frame);
    CHECK(frame.sequence > 0u);
    int highCoherenceBins = 0;
    int checked = 0;
    for (std::uint32_t k = 1; k <= frame.binCount; ++k) {
        const double hz = static_cast<double>(k) * frame.binSpacingHz;
        if (hz < 100.0 || hz > 12000.0) continue;
        ++checked;
        if (frame.coherence[k - 1] > 0.5f) ++highCoherenceBins;
    }
    CHECK(checked > 1000);
    CHECK(highCoherenceBins < checked / 20);
    CHECK(frame.delayConfidence < 0.25f);
}

void testAlignmentCompensatesDelayAndPhase() {
    spectra::TransferConfig config{};
    config.fftSize = 4096;
    config.averagingMillis = 500;
    config.alignmentEnabled = true;
    const auto packed = spectra::packTransferConfig(config);
    constexpr std::size_t delay = 57;
    const auto x = noise(300000, 444);
    const auto y = delayedGain(x, delay, 0.7f);
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    feed(*analyzer, x, y, packed);
    spectra::TransferFrame frame{};
    analyzer->loadLatest(frame);
    CHECK(frame.sequence > 0u);
    CHECK(frame.alignmentEnabled == 1u);
    CHECK_NEAR(frame.estimatedDelaySamples, delay, 2);
    for (const double hz : {500.0, 1000.0, 3000.0, 6000.0}) {
        const std::uint32_t bin = binForFrequency(frame, hz);
        const auto index = bin - 1;
        CHECK_NEAR(frame.magnitudeDb[index], -3.098, 0.2);
        CHECK(frame.coherence[index] > 0.95f);
        CHECK_NEAR(wrappedDegrees(frame.phaseDeg[index]), 0.0, 6.0);
    }
}

void testResetClearsAndRestartsAverage() {
    spectra::TransferConfig config{};
    config.fftSize = 2048;
    config.averagingMillis = 500;
    const auto packed = spectra::packTransferConfig(config);
    const auto x = noise(144000, 8);
    const auto y = delayedGain(x, 5, 1.0f);
    auto analyzer = std::make_unique<spectra::TransferAnalyzer>();
    feed(*analyzer, x, y, packed);
    spectra::TransferFrame first{};
    analyzer->loadLatest(first);
    CHECK(first.sequence > 0u);
    analyzer->requestReset();
    const std::vector<float> shorterX(x.begin(), x.begin() + 36000);
    const std::vector<float> shorterY(y.begin(), y.begin() + 36000);
    feed(*analyzer, shorterX, shorterY, packed);
    spectra::TransferFrame second{};
    analyzer->loadLatest(second);
    CHECK(second.sequence > 0u);
    CHECK(second.sequence < first.sequence);
    CHECK(second.spectraComputed < first.spectraComputed);
}

}  // namespace

int main() {
    std::cout << "[ RUN  ] transfer config packing\n";
    testConfigPacking();
    std::cout << "[ RUN  ] transfer mono input is unavailable\n";
    testMonoInputPublishesNoTransfer();
    std::cout << "[ RUN  ] transfer delayed gain magnitude phase coherence delay\n";
    testDelayedGainMagnitudePhaseCoherenceAndDelay();
    std::cout << "[ RUN  ] transfer frequency dependent filter\n";
    testFrequencyDependentFilter();
    std::cout << "[ RUN  ] transfer independent noise is incoherent\n";
    testIndependentNoiseIsIncoherent();
    std::cout << "[ RUN  ] transfer alignment compensates delay and phase\n";
    testAlignmentCompensatesDelayAndPhase();
    std::cout << "[ RUN  ] transfer reset clears averaging\n";
    testResetClearsAndRestartsAverage();
    if (g_failures == 0) {
        std::cout << "[ DONE ] All transfer tests passed.\n";
        return 0;
    }
    std::cerr << g_failures << " transfer test assertion(s) failed.\n";
    return 1;
}
