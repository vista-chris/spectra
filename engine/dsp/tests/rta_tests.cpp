#include <algorithm>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <limits>
#include <memory>
#include <string>
#include <vector>

#include "spectra/audio_format.hpp"
#include "spectra/engine_core.hpp"
#include "spectra/rta_analyzer.hpp"

namespace {

int g_failures = 0;

void reportFailure(const char* expression, const char* file, int line, const std::string& detail) {
    ++g_failures;
    std::cerr << "FAIL " << file << ":" << line << "  " << expression;
    if (!detail.empty()) std::cerr << "  [" << detail << "]";
    std::cerr << "\n";
}

#define CHECK(expression)                                                        \
    do {                                                                         \
        if (!(expression)) reportFailure(#expression, __FILE__, __LINE__, {});   \
    } while (false)

#define CHECK_NEAR(actual, expected, tolerance)                                  \
    do {                                                                         \
        const double a = static_cast<double>(actual);                             \
        const double e = static_cast<double>(expected);                           \
        if (!(std::fabs(a - e) <= (tolerance))) {                                 \
            reportFailure(#actual " ~= " #expected, __FILE__, __LINE__,            \
                          std::to_string(a) + " vs " + std::to_string(e));         \
        }                                                                        \
    } while (false)

constexpr double kRate = 48000.0;
constexpr double kTwoPi = 6.283185307179586476925286766559;

std::vector<float> makeSine(std::uint32_t frames, double amplitude, double frequency,
                            std::uint64_t startFrame = 0) {
    std::vector<float> samples(frames);
    for (std::uint32_t i = 0; i < frames; ++i) {
        const double t = static_cast<double>(startFrame + i) / kRate;
        samples[i] = static_cast<float>(amplitude * std::sin(kTwoPi * frequency * t));
    }
    return samples;
}

spectra::RtaConfig baseConfig() {
    spectra::RtaConfig config{};
    config.fftSize = 8192;
    config.bandFraction = 3;
    config.averagingMillis = 0;
    config.weighting = spectra::RtaWeighting::Z;
    config.peakHold = true;
    return config;
}

void feed(spectra::RtaAnalyzer& analyzer, const std::vector<float>& samples,
          std::uint32_t rate, std::uint32_t packed) {
    analyzer.process(samples.data(), static_cast<std::uint32_t>(samples.size()), 1, rate, packed);
}

spectra::RtaFrame latestFrame(spectra::RtaAnalyzer& analyzer) {
    auto frame = std::make_unique<spectra::RtaFrame>();
    analyzer.loadLatest(*frame);
    return *frame;
}

std::size_t peakBinIndex(const spectra::RtaFrame& frame) {
    std::size_t best = 0;
    for (std::size_t i = 1; i < frame.binCount; ++i) {
        if (frame.spectrumDb[i] > frame.spectrumDb[best]) best = i;
    }
    return best;
}

int peakBandIndex(const spectra::RtaFrame& frame) {
    int best = -1;
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        if (best < 0 || frame.bandDb[i] > frame.bandDb[static_cast<std::size_t>(best)]) {
            best = static_cast<int>(i);
        }
    }
    return best;
}

void testConfigPackAndValidation() {
    const spectra::RtaConfig defaults{};
    CHECK(spectra::isValidRtaConfig(defaults));
    CHECK(defaults.fftSize == 8192);
    CHECK(defaults.bandFraction == 3);
    CHECK(defaults.averagingMillis == 500);
    CHECK(defaults.weighting == spectra::RtaWeighting::Z);
    CHECK(defaults.peakHold);

    for (const std::uint32_t fft : {2048u, 4096u, 8192u, 16384u}) {
        for (const std::uint32_t fraction : {1u, 3u, 6u, 12u, 24u}) {
            for (const std::uint32_t averaging : {0u, 500u, 2000u}) {
                for (const auto weighting : {spectra::RtaWeighting::Z, spectra::RtaWeighting::A,
                                              spectra::RtaWeighting::C}) {
                    for (const bool peakHold : {false, true}) {
                        spectra::RtaConfig config{fft, fraction, averaging, weighting, peakHold};
                        CHECK(spectra::isValidRtaConfig(config));
                        const std::uint32_t packed = spectra::packRtaConfig(config);
                        CHECK(packed != spectra::kRtaInvalidConfig);
                        const spectra::RtaConfig decoded = spectra::unpackRtaConfig(packed);
                        CHECK(decoded.fftSize == config.fftSize);
                        CHECK(decoded.bandFraction == config.bandFraction);
                        CHECK(decoded.averagingMillis == config.averagingMillis);
                        CHECK(decoded.weighting == config.weighting);
                        CHECK(decoded.peakHold == config.peakHold);
                    }
                }
            }
        }
    }

    spectra::RtaConfig bad{};
    bad.fftSize = 3000;
    CHECK(!spectra::isValidRtaConfig(bad));
    CHECK(spectra::packRtaConfig(bad) == spectra::kRtaInvalidConfig);
    bad = spectra::RtaConfig{};
    bad.bandFraction = 4;
    CHECK(!spectra::isValidRtaConfig(bad));
    bad = spectra::RtaConfig{};
    bad.averagingMillis = 100;
    CHECK(!spectra::isValidRtaConfig(bad));
    CHECK(spectra::unpackRtaConfig(spectra::kRtaInvalidConfig).fftSize == 8192);

    // IEC 1/3-octave band edges around 1 kHz.
    CHECK_NEAR(spectra::RtaAnalyzer::bandLowerEdge(1000.0, 3), 890.8987, 0.01);
    CHECK_NEAR(spectra::RtaAnalyzer::bandUpperEdge(1000.0, 3), 1122.462, 0.01);
    CHECK_NEAR(spectra::RtaAnalyzer::bandUpperEdge(1000.0, 1), 1414.21356, 0.01);
}

void testToneAccuracyAndBandLevel() {
    auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
    const spectra::RtaConfig config = baseConfig();
    const std::uint32_t packed = spectra::packRtaConfig(config);
    const auto tone = makeSine(8192, 1.0, 3000.0);
    feed(*analyzer, tone, 48000, packed);
    const spectra::RtaFrame frame = latestFrame(*analyzer);

    CHECK(frame.sequence == 1);
    CHECK(frame.sampleRate == 48000);
    CHECK(frame.fftSize == 8192);
    CHECK(frame.hopSize == 4096);
    CHECK(frame.binCount == 4095);
    CHECK_NEAR(frame.binSpacingHz, 48000.0 / 8192.0, 1e-5);
    CHECK_NEAR(frame.enbw, 1.5, 1e-4);
    CHECK(frame.peakHoldEnabled == 1);
    CHECK(frame.bandFraction == 3);
    CHECK(frame.bandCount >= 25);

    // 3 kHz is exactly bin 512 for 8192 @ 48 kHz. A full-scale sine has RMS -3.0103 dBFS.
    const std::size_t peak = peakBinIndex(frame);
    CHECK(peak == 511);
    CHECK_NEAR(frame.spectrumDb[peak], -3.0103, 0.10);
    CHECK(frame.spectrumDb[peak + 1] < frame.spectrumDb[peak] - 5.5);
    CHECK(frame.spectrumDb[peak + 2] < frame.spectrumDb[peak] - 20.0);
    CHECK_NEAR(frame.peakHoldDb[peak], frame.spectrumDb[peak], 0.001);
    CHECK(frame.spectrumDb[0] < -80.0f);

    // The fractional-octave band containing the tone must preserve its RMS power.
    const int band = peakBandIndex(frame);
    CHECK(band >= 0);
    CHECK(frame.bandCentreHz[band] > 2800.0f);
    CHECK(frame.bandCentreHz[band] < 3600.0f);
    CHECK_NEAR(frame.bandDb[band], -3.0103, 0.18);

    // Tone-calibrated bins are PSD * ENBW. Dividing their summed power by ENBW recovers total
    // mean-square power (0.5 for a unit amplitude sine).
    double powerSum = 0.0;
    for (std::uint32_t i = 480; i < 545; ++i) {
        powerSum += std::pow(10.0, static_cast<double>(frame.spectrumDb[i]) / 10.0);
    }
    CHECK_NEAR(powerSum / static_cast<double>(frame.enbw), 0.5, 0.003);
}

void testEveryFftSizeUsesTheCorrectPlan() {
    for (const std::uint32_t fftSize : {2048u, 4096u, 8192u, 16384u}) {
        spectra::RtaConfig config = baseConfig();
        config.fftSize = fftSize;
        config.peakHold = false;
        config.averagingMillis = 0;
        auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
        const double frequency = 300.0 * 48000.0 / static_cast<double>(fftSize);
        feed(*analyzer, makeSine(fftSize, 1.0, frequency), 48000,
             spectra::packRtaConfig(config));
        const spectra::RtaFrame frame = latestFrame(*analyzer);
        CHECK(frame.sequence == 1);
        CHECK(frame.fftSize == fftSize);
        CHECK(frame.binCount == fftSize / 2 - 1);
        CHECK(frame.hopSize == fftSize / 2);
        CHECK(peakBinIndex(frame) == 299);
        CHECK_NEAR(frame.spectrumDb[299], -3.0103, 0.12);
        CHECK_NEAR(frame.enbw, 1.5, 1e-4);
        CHECK_NEAR(frame.binSpacingHz, 48000.0 / static_cast<double>(fftSize), 1e-5);
    }
}

void testBandCountsAndResolutionHonesty() {
    const std::vector<float> zeroBlock(16384, 0.0f);
    std::uint32_t counts[5] = {};
    std::size_t index = 0;
    for (const std::uint32_t fraction : {1u, 3u, 6u, 12u, 24u}) {
        spectra::RtaConfig config = baseConfig();
        config.bandFraction = fraction;
        auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
        feed(*analyzer, zeroBlock, 48000, spectra::packRtaConfig(config));
        const spectra::RtaFrame frame = latestFrame(*analyzer);
        CHECK(frame.bandCount > 0);
        CHECK(frame.bandCount <= spectra::kRtaMaxBands);
        counts[index++] = frame.bandCount;
        float previousCentre = 0.0f;
        for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
            const double centre = frame.bandCentreHz[i];
            const double lower = spectra::RtaAnalyzer::bandLowerEdge(centre, fraction);
            const double upper = spectra::RtaAnalyzer::bandUpperEdge(centre, fraction);
            CHECK(centre > previousCentre);
            previousCentre = static_cast<float>(centre);
            CHECK(centre <= 20000.0 + 1e-3);
            CHECK(lower >= 20.0 - 1e-6);
            CHECK(upper <= 24000.0 * 0.98 + 1e-6);
            CHECK(upper - lower >= static_cast<double>(frame.binSpacingHz) - 1e-6);
            CHECK_NEAR(frame.bandDb[i], spectra::kRtaFloorDb, 1e-5);
        }
    }
    CHECK(counts[0] < counts[1]);
    CHECK(counts[1] < counts[2]);
    CHECK(counts[2] < counts[3]);
    CHECK(counts[3] < counts[4]);
    CHECK(counts[0] == 10);  // 31.5 Hz ... 16 kHz full-octave bands resolved at 8192/48k

