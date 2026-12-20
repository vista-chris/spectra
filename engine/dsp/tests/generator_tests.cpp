#include <algorithm>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <limits>
#include <string>
#include <vector>

#include "spectra/rta_analyzer.hpp"
#include "spectra/signal_generator.hpp"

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

spectra::SignalSettings baseSettings() { return spectra::SignalSettings{}; }

spectra::SignalSettings sineSettings(float frequency, float levelDb) {
    auto settings = baseSettings();
    settings.waveform = spectra::GeneratorWaveform::Sine;
    settings.frequencyHz = frequency;
    settings.levelDbFsRms = levelDb;
    return settings;
}

spectra::SignalSettings noiseSettings(spectra::GeneratorWaveform waveform, float levelDb) {
    auto settings = baseSettings();
    settings.waveform = waveform;
    settings.levelDbFsRms = levelDb;
    return settings;
}

spectra::SignalSettings sweepSettings(bool logarithmic) {
    auto settings = baseSettings();
    settings.waveform = spectra::GeneratorWaveform::Sweep;
    settings.sweepCurve = logarithmic ? spectra::SweepCurve::Logarithmic
                                      : spectra::SweepCurve::Linear;
    settings.sweepStartHz = 100.0f;
    settings.sweepEndHz = 1000.0f;
    settings.sweepDurationSeconds = 1.0f;
    settings.levelDbFsRms = -20.0f;
    return settings;
}

double linearFromDb(double db) { return std::pow(10.0, db / 20.0); }

double rmsOf(const std::vector<float>& samples, std::size_t first, std::size_t last,
             std::size_t channels = 1, std::size_t channel = 0) {
    if (last <= first) return 0.0;
    double sum = 0.0;
    std::size_t count = 0;
    for (std::size_t frame = first; frame < last; ++frame) {
        const double value = samples[frame * channels + channel];
        sum += value * value;
        ++count;
    }
    return std::sqrt(sum / static_cast<double>(count));
}

double positiveCrossingFrequency(const std::vector<float>& samples, std::size_t first,
                                 std::size_t last, double sampleRate) {
    int crossings = 0;
    for (std::size_t i = first + 1; i < last; ++i) {
        const float previous = samples[i - 1];
        const float current = samples[i];
        if (previous <= 0.0f && current > 0.0f) ++crossings;
    }
    const double seconds = static_cast<double>(last - first) / sampleRate;
    return seconds > 0.0 ? static_cast<double>(crossings) / seconds : 0.0;
}

void testValidationAndLimits() {
    const auto defaults = baseSettings();
    CHECK(spectra::isValidSignalSettings(defaults));
    CHECK(spectra::maxSignalLevelDbFs(spectra::GeneratorWaveform::Sine) == -4.0f);
    CHECK(spectra::maxSignalLevelDbFs(spectra::GeneratorWaveform::Sweep) == -4.0f);
    CHECK(spectra::maxSignalLevelDbFs(spectra::GeneratorWaveform::WhiteNoise) == -18.0f);
    CHECK(spectra::maxSignalLevelDbFs(spectra::GeneratorWaveform::PinkNoise) == -18.0f);

    auto good = sineSettings(1000.0f, -20.0f);
    good.frequencyHz = 19.99f;
    CHECK(!spectra::isValidSignalSettings(good));
    good.frequencyHz = 20.0f;
    CHECK(spectra::isValidSignalSettings(good));
    good.frequencyHz = 20000.0f;
    CHECK(spectra::isValidSignalSettings(good));
    good.frequencyHz = 20000.1f;
    CHECK(!spectra::isValidSignalSettings(good));
    good.frequencyHz = std::numeric_limits<float>::quiet_NaN();
    CHECK(!spectra::isValidSignalSettings(good));

    auto level = sineSettings(1000.0f, -4.0f);
    CHECK(spectra::isValidSignalSettings(level));
    level.levelDbFsRms = -3.999f;
    CHECK(!spectra::isValidSignalSettings(level));
    level.levelDbFsRms = -80.0f;
    CHECK(spectra::isValidSignalSettings(level));
    level.levelDbFsRms = -80.001f;
    CHECK(!spectra::isValidSignalSettings(level));

    auto noise = noiseSettings(spectra::GeneratorWaveform::PinkNoise, -18.0f);
    CHECK(spectra::isValidSignalSettings(noise));
    noise.levelDbFsRms = -17.999f;
    CHECK(!spectra::isValidSignalSettings(noise));
    noise.levelDbFsRms = -20.0f;
    CHECK(spectra::isValidSignalSettings(noise));
    noise.waveform = static_cast<spectra::GeneratorWaveform>(99);
    CHECK(!spectra::isValidSignalSettings(noise));

    auto sweep = sweepSettings(true);
    CHECK(spectra::isValidSignalSettings(sweep));
    sweep.sweepStartHz = 1000.0f;
    sweep.sweepEndHz = 1000.0f;
    CHECK(!spectra::isValidSignalSettings(sweep));
    sweep = sweepSettings(false);
    sweep.sweepCurve = static_cast<spectra::SweepCurve>(7);
    CHECK(!spectra::isValidSignalSettings(sweep));
    sweep = sweepSettings(true);
    sweep.sweepDurationSeconds = 0.099f;
    CHECK(!spectra::isValidSignalSettings(sweep));
    sweep.sweepDurationSeconds = 60.0f;
    CHECK(spectra::isValidSignalSettings(sweep));
    sweep.sweepDurationSeconds = 60.01f;
    CHECK(!spectra::isValidSignalSettings(sweep));
}

