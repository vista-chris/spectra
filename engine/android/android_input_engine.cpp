#include "android_input_engine.h"

#include <algorithm>
#include <chrono>
#include <iterator>
#include <sstream>

#include <oboe/Version.h>

#include "spectra/version.hpp"

namespace {
constexpr std::int32_t kReconnectAttempts = 3;
constexpr auto kReconnectBackoff = std::chrono::milliseconds(250);
constexpr auto kSupervisorTick = std::chrono::milliseconds(250);

}  // namespace

AndroidInputEngine::AndroidInputEngine() {
    supervisor_ = std::thread([this]() { supervisorLoop(); });
}

AndroidInputEngine::~AndroidInputEngine() {
    {
        std::lock_guard<std::mutex> lock(controlMutex_);
        supervisorExit_ = true;
        wantRunning_ = false;
        restartRequested_.store(false, std::memory_order_release);
        streamErrorPending_.store(false, std::memory_order_release);
        closeStreamLocked();
        core_.markStopped();
    }
    controlSignal_.notify_all();
    if (supervisor_.joinable()) {
        supervisor_.join();
    }
}

bool AndroidInputEngine::start(std::int32_t preferredSampleRate,
                               std::int32_t requestedDeviceId,
                               std::int32_t preferredChannels) {
    std::lock_guard<std::mutex> lock(controlMutex_);

    const std::int32_t desiredDevice = requestedDeviceId > 0 ? requestedDeviceId : 0;
    const std::int32_t desiredChannels = preferredChannels >= 2 ? 2 : 1;
    if (wantRunning_ && core_.state() == spectra::EngineState::Running &&
        requestedDeviceId_ == desiredDevice && requestedChannels_ == desiredChannels) {
        return true;
    }
    if (preferredSampleRate < 8000 || preferredSampleRate > 384000) {
        preferredSampleRate = 48000;
    }

    // Make sure any stale stream cannot publish while the control path resets core state.
    closeStreamLocked();
    restartRequested_.store(false, std::memory_order_release);
    streamErrorPending_.store(false, std::memory_order_release);
    streamErrorCode_.store(0, std::memory_order_release);
    lastOpenError_ = 0;
    requestedDeviceId_ = desiredDevice;
    requestedChannels_ = desiredChannels;
    wantRunning_ = true;
    core_.beginStarting(true);

    if (openAndStartLocked(preferredSampleRate, requestedDeviceId_)) {
        return true;
    }
    // A selected device can disappear between inventory and opening. Fall back to Android's
    // default input so measurement still starts; telemetry reports the device actually opened.
    if (requestedDeviceId_ > 0 &&
        openAndStartLocked(preferredSampleRate, 0)) {
        return true;
    }

    wantRunning_ = false;
    closeStreamLocked();
    core_.markError(lastOpenError_);
    return false;
}

void AndroidInputEngine::stop() {
    std::lock_guard<std::mutex> lock(controlMutex_);
    wantRunning_ = false;
    restartRequested_.store(false, std::memory_order_release);
    streamErrorPending_.store(false, std::memory_order_release);
    closeStreamLocked();
    core_.markStopped();
}

void AndroidInputEngine::requestRestart() {
    // Atomic guard makes this safe to call from an Android AudioDeviceCallback thread.
    bool expected = false;
    if (!restartRequested_.compare_exchange_strong(expected, true, std::memory_order_acq_rel)) {
        return;
    }
    // The supervisor loop verifies wantRunning_ under controlMutex_. We keep wantRunning_ as a
    // plain bool guarded by controlMutex_, so only signal when a stream should exist. The loop
    // ignores a spurious wake-up while stopped.
    controlSignal_.notify_one();
}

spectra::EngineTelemetry AndroidInputEngine::telemetry() noexcept {
    return core_.telemetry();
}

bool AndroidInputEngine::configureRta(const spectra::RtaConfig& config) noexcept {
    return core_.configureRta(config);
}

bool AndroidInputEngine::rtaFrame(spectra::RtaFrame& out) noexcept {
    return core_.rtaFrame(out);
}

void AndroidInputEngine::resetRtaPeakHold() noexcept {
    core_.resetRtaPeakHold();
}

bool AndroidInputEngine::splFrame(spectra::SplFrame& out) noexcept {
    return core_.splFrame(out);
}

void AndroidInputEngine::resetSplMeasurement() noexcept {
    core_.resetSplMeasurement();
}

bool AndroidInputEngine::configureTransfer(const spectra::TransferConfig& config) noexcept {
    const std::uint32_t packed = spectra::packTransferConfig(config);
    if (packed == spectra::kTransferInvalidConfig) return false;
    pendingTransferConfig_.store(packed, std::memory_order_release);
    return true;
}