    // At 2048-point resolution, 1/24-octave bands narrower than a 23.44 Hz FFT bin are omitted.
    spectra::RtaConfig fineConfig = baseConfig();
    fineConfig.fftSize = 2048;
    fineConfig.bandFraction = 24;
    auto coarse = std::make_unique<spectra::RtaAnalyzer>();
    feed(*coarse, zeroBlock, 48000, spectra::packRtaConfig(fineConfig));
    const spectra::RtaFrame coarseFrame = latestFrame(*coarse);
    CHECK(coarseFrame.bandCount < counts[4]);
    CHECK(coarseFrame.bandCount > 0);
    const double firstCentre = coarseFrame.bandCentreHz[0];
    CHECK(spectra::RtaAnalyzer::bandUpperEdge(firstCentre, 24) -
              spectra::RtaAnalyzer::bandLowerEdge(firstCentre, 24) >=
          static_cast<double>(coarseFrame.binSpacingHz) - 1e-6);

    spectra::RtaConfig longConfig = baseConfig();
    longConfig.fftSize = 16384;
    longConfig.bandFraction = 24;
    auto fine = std::make_unique<spectra::RtaAnalyzer>();
    feed(*fine, zeroBlock, 48000, spectra::packRtaConfig(longConfig));
    const spectra::RtaFrame fineFrame = latestFrame(*fine);
    CHECK(fineFrame.bandCount > coarseFrame.bandCount);
    CHECK(fineFrame.bandCount > 160);
    CHECK(fineFrame.bandCount <= spectra::kRtaMaxBands);
}