void testSineAmplitudeFrequencyAndStereoCopy() {
    spectra::SignalGenerator generator;
    generator.reset(kRate);
    CHECK(generator.isSilent());
    generator.applySettings(sineSettings(1000.0f, -20.0f));
    CHECK(!generator.isSilent());
    std::vector<float> stereo(kRate * 2);
    generator.process(stereo.data(), kRate, 2);

    const double expectedRms = linearFromDb(-20.0);
    const double expectedPeak = expectedRms * std::sqrt(2.0);
    const double rms = rmsOf(stereo, 960, kRate, 2, 0);
    CHECK_NEAR(rms, expectedRms, expectedRms * 0.01);
    double peak = 0.0;
    for (std::size_t i = 0; i < kRate; ++i) {
        CHECK(stereo[i * 2] == stereo[i * 2 + 1]);
        peak = std::max(peak, std::fabs(static_cast<double>(stereo[i * 2])));
    }
    CHECK_NEAR(peak, expectedPeak, expectedPeak * 0.025);
    std::vector<float> left(kRate);
    for (std::size_t i = 0; i < kRate; ++i) left[i] = stereo[i * 2];
    const double frequency = positiveCrossingFrequency(left, 960, kRate, kRate);
    CHECK_NEAR(frequency, 1000.0, 2.5);
    for (float value : stereo) CHECK(std::isfinite(value));
}

void testFadeInFadeOutAndResetDeterminism() {
    spectra::SignalGenerator generator;
    generator.reset(kRate);
    generator.applySettings(sineSettings(1000.0f, -20.0f));
    std::vector<float> first(960);
    generator.process(first.data(), 960, 1);
    CHECK(first[0] == 0.0f);
    const double steadyRms = linearFromDb(-20.0);
    const double earlyRms = rmsOf(first, 0, 480);
    CHECK(earlyRms > 0.01);
    CHECK(earlyRms < steadyRms * 0.35);
    CHECK(!generator.isFadeInActive());

    std::vector<float> settle(4800);
    generator.process(settle.data(), 4800, 1);
    generator.beginFadeOut();
    CHECK(generator.isFadingOut());
    std::vector<float> fade(960);
    generator.process(fade.data(), 960, 1);
    CHECK(generator.isSilent());
    CHECK(fade[959] == 0.0f);
    const double fadeEarly = rmsOf(fade, 0, 240);
    const double fadeLate = rmsOf(fade, 720, 959);
    CHECK(fadeEarly > 0.005);
    CHECK(fadeLate < fadeEarly);
    std::vector<float> tail(64, 1.0f);
    generator.process(tail.data(), 64, 1);
    for (float value : tail) CHECK(value == 0.0f);

    // A fresh stream is deterministic for the same settings (sine and noise PRNG).
    std::vector<float> firstRun(300);
    generator.reset(kRate);
    generator.applySettings(sineSettings(440.0f, -20.0f));
    generator.process(firstRun.data(), 300, 1);
    std::vector<float> secondRun(300);
    generator.reset(kRate);
    generator.applySettings(sineSettings(440.0f, -20.0f));
    generator.process(secondRun.data(), 300, 1);
    for (std::size_t i = 0; i < firstRun.size(); ++i) CHECK(firstRun[i] == secondRun[i]);
}