bool AndroidInputEngine::transferFrame(spectra::TransferFrame& out) noexcept {
    return transferAnalyzer_.loadLatest(out);
}

void AndroidInputEngine::resetTransfer() noexcept {
    transferAnalyzer_.requestReset();
}

std::string AndroidInputEngine::lastErrorText() noexcept {
    // Diagnostic reader runs on the same Kotlin polling thread as telemetry().
    const std::int32_t code = static_cast<std::int32_t>(core_.telemetry().errorCode);
    if (code == 0) {
        return {};
    }
    return oboe::convertToText(static_cast<oboe::Result>(code));
}

std::string AndroidInputEngine::buildInfo() {
    std::ostringstream out;
    out << spectra::kVersionString << "|" << OBOE_VERSION_TEXT;
    return out.str();
}

oboe::DataCallbackResult AndroidInputEngine::onAudioReady(oboe::AudioStream* /*audioStream*/,
                                                         void* audioData,
                                                         std::int32_t numFrames) {
    if (audioData == nullptr || numFrames <= 0) {
        return oboe::DataCallbackResult::Continue;
    }

    const auto channels = activeChannels_.load(std::memory_order_relaxed);
    const auto sampleRate = activeSampleRate_.load(std::memory_order_relaxed);
    core_.processInput(static_cast<const float*>(audioData),
                       static_cast<std::uint32_t>(numFrames),
                       channels,
                       sampleRate);
    transferAnalyzer_.process(static_cast<const float*>(audioData),
                              static_cast<std::uint32_t>(numFrames),
                              channels,
                              sampleRate,
                              pendingTransferConfig_.load(std::memory_order_acquire));
    return oboe::DataCallbackResult::Continue;
}

void AndroidInputEngine::onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) {
    // Oboe calls this after it has stopped and closed the stream. Do not touch the stream here.
    oboe::AudioStream* active = activeStreamRaw_.load(std::memory_order_acquire);
    if (active != nullptr && audioStream != active) {
        return;  // A late callback from an already-replaced stream.
    }
    streamErrorCode_.store(static_cast<std::int32_t>(error), std::memory_order_release);
    streamErrorPending_.store(true, std::memory_order_release);
    controlSignal_.notify_one();
}

bool AndroidInputEngine::openAndStartLocked(std::int32_t preferredSampleRate,
                                            std::int32_t deviceId) {
    static constexpr Attempt kAttempts[] = {
        // Prefer an exclusive, low-latency MMAP stream and ask for unprocessed mic data.
        {oboe::SharingMode::Exclusive, oboe::PerformanceMode::LowLatency,
         oboe::InputPreset::Unprocessed},
        // If exclusive mode or the input preset is unavailable, keep the low-latency request.
        {oboe::SharingMode::Shared, oboe::PerformanceMode::LowLatency,
         oboe::InputPreset::Unprocessed},
        // Generic is the most broadly supported input path.
        {oboe::SharingMode::Shared, oboe::PerformanceMode::LowLatency,
         oboe::InputPreset::Generic},
        // Last resort: let the platform choose performance/sharing characteristics.
        {oboe::SharingMode::Shared, oboe::PerformanceMode::None,
         oboe::InputPreset::Generic},
    };

    std::int32_t lastFailure = 0;

    for (std::size_t index = 0; index < std::size(kAttempts); ++index) {
        const Attempt& attempt = kAttempts[index];
        if (index > 0) {
            // A previous attempt may have reached Running briefly before requestStart failed.
            core_.beginStarting(false);
        }

        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Input)
            ->setPerformanceMode(attempt.performanceMode)
            ->setSharingMode(attempt.sharingMode)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(requestedChannels_)
            ->setSampleRate(preferredSampleRate)
            ->setInputPreset(attempt.inputPreset)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        if (deviceId > 0) {
            builder.setDeviceId(deviceId);
        }

        std::shared_ptr<oboe::AudioStream> candidate;
        oboe::Result result = builder.openStream(candidate);
        if (result != oboe::Result::OK || !candidate) {
            lastFailure = static_cast<std::int32_t>(result);
            continue;
        }

        if (candidate->getFormat() != oboe::AudioFormat::Float ||
            candidate->getChannelCount() <= 0 || candidate->getSampleRate() <= 0) {
            lastFailure = static_cast<std::int32_t>(oboe::Result::ErrorUnavailable);
            candidate->close();
            continue;
        }

        spectra::AudioFormat format{};
        format.sampleRate = static_cast<std::uint32_t>(candidate->getSampleRate());
        format.channelCount = static_cast<std::uint32_t>(candidate->getChannelCount());
        format.framesPerBurst =
            static_cast<std::uint32_t>(std::max(0, candidate->getFramesPerBurst()));
        format.inputPreset = static_cast<std::uint32_t>(candidate->getInputPreset());
        format.exclusive = candidate->getSharingMode() == oboe::SharingMode::Exclusive;
        format.deviceId = candidate->getDeviceId();

        activeChannels_.store(format.channelCount, std::memory_order_relaxed);
        activeSampleRate_.store(format.sampleRate, std::memory_order_relaxed);
        stream_ = candidate;
        activeStreamRaw_.store(candidate.get(), std::memory_order_release);
        streamErrorPending_.store(false, std::memory_order_release);
        streamErrorCode_.store(0, std::memory_order_release);

        // Publish Running before starting so the first audio block is processed into a consistent
        // telemetry epoch. If the start request fails, no callback remains and we publish Error.
        core_.beginRunning(format);
        result = candidate->requestStart();
        if (result != oboe::Result::OK) {
            lastFailure = static_cast<std::int32_t>(result);
            activeStreamRaw_.store(nullptr, std::memory_order_release);
            candidate->stop();
            candidate->close();
            stream_.reset();
            continue;
        }

        // A very fast disconnect can race the successful requestStart return value.
        if (streamErrorPending_.exchange(false, std::memory_order_acq_rel)) {
            lastFailure = streamErrorCode_.load(std::memory_order_acquire);
            activeStreamRaw_.store(nullptr, std::memory_order_release);
            candidate->stop();
            candidate->close();
            stream_.reset();
            continue;
        }

        lastOpenError_ = 0;
        return true;
    }

    lastOpenError_ = lastFailure;
    return false;
}