void testSilenceFloorAndInvalidSamples() {
    auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
    spectra::RtaConfig config = baseConfig();
    config.fftSize = 4096;
    const std::uint32_t packed = spectra::packRtaConfig(config);
    std::vector<float> invalid(4096, std::numeric_limits<float>::quiet_NaN());
    for (std::size_t i = 0; i < invalid.size(); i += 17) {
        invalid[i] = std::numeric_limits<float>::infinity();
    }
    feed(*analyzer, invalid, 48000, packed);
    const spectra::RtaFrame frame = latestFrame(*analyzer);
    CHECK(frame.sequence == 1);
    CHECK(frame.binCount == 2047);
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        CHECK(frame.spectrumDb[i] == spectra::kRtaFloorDb);
        CHECK(frame.peakHoldDb[i] == spectra::kRtaFloorDb);
    }
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        CHECK(frame.bandDb[i] == spectra::kRtaFloorDb);
        CHECK(frame.bandPeakDb[i] == spectra::kRtaFloorDb);
    }
}

void testBroadbandBandCalibration() {
    spectra::RtaConfig config = baseConfig();
    config.averagingMillis = 500;
    config.peakHold = false;
    auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
    const std::uint32_t packed = spectra::packRtaConfig(config);
    constexpr double kAmplitude = 0.5;
    std::uint32_t state = 0x12345678u;
    auto nextNoise = [&]() {
        state ^= state << 13;
        state ^= state >> 17;
        state ^= state << 5;
        return static_cast<float>(
            kAmplitude * (2.0 * static_cast<double>(state) / 4294967296.0 - 1.0));
    };
    auto makeNoise = [&](std::uint32_t count) {
        std::vector<float> samples(count);
        for (auto& sample : samples) sample = nextNoise();
        return samples;
    };

    feed(*analyzer, makeNoise(8192), 48000, packed);
    for (int i = 0; i < 90; ++i) {
        feed(*analyzer, makeNoise(4096), 48000, packed);
    }
    const spectra::RtaFrame frame = latestFrame(*analyzer);
    CHECK(frame.sequence >= 91);
    CHECK(frame.peakHoldEnabled == 0);
    int band = -1;
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        if (frame.bandCentreHz[i] > 990.0f && frame.bandCentreHz[i] < 1010.0f) band = static_cast<int>(i);
    }
    CHECK(band >= 0);
    if (band >= 0) {
        // Uniform noise of amplitude 0.5 has variance (0.5^2)/3. A 1/3-octave band centered on
        // 1 kHz carries bandwidth/Nyquist of the total power. Expected level ~= -30.95 dBFS.
        const double variance = (kAmplitude * kAmplitude) / 3.0;
        const double width = 1000.0 * (std::pow(2.0, 1.0 / 6.0) - std::pow(2.0, -1.0 / 6.0));
        const double expected = 10.0 * std::log10(variance * width / 24000.0);
        CHECK_NEAR(frame.bandDb[band], expected, 0.8);
    }
}

