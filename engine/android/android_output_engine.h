#pragma once

#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <thread>

#include <oboe/Oboe.h>

#include "spectra/signal_generator.hpp"
#include "spectra/triple_buffer.hpp"

/**
 * Phase 4 telemetry. State uses the same numeric EngineState values as the input engine, but this
 * is a separate output lifecycle and a separate Oboe stream.
 */
struct GeneratorTelemetry {
    std::uint64_t sequence = 0;
    std::uint32_t state = 0;  // spectra::EngineState numeric value
    std::uint32_t sampleRate = 0;
    std::uint32_t channelCount = 0;
    std::uint32_t framesPerBurst = 0;
    std::uint32_t callbackFrames = 0;
    std::uint64_t framesRendered = 0;
    std::uint64_t elapsedMillis = 0;
    std::uint32_t xRuns = 0;
    std::int32_t errorCode = 0;
    std::uint32_t restartCount = 0;
    std::uint32_t exclusive = 0;
    std::int32_t deviceId = 0;
    std::uint32_t signalActive = 0;
    std::uint32_t clippedSamples = 0;
    float peakDb = -120.0f;
    float rmsDb = -120.0f;
};

/**
 * Android output adapter for the platform-neutral spectra::SignalGenerator.
 *
 * The Oboe output callback owns SignalGenerator. Control calls serialize under controlMutex_;
 * settings reach the callback through a single-writer/single-reader TripleBuffer. Stop requests
 * are atomics consumed by the callback, which fades to silence before the supervisor/control
 * closes the stream. No mutex/allocation/log/JNI is used in the real-time callback.
 */
class AndroidOutputEngine final : public oboe::AudioStreamDataCallback,
                                  public oboe::AudioStreamErrorCallback {
public:
    AndroidOutputEngine();
    ~AndroidOutputEngine() override;

    AndroidOutputEngine(const AndroidOutputEngine&) = delete;
    AndroidOutputEngine& operator=(const AndroidOutputEngine&) = delete;

    /** Open the selected output (0 = Android default) and begin with a soft fade-in. */
    bool start(std::int32_t preferredSampleRate, std::int32_t deviceId,
               const spectra::SignalSettings& settings);

    /** Fade out (when callbacks are live), close the output, and return to Idle. */
    void stop();

    /** Apply validated settings to the next callback without reopening the stream. */
    bool configure(const spectra::SignalSettings& settings) noexcept;

    /** Ask the supervisor to fade/reopen after a route or device change. */
    void requestRestart() noexcept;

    /** Single-reader: copy the newest output telemetry snapshot. Never blocks the audio thread. */
    GeneratorTelemetry telemetry() noexcept;

    std::string lastErrorText() noexcept;

    static std::string buildInfo();

private:
    struct Attempt {
        oboe::SharingMode sharingMode;
        oboe::PerformanceMode performanceMode;
        std::int32_t channelCount;
    };

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* audioStream, void* audioData,
                                          std::int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

    void beginStartingLocked(bool freshSession) noexcept;
    bool openAndStartLocked(std::int32_t preferredSampleRate, std::int32_t deviceId);
    void closeStreamLocked();
    void markIdleLocked() noexcept;
    void markErrorLocked(std::int32_t errorCode) noexcept;
    void waitForFadeThenCloseLocked(std::chrono::milliseconds timeout);
    void supervisorLoop();
    void fillTelemetry(GeneratorTelemetry& out) noexcept;
    void publishFromControl() noexcept;
    void publishFromAudio() noexcept;

    std::mutex controlMutex_;
    std::condition_variable controlSignal_;
    std::thread supervisor_;
    bool supervisorExit_ = false;
    bool wantRunning_ = false;
    std::int32_t preferredSampleRate_ = 48000;
    std::int32_t selectedDeviceId_ = 0;

    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<oboe::AudioStream*> activeStreamRaw_{nullptr};
    std::atomic<bool> restartRequested_{false};
    std::atomic<bool> streamErrorPending_{false};
    std::atomic<std::int32_t> streamErrorCode_{0};
    std::atomic<bool> stopRequested_{false};
    std::atomic<bool> silenceReached_{false};
    std::atomic<bool> generatorResetRequested_{true};
    std::atomic<std::uint32_t> activeChannels_{0};
    std::atomic<std::uint32_t> activeSampleRate_{0};
    std::int32_t lastOpenError_ = 0;

    // Audio-callback-owned generator; reset/apply/process are only invoked from the callback.
    spectra::SignalGenerator generator_{};
    // control thread is the writer; audio callback is the reader.
    spectra::TripleBuffer<spectra::SignalSettings> signalMailbox_{};

    // Telemetry fields are atomics so the controller can reset them only when no callback runs.
    std::atomic<std::uint32_t> state_{0};
    std::atomic<std::uint32_t> sampleRate_{0};
    std::atomic<std::uint32_t> channelCount_{0};
    std::atomic<std::uint32_t> framesPerBurst_{0};
    std::atomic<std::uint32_t> callbackFrames_{0};
    std::atomic<std::uint64_t> framesRendered_{0};
    std::atomic<std::uint32_t> xRuns_{0};
    std::atomic<std::int32_t> errorCode_{0};
    std::atomic<std::uint32_t> restartCount_{0};
    std::atomic<std::uint32_t> exclusive_{0};
    std::atomic<std::int32_t> deviceId_{0};
    std::atomic<std::uint32_t> signalActive_{0};
    std::atomic<std::uint32_t> clippedSamples_{0};
    std::atomic<float> peakDb_{-120.0f};
    std::atomic<float> rmsDb_{-120.0f};

    // Audio-thread-owned cumulative measurements since the current stream opened. The control
    // thread only resets these before requestStart()/after the stream has been closed.
    double accumulatedPeak_ = 0.0;
    double accumulatedEnergy_ = 0.0;
    std::uint64_t accumulatedSamples_ = 0;

    spectra::TripleBuffer<GeneratorTelemetry> telemetryBuffer_{};
    GeneratorTelemetry lastTelemetry_{};
    std::uint64_t sequence_ = 0;
};
