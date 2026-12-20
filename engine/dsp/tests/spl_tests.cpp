#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <limits>
#include <memory>
#include <string>
#include <vector>

#include "spectra/audio_format.hpp"
#include "spectra/engine_core.hpp"
#include "spectra/spl_analyzer.hpp"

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
constexpr double kF1 = 20.598997;
constexpr double kF2 = 107.65265;
constexpr double kF3 = 737.86223;
constexpr double kF4 = 12194.217;

constexpr std::size_t Z = static_cast<std::size_t>(spectra::SplWeighting::Z);
constexpr std::size_t A = static_cast<std::size_t>(spectra::SplWeighting::A);
constexpr std::size_t C = static_cast<std::size_t>(spectra::SplWeighting::C);

std::vector<float> sine(std::uint32_t frames, double amplitude, double frequency,
                        double rate) {
    std::vector<float> samples(frames);
    for (std::uint32_t i = 0; i < frames; ++i) {
        const double t = static_cast<double>(i) / rate;
        samples[i] = static_cast<float>(amplitude * std::sin(2.0 * kPi * frequency * t));
    }
    return samples;
}

void feed(spectra::SplAnalyzer& analyzer, const std::vector<float>& samples,
          std::uint32_t rate, std::uint32_t block = 240) {
    for (std::size_t offset = 0; offset < samples.size(); offset += block) {
        const auto count = static_cast<std::uint32_t>(
            std::min<std::size_t>(block, samples.size() - offset));
        analyzer.process(samples.data() + offset, count, 1, rate);
    }
}

spectra::SplFrame latestFrame(spectra::SplAnalyzer& analyzer) {
    auto frame = std::make_unique<spectra::SplFrame>();
    analyzer.loadLatest(*frame);
    return *frame;
}

double targetWeightingDb(std::size_t weighting, double frequency) {
    if (weighting == A) {
        return 20.0 * std::log10((kF4 * kF4 * std::pow(frequency, 4.0)) /
                                 ((frequency * frequency + kF1 * kF1) *
                                  std::sqrt((frequency * frequency + kF2 * kF2) *
                                            (frequency * frequency + kF3 * kF3)) *
                                  (frequency * frequency + kF4 * kF4)) *
                                 std::pow(10.0, 2.00 / 20.0));
    }
    if (weighting == C) {
        return 20.0 * std::log10((kF4 * kF4 * frequency * frequency) /
                                 ((frequency * frequency + kF1 * kF1) *
                                  (frequency * frequency + kF4 * kF4)) *
                                 std::pow(10.0, 0.06 / 20.0));
    }
    return 0.0;
}

void testSilenceFloorAndInvalidSamples() {
    spectra::SplAnalyzer analyzer;
    std::vector<float> silence(4800, 0.0f);
    feed(analyzer, silence, 48000);
    spectra::SplFrame frame = latestFrame(analyzer);
    CHECK(frame.sequence > 0);
    CHECK(frame.sampleRate == 48000);
    CHECK(frame.sampleCount == 4800);
    CHECK(frame.elapsedMillis == 100);
    CHECK(frame.weightingFit == 1);
    CHECK_NEAR(frame.floorDb, -120.0, 1e-6);
    for (std::size_t w = 0; w < spectra::kSplWeightingCount; ++w) {
        CHECK(frame.fastDb[w] == spectra::kSplFloorDb);
        CHECK(frame.slowDb[w] == spectra::kSplFloorDb);
        CHECK(frame.fastMaxDb[w] == spectra::kSplFloorDb);
        CHECK(frame.slowMaxDb[w] == spectra::kSplFloorDb);
        CHECK(frame.fastMinDb[w] == spectra::kSplFloorDb);
        CHECK(frame.slowMinDb[w] == spectra::kSplFloorDb);
        CHECK(frame.peakDb[w] == spectra::kSplFloorDb);
        CHECK(frame.leqDb[w] == spectra::kSplFloorDb);
    }

    // NaN/Inf are zeroed, not propagated into the detector or the filter states.
    std::vector<float> bad(480, 0.25f);
    bad[10] = std::numeric_limits<float>::quiet_NaN();
    bad[11] = std::numeric_limits<float>::infinity();
    bad[12] = -std::numeric_limits<float>::infinity();
    feed(analyzer, bad, 48000, 480);
    frame = latestFrame(analyzer);
    for (std::size_t w = 0; w < spectra::kSplWeightingCount; ++w) {
        CHECK(std::isfinite(frame.fastDb[w]));
        CHECK(std::isfinite(frame.slowDb[w]));
        CHECK(std::isfinite(frame.peakDb[w]));
        CHECK(std::isfinite(frame.leqDb[w]));
        CHECK(frame.peakDb[w] <= 0.01f);
    }
}