void AndroidInputEngine::closeStreamLocked() {
    activeStreamRaw_.store(nullptr, std::memory_order_release);
    if (stream_) {
        // stop() and close() may wait for callbacks; this is a control thread, never the RT path.
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
    streamErrorPending_.store(false, std::memory_order_release);
    activeChannels_.store(0, std::memory_order_relaxed);
    activeSampleRate_.store(0, std::memory_order_relaxed);
    transferAnalyzer_.resetForStream();
}

void AndroidInputEngine::supervisorLoop() {
    std::unique_lock<std::mutex> lock(controlMutex_);

    while (!supervisorExit_) {
        controlSignal_.wait_for(lock, kSupervisorTick, [this]() {
            return supervisorExit_ || restartRequested_.load(std::memory_order_acquire) ||
                   streamErrorPending_.load(std::memory_order_acquire);
        });
        if (supervisorExit_) {
            break;
        }

        const bool routeChanged =
            restartRequested_.exchange(false, std::memory_order_acq_rel);
        const bool disconnected =
            streamErrorPending_.exchange(false, std::memory_order_acq_rel);

        if (!wantRunning_) {
            continue;
        }

        if (!routeChanged && !disconnected) {
            // Periodic, non-real-time health poll for diagnostic overrun counts.
            if (stream_) {
                const auto xRuns = stream_->getXRunCount();
                if (xRuns.error() == oboe::Result::OK) {
                    core_.setXRuns(static_cast<std::uint32_t>(std::max(0, xRuns.value())));
                }
            }
            continue;
        }

        const std::int32_t reasonCode =
            streamErrorCode_.exchange(0, std::memory_order_acq_rel);
        closeStreamLocked();
        core_.recordRestart();

        bool restarted = false;
        for (std::int32_t attempt = 0; attempt < kReconnectAttempts; ++attempt) {
            if (!wantRunning_ || supervisorExit_) {
                break;
            }
            // Wait outside the predicate so a stop request can wake us immediately.
            controlSignal_.wait_for(lock, kReconnectBackoff);
            if (!wantRunning_ || supervisorExit_) {
                break;
            }
            core_.beginStarting(false);
            if (openAndStartLocked(48000, requestedDeviceId_)) {
                restarted = true;
                break;
            }
        }
        if (!restarted && requestedDeviceId_ > 0) {
            core_.beginStarting(false);
            restarted = openAndStartLocked(48000, 0);
        }

        if (!restarted && wantRunning_ && !supervisorExit_) {
            const std::int32_t errorCode =
                lastOpenError_ != 0 ? lastOpenError_ : reasonCode;
            core_.markError(errorCode != 0 ? errorCode
                                           : static_cast<std::int32_t>(
                                                 oboe::Result::ErrorDisconnected));
        }
    }
}