void testExponentialAveragingMatchesPowerRecurrence() {
    spectra::RtaConfig averaged = baseConfig();
    averaged.fftSize = 4096;
    averaged.averagingMillis = 500;
    averaged.peakHold = false;
    spectra::RtaConfig instant = averaged;
    instant.averagingMillis = 0;
    auto avg = std::make_unique<spectra::RtaAnalyzer>();
    auto ref = std::make_unique<spectra::RtaAnalyzer>();
    const std::uint32_t avgPacked = spectra::packRtaConfig(averaged);
    const std::uint32_t refPacked = spectra::packRtaConfig(instant);
    const std::uint32_t hop = 2048;

    feed(*avg, makeSine(4096, 1.0, 3000.0), 48000, avgPacked);
    feed(*ref, makeSine(4096, 1.0, 3000.0), 48000, refPacked);
    spectra::RtaFrame avgFrame = latestFrame(*avg);
    spectra::RtaFrame refFrame = latestFrame(*ref);
    const std::size_t target = peakBinIndex(refFrame);
    const float targetHz = static_cast<float>(target + 1) * refFrame.binSpacingHz;
    CHECK_NEAR(targetHz, 3000.0, 12.0);
    double expectedPower = std::pow(10.0, static_cast<double>(avgFrame.spectrumDb[target]) / 10.0);
    CHECK_NEAR(avgFrame.spectrumDb[target], refFrame.spectrumDb[target], 0.001);

    const double hopSeconds = static_cast<double>(hop) / 48000.0;
    const double alpha = 1.0 - std::exp(-hopSeconds / 0.5);
    std::uint64_t startFrame = 4096;
    bool sawChange = false;
    for (int i = 0; i < 12; ++i) {
        std::vector<float> chunk;
        if (i % 2 == 0) {
            chunk.assign(hop, 0.0f);  // silence hop
        } else {
            chunk = makeSine(hop, 1.0, 3000.0, startFrame);
        }
        startFrame += hop;
        feed(*avg, chunk, 48000, avgPacked);
        feed(*ref, chunk, 48000, refPacked);
        avgFrame = latestFrame(*avg);
        refFrame = latestFrame(*ref);
        const double instantPower = std::pow(10.0, static_cast<double>(refFrame.spectrumDb[target]) / 10.0);
        expectedPower += alpha * (instantPower - expectedPower);
        const double actualPower = std::pow(10.0, static_cast<double>(avgFrame.spectrumDb[target]) / 10.0);
        CHECK_NEAR(10.0 * std::log10(actualPower), 10.0 * std::log10(expectedPower), 0.06);
        if (std::fabs(avgFrame.spectrumDb[target] - refFrame.spectrumDb[target]) > 0.5f) sawChange = true;
    }
    CHECK(sawChange);
}