void testFullScaleSineBaseline() {
    spectra::SplAnalyzer analyzer;
    const std::vector<float> tone = sine(48000, 1.0, 1000.0, 48000.0);
    feed(analyzer, tone, 48000);
    const spectra::SplFrame frame = latestFrame(analyzer);
    CHECK(frame.sequence > 0);
    CHECK(frame.sampleCount == 48000);
    CHECK(frame.elapsedMillis == 1000);
    CHECK(frame.weightingFit == 1);
    CHECK_NEAR(frame.fastDb[Z], -3.0103, 0.03);
    CHECK_NEAR(frame.slowDb[Z], -3.0103, 0.03);
    CHECK_NEAR(frame.leqDb[Z], -3.0103, 0.03);
    CHECK_NEAR(frame.peakDb[Z], 0.0, 0.03);
    CHECK_NEAR(frame.fastDb[A], -3.0103, 0.05);
    CHECK_NEAR(frame.fastDb[C], -3.0103, 0.05);
    // A causal weighted filter can overshoot slightly during its startup transient; the measured
    // peak since reset legitimately includes that. RMS levels above remain the calibration check.
    CHECK(frame.peakDb[A] > -0.05f);
    CHECK(frame.peakDb[A] < 0.6f);
    CHECK(frame.peakDb[C] > -0.05f);
    CHECK(frame.peakDb[C] < 0.6f);
}

void checkWeightingResponse(std::uint32_t rate, double frequency) {
    spectra::SplAnalyzer analyzer;
    const std::uint32_t frames = static_cast<std::uint32_t>(rate * 2);
    const std::vector<float> tone = sine(frames, 0.5, frequency, static_cast<double>(rate));
    feed(analyzer, tone, rate);
    const spectra::SplFrame frame = latestFrame(analyzer);
    CHECK(frame.weightingFit == 1);
    CHECK_NEAR(frame.fastDb[Z], -9.0309, 0.03);
    const double aError = (frame.fastDb[A] - frame.fastDb[Z]) -
                          targetWeightingDb(A, frequency);
    const double cError = (frame.fastDb[C] - frame.fastDb[Z]) -
                          targetWeightingDb(C, frequency);
    if (std::fabs(aError) > 0.22) {
        reportFailure("A weighting response", __FILE__, __LINE__,
                      "rate " + std::to_string(rate) + " frequency " +
                          std::to_string(frequency) + " error " + std::to_string(aError));
    }
    if (std::fabs(cError) > 0.22) {
        reportFailure("C weighting response", __FILE__, __LINE__,
                      "rate " + std::to_string(rate) + " frequency " +
                          std::to_string(frequency) + " error " + std::to_string(cError));
    }
}

void testWeightingReferencesAt48k() {
    for (double frequency : {20.0, 100.0, 1000.0, 10000.0, 20000.0}) {
        checkWeightingResponse(48000, frequency);
    }
}

void testWeightingAtOtherCommonRates() {
    for (std::uint32_t rate : {44100u, 96000u}) {
        for (double frequency : {100.0, 1000.0, 10000.0}) {
            checkWeightingResponse(rate, frequency);
        }
    }

    // Atypical rates use the plain bilinear prototype and must disclose that through the frame.
    spectra::SplAnalyzer fallback;
    std::vector<float> silence(480, 0.0f);
    feed(fallback, silence, 12345, 480);
    const spectra::SplFrame frame = latestFrame(fallback);
    CHECK(frame.sequence > 0);
    CHECK(frame.weightingFit == 0);
    CHECK(frame.sampleRate == 12345);
}

void testExponentialTimeWeightingAndExtrema() {
    spectra::SplAnalyzer analyzer;
    std::vector<float> silence(480, 0.0f);
    analyzer.process(silence.data(), 480, 1, 48000);  // initializes the detectors at zero
    spectra::SplFrame frame = latestFrame(analyzer);
    CHECK(frame.fastDb[Z] == spectra::kSplFloorDb);
    CHECK(frame.slowDb[Z] == spectra::kSplFloorDb);

    std::vector<float> ones(6000, 1.0f);  // 125 ms Z-weighted mean-square step to 1.0
    analyzer.process(ones.data(), 6000, 1, 48000);
    frame = latestFrame(analyzer);
    const double fastExpected = 10.0 * std::log10(1.0 - std::exp(-1.0));
    const double slowExpected = 10.0 * std::log10(1.0 - std::exp(-0.125));
    CHECK_NEAR(frame.fastDb[Z], fastExpected, 0.01);
    CHECK_NEAR(frame.slowDb[Z], slowExpected, 0.01);
    CHECK_NEAR(frame.fastMaxDb[Z], fastExpected, 0.01);
    CHECK_NEAR(frame.fastMinDb[Z], spectra::kSplFloorDb, 0.01);
    CHECK_NEAR(frame.slowMinDb[Z], spectra::kSplFloorDb, 0.01);
    CHECK_NEAR(frame.peakDb[Z], 0.0, 0.001);
    CHECK_NEAR(frame.leqDb[Z], 10.0 * std::log10(6000.0 / 6480.0), 0.02);

    // 125 ms of silence: the Fast detector has decayed by e^-1 from its post-step value.
    std::vector<float> zeros(6000, 0.0f);
    analyzer.process(zeros.data(), 6000, 1, 48000);
    frame = latestFrame(analyzer);
    const double decayedFast = fastExpected + 10.0 * std::log10(std::exp(-1.0));
    CHECK_NEAR(frame.fastDb[Z], decayedFast, 0.01);
    const double slowExpectedAfter = slowExpected + 10.0 * std::log10(std::exp(-0.125));
    CHECK_NEAR(frame.slowDb[Z], slowExpectedAfter, 0.01);
    CHECK_NEAR(frame.fastMaxDb[Z], fastExpected, 0.01);
}

