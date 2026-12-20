#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <limits>
#include <string>
#include <thread>
#include <vector>

#include "spectra/audio_format.hpp"
#include "spectra/engine_core.hpp"
#include "spectra/level_analyzer.hpp"
#include "spectra/triple_buffer.hpp"
#include "spectra/version.hpp"

namespace {

int g_failures = 0;

void reportFailure(const char* expression, const char* file, int line, const std::string& detail) {
    ++g_failures;
    std::cerr << "FAIL " << file << ":" << line << "  " << expression;
    if (!detail.empty()) {
        std::cerr << "  [" << detail << "]";
    }
    std::cerr << "\n";
}

#define CHECK(expression)                                                           \
    do {                                                                            \
        if (!(expression)) {                                                        \
            reportFailure(#expression, __FILE__, __LINE__, std::string{});          \
        }                                                                           \
    } while (false)

#define CHECK_NEAR(actual, expected, tolerance)                                     \
    do {                                                                            \
        const double actualValue = static_cast<double>(actual);                     \
        const double expectedValue = static_cast<double>(expected);                 \
        if (!(std::fabs(actualValue - expectedValue) <= (tolerance))) {             \
            reportFailure(#actual " ~= " #expected, __FILE__, __LINE__,             \
                          std::to_string(actualValue) + " vs " +                    \
                              std::to_string(expectedValue));                       \
        }                                                                           \
    } while (false)

double makeSineRms() {
    return 20.0 * std::log10(1.0 / std::sqrt(2.0));
}

std::vector<float> makeSine(std::uint32_t frames, double amplitude, double frequency, double rate,
                            double phaseOffset = 0.0) {
    constexpr double kTwoPi = 6.28318530717958647692;
    std::vector<float> samples(frames);
    for (std::uint32_t i = 0; i < frames; ++i) {
        const double t = static_cast<double>(i) / rate;
        samples[i] = static_cast<float>(amplitude * std::sin(kTwoPi * frequency * t + phaseOffset));
    }
    return samples;
}

void testTripleBufferBasics() {
    spectra::TripleBuffer<int> buffer(7);
    int value = 0;

    CHECK(!buffer.consume(value));
    CHECK(!buffer.loadLatest(value));
    CHECK(value == 7);

    buffer.publish(11);
    CHECK(buffer.consume(value));
    CHECK(value == 11);
    CHECK(!buffer.consume(value));

    buffer.publish(21);
    buffer.publish(22);
    buffer.publish(23);
    CHECK(buffer.consume(value));
    CHECK(value == 23);
    CHECK(!buffer.consume(value));

    CHECK(!buffer.loadLatest(value));  // nothing new: reader keeps its previous value
    CHECK(value == 23);
    buffer.publish(31);
    CHECK(buffer.loadLatest(value));
    CHECK(value == 31);
    CHECK(!buffer.loadLatest(value));
    CHECK(value == 31);
}

struct ConcurrentSnapshot {
    std::uint64_t sequence = 0;
    std::uint64_t checksum = 0;
    std::uint64_t complement = 0;
};

void testTripleBufferSingleReaderSingleWriter() {
    constexpr std::uint64_t kUpdates = 400000;
    spectra::TripleBuffer<ConcurrentSnapshot> buffer;
    std::atomic<bool> writerDone{false};
    std::uint64_t lastSequence = 0;
    std::uint64_t consumed = 0;
    bool torn = false;
    bool regressed = false;

    std::thread writer([&]() {
        for (std::uint64_t i = 1; i <= kUpdates; ++i) {
            ConcurrentSnapshot snapshot{};
            snapshot.sequence = i;
            snapshot.checksum = i * 6364136223846793005ULL + 1442695040888963407ULL;
            snapshot.complement = ~snapshot.checksum;
            buffer.publish(snapshot);
        }
        writerDone.store(true, std::memory_order_release);
    });

    auto drain = [&]() {
        ConcurrentSnapshot snapshot{};
        while (buffer.consume(snapshot)) {
            ++consumed;
            if (snapshot.checksum + snapshot.complement != ~std::uint64_t{0} ||
                snapshot.sequence == 0) {
                torn = true;
            }
            if (snapshot.sequence < lastSequence) {
                regressed = true;
            }
            lastSequence = snapshot.sequence;
        }
    };

    // Every snapshot must be self-consistent; values may be skipped, never corrupted.
    while (!writerDone.load(std::memory_order_acquire)) {
        drain();
        std::this_thread::yield();
    }
    writer.join();
    drain();

    std::cout << "  concurrent telemetry: " << consumed << " snapshots consumed from " << kUpdates
              << " updates\n";
    CHECK(!torn);
    CHECK(!regressed);
    CHECK(consumed > 0);
    CHECK(consumed <= kUpdates);
}

void testLevelAnalyzerSilenceAndSine() {
    spectra::LevelAnalyzer analyzer;
    std::vector<float> silence(960, 0.0f);
    auto silenceReadings = analyzer.process(silence.data(), 960, 1, 48000);
    CHECK_NEAR(silenceReadings.peakDb, -120.0, 1e-6);
    CHECK_NEAR(silenceReadings.rmsDb, -120.0, 1e-6);

    analyzer.reset();
    const auto sine = makeSine(4800, 1.0, 1000.0, 48000.0);
    auto readings = analyzer.process(sine.data(), 4800, 1, 48000);
    CHECK_NEAR(readings.peakDb, 0.0, 1e-3);
    CHECK_NEAR(readings.rmsDb, makeSineRms(), 2e-3);

    // RMS should be independent of sample phase for an integer number of cycles.
    analyzer.reset();
    const auto shifted = makeSine(4800, 1.0, 1000.0, 48000.0, 0.73);
    readings = analyzer.process(shifted.data(), 4800, 1, 48000);
    // A phase-shifted block may not land exactly on a crest; RMS must remain phase-independent.
    CHECK_NEAR(readings.peakDb, 0.0, 0.02);
    CHECK_NEAR(readings.rmsDb, makeSineRms(), 1e-3);
}

void testLevelAnalyzerStereoAndInvalidSamples() {
    spectra::LevelAnalyzer analyzer;
    // Two channels, constant 0.5 and -0.5 -> each has amplitude 0.5, peak and RMS -6.0206 dBFS.
    std::vector<float> stereo(1024);
    for (std::size_t i = 0; i < stereo.size(); i += 2) {
        stereo[i] = 0.5f;
        stereo[i + 1] = -0.5f;
    }
    auto readings = analyzer.process(stereo.data(), 512, 2, 48000);
    CHECK_NEAR(readings.peakDb, -6.0205999, 1e-4);
    CHECK_NEAR(readings.rmsDb, -6.0205999, 1e-4);

    // Non-finite samples are ignored rather than poisoning the meter.
    analyzer.reset();
    std::vector<float> dirty = {
        std::numeric_limits<float>::quiet_NaN(), 0.5f,
        std::numeric_limits<float>::infinity(), 0.5f,
    };
    readings = analyzer.process(dirty.data(), 1, 4, 48000);
    CHECK_NEAR(readings.peakDb, -6.0205999, 1e-4);
    CHECK_NEAR(readings.rmsDb, -6.0205999, 1e-4);

    // Zero-frame / zero-rate calls leave the previous reading untouched.
    const auto before = analyzer.current();
    const auto unchanged = analyzer.process(stereo.data(), 0, 2, 48000);
    CHECK_NEAR(unchanged.peakDb, before.peakDb, 1e-9);
    CHECK_NEAR(unchanged.rmsDb, before.rmsDb, 1e-9);
}

void testLevelAnalyzerBallistics() {
    spectra::LevelAnalyzer analyzer{spectra::LevelAnalyzerConfig{0.125f, 0.4f}};
    std::vector<float> fullScale(480, 1.0f);  // 10 ms at 48 kHz
    auto first = analyzer.process(fullScale.data(), 480, 1, 48000);
    CHECK_NEAR(first.peakDb, 0.0, 1e-5);
    CHECK_NEAR(first.rmsDb, 0.0, 1e-5);

    std::vector<float> silence(4800, 0.0f);  // 100 ms at 48 kHz
    auto decayed = analyzer.process(silence.data(), 4800, 1, 48000);
    const double expectedPeak = 20.0 * std::log10(std::exp(-0.1 / 0.4));
    const double expectedRms = 10.0 * std::log10(std::exp(-0.1 / 0.125));
    CHECK_NEAR(decayed.peakDb, expectedPeak, 1e-3);
    CHECK_NEAR(decayed.rmsDb, expectedRms, 1e-3);

    // A fresh block after quiet time must be able to attack instantly on the peak meter.
    std::vector<float> shortBurst(48, 0.8f);
    auto attacked = analyzer.process(shortBurst.data(), 48, 1, 48000);
    CHECK_NEAR(attacked.peakDb, 20.0 * std::log10(0.8), 1e-5);
    CHECK(attacked.rmsDb > decayed.rmsDb);
}

spectra::AudioFormat makeFormat() {
    spectra::AudioFormat format{};
    format.sampleRate = 48000;
    format.channelCount = 1;
    format.framesPerBurst = 192;
    format.inputPreset = 9;
    format.exclusive = true;
    format.deviceId = 42;
    return format;
}

void testEngineCoreLifecycleAndTelemetry() {
    using spectra::EngineState;
    spectra::EngineCore core;
    CHECK(core.state() == EngineState::Idle);
    auto telemetry = core.telemetry();
    CHECK(telemetry.state == static_cast<std::uint32_t>(EngineState::Idle));
    CHECK_NEAR(telemetry.peakDb, -120.0, 1e-6);

    core.beginStarting(true);
    CHECK(core.state() == EngineState::Starting);
    telemetry = core.telemetry();
    CHECK(telemetry.state == static_cast<std::uint32_t>(EngineState::Starting));

    core.beginRunning(makeFormat());
    telemetry = core.telemetry();
    CHECK(core.state() == EngineState::Running);
    CHECK(telemetry.state == static_cast<std::uint32_t>(EngineState::Running));
    CHECK(telemetry.sampleRate == 48000);
    CHECK(telemetry.channelCount == 1);
    CHECK(telemetry.framesPerBurst == 192);
    CHECK(telemetry.callbackFrames == 0);
    CHECK(telemetry.exclusive == 1);
    CHECK(telemetry.deviceId == 42);
    CHECK(telemetry.inputPreset == 9);
    CHECK(telemetry.framesCaptured == 0);

    const auto sine = makeSine(480, 0.5, 1000.0, 48000.0);
    core.processInput(sine.data(), 480, 1, 48000);
    telemetry = core.telemetry();
    CHECK(telemetry.framesCaptured == 480);
    CHECK(telemetry.callbackFrames == 480);
    CHECK(telemetry.elapsedMillis == 10);
    CHECK_NEAR(telemetry.peakDb, -6.0205999, 1e-3);
    CHECK_NEAR(telemetry.rmsDb, -9.0308999, 2e-3);

    core.setXRuns(3);
    std::vector<float> silence(480, 0.0f);
    core.processInput(silence.data(), 480, 1, 48000);
    telemetry = core.telemetry();
    CHECK(telemetry.xRuns == 3);
    CHECK(telemetry.framesCaptured == 960);
    CHECK(telemetry.elapsedMillis == 20);
    // Peak hold decays with a 400 ms time constant over this 10 ms block; it does not reset.
    CHECK_NEAR(telemetry.peakDb, -6.0205999 + 20.0 * std::log10(std::exp(-0.01 / 0.4)), 1e-3);

    core.recordRestart();
    core.markError(-899);
    CHECK(core.state() == EngineState::Error);
    telemetry = core.telemetry();
    CHECK(telemetry.state == static_cast<std::uint32_t>(EngineState::Error));
    CHECK(telemetry.errorCode == -899);
    CHECK(telemetry.restartCount == 1);
    // Counters remain as diagnostic context until the reconnect starts a new stream.
    CHECK(telemetry.framesCaptured == 960);
    CHECK(telemetry.sampleRate == 48000);  // last known format remains diagnostic context

    // A reconnect is not a fresh user session: restart count survives.
    core.beginStarting(false);
    telemetry = core.telemetry();
    CHECK(telemetry.restartCount == 1);
    CHECK(telemetry.errorCode == 0);
    core.beginRunning(makeFormat());
    telemetry = core.telemetry();
    CHECK(telemetry.framesCaptured == 0);
    CHECK(telemetry.restartCount == 1);

    core.markStopped();
    telemetry = core.telemetry();
    CHECK(core.state() == EngineState::Idle);
    CHECK(telemetry.state == static_cast<std::uint32_t>(EngineState::Idle));
    CHECK(telemetry.sampleRate == 0);
    CHECK(telemetry.channelCount == 0);
    CHECK(telemetry.framesCaptured == 0);
    CHECK(telemetry.restartCount == 0);
    CHECK_NEAR(telemetry.peakDb, -120.0, 1e-6);
    CHECK_NEAR(telemetry.rmsDb, -120.0, 1e-6);

    core.beginStarting(true);
    telemetry = core.telemetry();
    CHECK(telemetry.restartCount == 0);
}

void testVersionIsExposed() {
    CHECK(std::string(spectra::kVersionString) == "0.13.0");
    CHECK(spectra::kVersionMajor == 0);
    CHECK(spectra::kVersionMinor == 13);
    CHECK(spectra::kVersionPatch == 0);
}

}  // namespace

int main() {
    struct TestCase {
        const char* name;
        void (*run)();
    };
    const TestCase tests[] = {
        {"triple buffer basics", testTripleBufferBasics},
        {"triple buffer single reader / single writer", testTripleBufferSingleReaderSingleWriter},
        {"level analyzer silence and sine", testLevelAnalyzerSilenceAndSine},
        {"level analyzer stereo and invalid samples", testLevelAnalyzerStereoAndInvalidSamples},
        {"level analyzer ballistics", testLevelAnalyzerBallistics},
        {"engine core lifecycle and telemetry", testEngineCoreLifecycleAndTelemetry},
        {"version is exposed", testVersionIsExposed},
    };

    for (const auto& test : tests) {
        std::cout << "[ RUN  ] " << test.name << "\n";
        test.run();
        std::cout << "[ DONE ] " << test.name << "\n";
    }

    if (g_failures == 0) {
        std::cout << "All spectra_core_tests passed.\n";
        return 0;
    }
    std::cerr << g_failures << " check(s) failed.\n";
    return 1;
}