void testLiveFrequencyAndLevelChange() {
    spectra::SignalGenerator generator;
    generator.reset(kRate);
    generator.applySettings(sineSettings(1000.0f, -30.0f));
    std::vector<float> before(24000);
    generator.process(before.data(), 24000, 1);
    const double oldRms = rmsOf(before, 19200, 24000);
    CHECK_NEAR(oldRms, linearFromDb(-30.0), 0.001);

    generator.applySettings(sineSettings(2000.0f, -10.0f));
    std::vector<float> transition(240);
    generator.process(transition.data(), 240, 1);
    const double transitionRms = rmsOf(transition, 0, 240);
    CHECK(transitionRms > oldRms * 1.5);
    CHECK(transitionRms < linearFromDb(-10.0) * 0.8);

    std::vector<float> after(14400);
    generator.process(after.data(), 14400, 1);
    CHECK_NEAR(rmsOf(after, 4800, 14400), linearFromDb(-10.0), 0.008);
    CHECK_NEAR(positiveCrossingFrequency(after, 4800, 14400, kRate), 2000.0, 5.0);

    auto invalid = sineSettings(4000.0f, 0.0f);
    generator.applySettings(invalid);
    std::vector<float> still(4800);
    generator.process(still.data(), 4800, 1);
    CHECK_NEAR(rmsOf(still, 480, 4800), linearFromDb(-10.0), 0.008);
}

double bandPowerDb(const spectra::RtaFrame& frame, double lowHz, double highHz) {
    double power = 0.0;
    int count = 0;
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        const double frequency = static_cast<double>(i + 1) * frame.binSpacingHz;
        if (frequency >= lowHz && frequency <= highHz) {
            power += std::pow(10.0, static_cast<double>(frame.spectrumDb[i]) / 10.0);
            ++count;
        }
    }
    return count > 0 ? 10.0 * std::log10(power / count) : -120.0;
}

spectra::RtaFrame noiseSpectrum(spectra::GeneratorWaveform waveform, double levelDb) {
    spectra::SignalGenerator generator;
    generator.reset(kRate);
    generator.applySettings(noiseSettings(waveform, static_cast<float>(levelDb)));
    spectra::RtaAnalyzer analyzer;
    spectra::RtaConfig config{};
    config.fftSize = 8192;
    config.bandFraction = 3;
    config.averagingMillis = 2000;  // average out single-frame noise variance for the PSD slope
    config.weighting = spectra::RtaWeighting::Z;
    config.peakHold = false;
    const std::uint32_t packed = spectra::packRtaConfig(config);
    std::vector<float> block(480);
    for (int i = 0; i < 800; ++i) {
        generator.process(block.data(), 480, 1);
        analyzer.process(block.data(), 480, 1, kRate, packed);
    }
    spectra::RtaFrame frame{};
    analyzer.loadLatest(frame);
    return frame;
}

void testWhiteAndPinkStatisticsAndSlope() {
    for (const auto waveform : {spectra::GeneratorWaveform::WhiteNoise,
                                spectra::GeneratorWaveform::PinkNoise}) {
        spectra::SignalGenerator generator;
        generator.reset(kRate);
        generator.applySettings(noiseSettings(waveform, -24.0f));
        std::vector<float> noise(480000);
        generator.process(noise.data(), static_cast<std::uint32_t>(noise.size()), 1);
        const double expectedRms = linearFromDb(-24.0);
        const double measuredRms = rmsOf(noise, 960, noise.size());
        const double tolerance = waveform == spectra::GeneratorWaveform::WhiteNoise ? 0.02 : 0.04;
        CHECK_NEAR(measuredRms, expectedRms, expectedRms * tolerance);
        double peak = 0.0;
        for (float value : noise) {
            CHECK(std::isfinite(value));
            CHECK(std::fabs(value) <= spectra::kGeneratorSampleCeiling);
            peak = std::max(peak, std::fabs(static_cast<double>(value)));
        }
        CHECK(peak < expectedRms * 7.0);

        std::vector<float> runA(256);
        std::vector<float> runB(256);
        generator.reset(kRate);
        generator.applySettings(noiseSettings(waveform, -24.0f));
        generator.process(runA.data(), 256, 1);
        generator.reset(kRate);
        generator.applySettings(noiseSettings(waveform, -24.0f));
        generator.process(runB.data(), 256, 1);
        for (std::size_t i = 0; i < runA.size(); ++i) CHECK(runA[i] == runB[i]);
    }

    const auto white = noiseSpectrum(spectra::GeneratorWaveform::WhiteNoise, -24.0);
    const auto pink = noiseSpectrum(spectra::GeneratorWaveform::PinkNoise, -24.0);
    CHECK(white.binCount > 0);
    CHECK(pink.binCount > 0);
    const double whiteLow = bandPowerDb(white, 250.0, 500.0);
    const double whiteHigh = bandPowerDb(white, 4000.0, 8000.0);
    CHECK_NEAR(whiteHigh - whiteLow, 0.0, 1.5);
    const double pinkLow = bandPowerDb(pink, 160.0, 320.0);
    const double pinkHigh = bandPowerDb(pink, 1280.0, 2560.0);  // 3 octaves above = ~9 dB drop
    CHECK_NEAR(pinkHigh - pinkLow, -9.03, 1.8);
}

