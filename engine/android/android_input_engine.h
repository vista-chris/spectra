#pragma once

#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <thread>

#include <oboe/Oboe.h>

#include "spectra/engine_core.hpp"
#include "spectra/transfer_analyzer.hpp"

/**
 * Android input adapter around the platform-neutral spectra::EngineCore.
 *
 * Real-time path: Oboe -> onAudioReady -> EngineCore::processInput -> TripleBuffer.
 * Control path: JNI/control thread -> start/stop/requestRestart -> supervisor thread.
 * The Oboe data callback never takes a mutex, allocates, logs, or touches Kotlin/JNI.
 */
class AndroidInputEngine final : public oboe::AudioStreamDataCallback,
                                 public oboe::AudioStreamErrorCallback {
public:
    AndroidInputEngine();
    ~AndroidInputEngine() override;

    AndroidInputEngine(const AndroidInputEngine&) = delete;
    AndroidInputEngine& operator=(const AndroidInputEngine&) = delete;

    /**
     * Opens and starts the preferred input stream. requestedDeviceId is an Android input
     * AudioDeviceInfo ID, or 0 to let Android choose. A positive ID that cannot be opened falls
     * back to Android's default input rather than leaving the meter silent.
     */
    bool start(std::int32_t preferredSampleRate,
               std::int32_t requestedDeviceId = 0,
               std::int32_t preferredChannels = 1);

    /** Stops the stream and returns to Idle. Safe to call when already stopped. */
    void stop();

    /** Asynchronously reconnect after a route change; no-op when monitoring is off. */
    void requestRestart();

    /** Single-reader: copy the newest telemetry snapshot. Never blocks the audio thread. */
    spectra::EngineTelemetry telemetry() noexcept;

    /** Select RTA settings (applied by the audio callback on its next block). */
    bool configureRta(const spectra::RtaConfig& config) noexcept;

    /** Single-reader: copy the newest RTA frame. Empty frames have sequence 0. */
    bool rtaFrame(spectra::RtaFrame& out) noexcept;

    /** Thread-safe request to restart peak-hold accumulation at the next computed frame. */
    void resetRtaPeakHold() noexcept;

    /** Single-reader: copy the newest SPL detector frame (dBFS levels for Z/A/C). */
    bool splFrame(spectra::SplFrame& out) noexcept;

    /** Thread-safe request to begin a fresh SPL measurement interval (Leq/extrema/peak/time). */
    void resetSplMeasurement() noexcept;

    /** Select dual-channel transfer-function settings (atomic; applied on the audio thread). */
    bool configureTransfer(const spectra::TransferConfig& config) noexcept;

    /** Single-reader: copy the newest transfer-function frame. Empty frames have sequence 0. */
    bool transferFrame(spectra::TransferFrame& out) noexcept;

    /** Thread-safe request to clear transfer averaging and re-estimate alignment. */
    void resetTransfer() noexcept;

    std::string lastErrorText() noexcept;

    static std::string buildInfo();

private:
    struct Attempt {
        oboe::SharingMode sharingMode;
        oboe::PerformanceMode performanceMode;
        oboe::InputPreset inputPreset;
    };

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* audioStream,
                                         void* audioData,
                                         std::int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

    bool openAndStartLocked(std::int32_t preferredSampleRate, std::int32_t deviceId);
    void closeStreamLocked();
    void supervisorLoop();

    std::mutex controlMutex_;
    std::condition_variable controlSignal_;
    std::thread supervisor_;
    bool supervisorExit_ = false;
    bool wantRunning_ = false;

    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<oboe::AudioStream*> activeStreamRaw_{nullptr};
    std::atomic<bool> restartRequested_{false};
    std::atomic<bool> streamErrorPending_{false};
    std::atomic<std::int32_t> streamErrorCode_{0};
    std::atomic<std::uint32_t> activeChannels_{0};
    std::atomic<std::uint32_t> activeSampleRate_{0};
    std::int32_t lastOpenError_ = 0;
    std::int32_t requestedDeviceId_ = 0;
    std::int32_t requestedChannels_ = 1;

    // Only the single JNI reader calls telemetry(); the core enforces writer serialization.
    spectra::EngineCore core_;
    spectra::TransferAnalyzer transferAnalyzer_{};
    std::atomic<std::uint32_t> pendingTransferConfig_{
        spectra::packTransferConfig(spectra::TransferConfig{})};
};