void testPeakHoldDecayAndReset() {
    spectra::RtaConfig config = baseConfig();
    config.fftSize = 4096;
    config.averagingMillis = 0;
    config.peakHold = true;
    const std::uint32_t packed = spectra::packRtaConfig(config);
    auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
    feed(*analyzer, makeSine(4096, 1.0, 3000.0), 48000, packed);
    spectra::RtaFrame first = latestFrame(*analyzer);
    const std::size_t target = peakBinIndex(first);
    CHECK(first.peakHoldEnabled == 1);
    CHECK_NEAR(first.peakHoldDb[target], first.spectrumDb[target], 0.001);

    std::vector<float> zeros(2048, 0.0f);
    feed(*analyzer, zeros, 48000, packed);
    spectra::RtaFrame second = latestFrame(*analyzer);
    CHECK(second.sequence == 2);
    const double decay = spectra::kRtaPeakHoldDecayDbPerSecond * (2048.0 / 48000.0);
    CHECK_NEAR(second.peakHoldDb[target], first.peakHoldDb[target] - decay, 0.03);
    CHECK(second.peakHoldDb[target] >= second.spectrumDb[target]);
    for (std::uint32_t band = 0; band < second.bandCount; ++band) {
        CHECK(second.bandPeakDb[band] >= second.bandDb[band] - 1e-4f);
    }

    analyzer->requestPeakHoldReset();
    feed(*analyzer, std::vector<float>(2048, 0.0f), 48000, packed);
    spectra::RtaFrame third = latestFrame(*analyzer);
    CHECK(third.sequence == 3);
    CHECK(third.peakHoldDb[target] == third.spectrumDb[target]);
    CHECK(third.peakHoldDb[target] <= spectra::kRtaFloorDb);
}

void testWeightingReferences() {
    // Published IEC 61672 reference values: A(1k)=0 dB, A(100)=-19.1 dB, C(100)=-0.3 dB.
    auto analyzer = std::make_unique<spectra::RtaAnalyzer>();
    const auto sine1k = makeSine(8192, 1.0, 996.09375);  // bin 170 at 48k/8192
    const auto sine100 = makeSine(8192, 1.0, 99.609375);  // bin 17
    for (const auto weighting : {spectra::RtaWeighting::Z, spectra::RtaWeighting::A,
                                  spectra::RtaWeighting::C}) {
        spectra::RtaConfig config = baseConfig();
        config.weighting = weighting;
        config.peakHold = false;
        const std::uint32_t packed = spectra::packRtaConfig(config);
        analyzer = std::make_unique<spectra::RtaAnalyzer>();
        feed(*analyzer, sine1k, 48000, packed);
        spectra::RtaFrame at1k = latestFrame(*analyzer);
        analyzer = std::make_unique<spectra::RtaAnalyzer>();
        feed(*analyzer, sine100, 48000, packed);
        spectra::RtaFrame at100 = latestFrame(*analyzer);
        const double level1k = at1k.spectrumDb[peakBinIndex(at1k)];
        const double level100 = at100.spectrumDb[peakBinIndex(at100)];
        if (weighting == spectra::RtaWeighting::Z) {
            CHECK_NEAR(level1k, -3.0103, 0.12);
            CHECK_NEAR(level100, -3.0103, 0.12);
        } else if (weighting == spectra::RtaWeighting::A) {
            CHECK_NEAR(level1k, -3.0103, 0.12);
            CHECK_NEAR(level100, -3.0103 - 19.14, 0.25);
        } else {
            CHECK_NEAR(level1k, -3.0103, 0.12);
            CHECK_NEAR(level100, -3.0103 - 0.30, 0.25);
        }
    }
}