void testSweepTrajectoryAndPhaseContinuity() {
    for (const bool logarithmic : {false, true}) {
        spectra::SignalGenerator generator;
        generator.reset(kRate);
        generator.applySettings(sweepSettings(logarithmic));
        std::vector<float> sweep(kRate);
        generator.process(sweep.data(), kRate, 1);
        const double startHz = 100.0;
        const double endHz = 1000.0;

        // Average frequency over a 0.2 s window; compare at each window's midpoint.
        const std::pair<std::size_t, std::size_t> windows[] = {
            {4800, 14400}, {19200, 28800}, {33600, 43200}};
        const double midpoints[] = {0.2, 0.5, 0.8};
        for (int index = 0; index < 3; ++index) {
            const double measured =
                positiveCrossingFrequency(sweep, windows[index].first, windows[index].second, kRate);
            const double t = midpoints[index];
            const double expected = logarithmic
                ? startHz * std::pow(endHz / startHz, t)
                : startHz + (endHz - startHz) * t;
            CHECK_NEAR(measured, expected, expected * 0.10);
        }

        // The sweep loops with a phase-continuous oscillator: no step-like discontinuity at wrap.
        double maxDelta = 0.0;
        for (std::size_t i = 1; i < sweep.size(); ++i) {
            maxDelta = std::max(maxDelta, std::fabs(static_cast<double>(sweep[i]) -
                                                    static_cast<double>(sweep[i - 1])));
        }
        CHECK(maxDelta < 0.06);
        std::vector<float> afterWrap(480);
        generator.process(afterWrap.data(), 480, 1);
        CHECK(afterWrap[0] != 0.0f);
        CHECK(!generator.isSilent());
    }
}

void testNoiseMaximumLevelIsSafe() {
    for (const auto waveform : {spectra::GeneratorWaveform::WhiteNoise,
                                spectra::GeneratorWaveform::PinkNoise}) {
        spectra::SignalGenerator generator;
        generator.reset(kRate);
        generator.applySettings(noiseSettings(waveform, -18.0f));
        std::vector<float> block(480);
        double peak = 0.0;
        int atCeiling = 0;
        for (int i = 0; i < 2000; ++i) {  // 20 s
            generator.process(block.data(), 480, 1);
            for (float value : block) {
                const double magnitude = std::fabs(static_cast<double>(value));
                peak = std::max(peak, magnitude);
                if (magnitude >= static_cast<double>(spectra::kGeneratorSampleCeiling) - 1.0e-6) {
                    ++atCeiling;
                }
            }
        }
        CHECK(peak <= spectra::kGeneratorSampleCeiling);
        CHECK(atCeiling == 0);
        CHECK(peak < 0.8);
    }
}

}  // namespace

int main() {
    std::cout << "[ RUN  ] generator validation and limits\n";
    testValidationAndLimits();
    std::cout << "[ RUN  ] generator sine amplitude frequency and stereo copy\n";
    testSineAmplitudeFrequencyAndStereoCopy();
    std::cout << "[ RUN  ] generator fade in fade out and reset determinism\n";
    testFadeInFadeOutAndResetDeterminism();
    std::cout << "[ RUN  ] generator live frequency and level change\n";
    testLiveFrequencyAndLevelChange();
    std::cout << "[ RUN  ] generator white and pink statistics and PSD slope\n";
    testWhiteAndPinkStatisticsAndSlope();
    std::cout << "[ RUN  ] generator sweep trajectory and phase continuity\n";
    testSweepTrajectoryAndPhaseContinuity();
    std::cout << "[ RUN  ] generator noise maximum level is safe\n";
    testNoiseMaximumLevelIsSafe();
    if (g_failures == 0) {
        std::cout << "[ DONE ] All generator tests passed.\n";
        return 0;
    }
    std::cerr << g_failures << " generator test assertion(s) failed.\n";
    return 1;
}