void testLeqPeakAndReset() {
    spectra::SplAnalyzer analyzer;
    const std::vector<float> halfTone = sine(48000, 0.5, 1000.0, 48000.0);
    feed(analyzer, halfTone, 48000);
    spectra::SplFrame frame = latestFrame(analyzer);
    CHECK_NEAR(frame.fastDb[Z], -9.0309, 0.03);
    CHECK_NEAR(frame.peakDb[Z], -6.0206, 0.03);
    CHECK_NEAR(frame.leqDb[Z], -9.0309, 0.03);

    std::vector<float> silence(48000, 0.0f);
    feed(analyzer, silence, 48000);
    frame = latestFrame(analyzer);
    // One second of half-amplitude sine followed by one second of silence: energy halves.
    CHECK_NEAR(frame.leqDb[Z], -9.0309 - 3.0103, 0.04);
    CHECK(frame.elapsedMillis == 2000);
    CHECK(frame.sampleCount == 96000);
    CHECK_NEAR(frame.peakDb[Z], -6.0206, 0.03);
    CHECK(frame.fastMinDb[Z] < -30.0f);
    CHECK(frame.fastMaxDb[Z] <= -9.0f);

    const std::uint64_t beforeReset = frame.sequence;
    analyzer.requestReset();
    std::vector<float> blocks(4800, 0.0f);
    analyzer.process(blocks.data(), 4800, 1, 48000);
    frame = latestFrame(analyzer);
    CHECK(frame.sequence > beforeReset);
    CHECK(frame.sampleCount == 4800);
    CHECK(frame.elapsedMillis == 100);
    for (std::size_t w = 0; w < spectra::kSplWeightingCount; ++w) {
        CHECK(frame.leqDb[w] == spectra::kSplFloorDb);
        CHECK(frame.peakDb[w] == spectra::kSplFloorDb);
        CHECK(frame.fastMaxDb[w] == spectra::kSplFloorDb);
        CHECK(frame.fastMinDb[w] == spectra::kSplFloorDb);
    }
}

void testEngineCoreIntegration() {
    auto core = std::make_unique<spectra::EngineCore>();
    spectra::AudioFormat format{};
    format.sampleRate = 48000;
    format.channelCount = 1;
    format.framesPerBurst = 240;
    core->beginStarting(true);
    core->beginRunning(format);
    spectra::SplFrame frame{};
    core->splFrame(frame);
    CHECK(frame.sequence == 0);

    const std::vector<float> tone = sine(4800, 0.5, 1000.0, 48000.0);
    core->processInput(tone.data(), 4800, 1, 48000);
    core->splFrame(frame);
    CHECK(frame.sequence > 0);
    CHECK(frame.sampleCount == 4800);
    CHECK_NEAR(frame.fastDb[Z], -9.0309, 0.05);

    core->resetSplMeasurement();
    core->processInput(tone.data(), 480, 1, 48000);
    core->splFrame(frame);
    CHECK(frame.sampleCount == 480);
    CHECK(frame.elapsedMillis == 10);

    core->markStopped();
    core->splFrame(frame);
    CHECK(frame.sequence == 0);
}

}  // namespace

int main() {
    std::cout << "[ RUN  ] spl silence floor and invalid samples\n";
    testSilenceFloorAndInvalidSamples();
    std::cout << "[ RUN  ] spl full-scale sine baseline (fast slow leq peak)\n";
    testFullScaleSineBaseline();
    std::cout << "[ RUN  ] spl weighting references at 48 kHz\n";
    testWeightingReferencesAt48k();
    std::cout << "[ RUN  ] spl fitted weighting at other common rates and fallback disclosure\n";
    testWeightingAtOtherCommonRates();
    std::cout << "[ RUN  ] spl exponential time weighting and extrema\n";
    testExponentialTimeWeightingAndExtrema();
    std::cout << "[ RUN  ] spl Leq peak and reset\n";
    testLeqPeakAndReset();
    std::cout << "[ RUN  ] spl engine core integration\n";
    testEngineCoreIntegration();
    if (g_failures == 0) {
        std::cout << "[ DONE ] All SPL tests passed.\n";
        return 0;
    }
    std::cerr << g_failures << " SPL test assertion(s) failed.\n";
    return 1;
}