void testEngineCoreIntegrationAndReconfiguration() {
    auto core = std::make_unique<spectra::EngineCore>();
    spectra::RtaConfig config = baseConfig();
    config.fftSize = 4096;
    config.averagingMillis = 0;
    CHECK(core->configureRta(config));
    spectra::RtaConfig invalid{};
    invalid.fftSize = 1234;
    CHECK(!core->configureRta(invalid));

    spectra::AudioFormat format{};
    format.sampleRate = 48000;
    format.channelCount = 1;
    format.framesPerBurst = 240;
    core->beginRunning(format);
    auto tone = makeSine(4096, 1.0, 3000.0);
    for (std::uint32_t offset = 0; offset < tone.size(); offset += 240) {
        const std::uint32_t frames = std::min<std::uint32_t>(240, static_cast<std::uint32_t>(tone.size() - offset));
        core->processInput(tone.data() + offset, frames, 1, 48000);
    }
    auto frame = std::make_unique<spectra::RtaFrame>();
    core->rtaFrame(*frame);
    CHECK(frame->sequence > 0);
    CHECK(frame->fftSize == 4096);
    CHECK(frame->binCount == 2047);
    CHECK(frame->sampleRate == 48000);
    CHECK_NEAR(frame->spectrumDb[peakBinIndex(*frame)], -3.0103, 0.25);
    CHECK_NEAR(static_cast<double>(frame->bandPeakDb[peakBandIndex(*frame)]),
               static_cast<double>(frame->bandDb[peakBandIndex(*frame)]), 0.01);

    // Live reconfiguration: takes effect on the audio thread and resets the frame sequence.
    spectra::RtaConfig longer = config;
    longer.fftSize = 8192;
    longer.bandFraction = 6;
    longer.weighting = spectra::RtaWeighting::A;
    CHECK(core->configureRta(longer));
    const auto block = makeSine(240, 1.0, 1000.0);
    core->processInput(block.data(), 240, 1, 48000);
    core->rtaFrame(*frame);
    CHECK(frame->sequence == 0);

    std::vector<float> more(16384, 0.0f);
    for (std::uint32_t offset = 0; offset < more.size(); offset += 256) {
        core->processInput(more.data() + offset, 256, 1, 48000);
    }
    core->rtaFrame(*frame);
    CHECK(frame->sequence > 0);
    CHECK(frame->fftSize == 8192);
    CHECK(frame->bandFraction == 6);
    CHECK(frame->weighting == static_cast<std::uint32_t>(spectra::RtaWeighting::A));
    CHECK(frame->binCount == 4095);

    core->markStopped();
    core->rtaFrame(*frame);
    CHECK(frame->sequence == 0);
}

}  // namespace

int main() {
    std::cout << "[ RUN  ] rta config packing and validation\n";
    testConfigPackAndValidation();
    std::cout << "[ RUN  ] rta tone accuracy and band level\n";
    testToneAccuracyAndBandLevel();
    std::cout << "[ RUN  ] rta every FFT size uses the correct plan\n";
    testEveryFftSizeUsesTheCorrectPlan();
    std::cout << "[ RUN  ] rta band counts and resolution\n";
    testBandCountsAndResolutionHonesty();
    std::cout << "[ RUN  ] rta silence floor and invalid samples\n";
    testSilenceFloorAndInvalidSamples();
    std::cout << "[ RUN  ] rta broadband band calibration\n";
    testBroadbandBandCalibration();
    std::cout << "[ RUN  ] rta exponential averaging recurrence\n";
    testExponentialAveragingMatchesPowerRecurrence();
    std::cout << "[ RUN  ] rta peak hold decay and reset\n";
    testPeakHoldDecayAndReset();
    std::cout << "[ RUN  ] rta weighting references\n";
    testWeightingReferences();
    std::cout << "[ RUN  ] rta engine core integration\n";
    testEngineCoreIntegrationAndReconfiguration();
    if (g_failures == 0) {
        std::cout << "[ DONE ] All RTA tests passed.\n";
        return 0;
    }
    std::cerr << g_failures << " RTA test assertion(s) failed.\n";
    return 1;
}
