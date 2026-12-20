#include "android_output_engine.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <iterator>
#include <sstream>
#include <thread>

#include <oboe/Version.h>

#include "spectra/engine_core.hpp"  // EngineState numeric values, shared by status models
#include "spectra/version.hpp"

namespace {
constexpr std::int32_t kReconnectAttempts = 3;
constexpr auto kReconnectBackoff = std::chrono::milliseconds(150);
constexpr auto kSupervisorTick = std::chrono::milliseconds(250);
constexpr auto kFadeOutWait = std::chrono::milliseconds(250);
constexpr double kFloorDb = -120.0;

std::int32_t validSampleRate(std::int32_t rate) {
    return (rate >= 8000 && rate <= 384000) ? rate : 48000;
}

}  // namespace

AndroidOutputEngine::AndroidOutputEngine() {
    // Ensure the callback's first loadLatest has a valid deterministic default.
    signalMailbox_.publish(spectra::SignalSettings{});
    supervisor_ = std::thread([this]() { supervisorLoop(); });
}

AndroidOutputEngine::~AndroidOutputEngine() {
    {
        std::lock_guard<std::mutex> lock(controlMutex_);
        supervisorExit_ = true;
        wantRunning_ = false;
        restartRequested_.store(false, std::memory_order_release);
        streamErrorPending_.store(false, std::memory_order_release);
        closeStreamLocked();
        markIdleLocked();
    }
    controlSignal_.notify_all();
    if (supervisor_.joinable()) supervisor_.join();
}

bool AndroidOutputEngine::start(std::int32_t preferredSampleRate, std::int32_t deviceId,
                                const spectra::SignalSettings& settings) {
    std::lock_guard<std::mutex> lock(controlMutex_);
    if (!spectra::isValidSignalSettings(settings)) return false;
    if (wantRunning_ && stream_) return true;

    closeStreamLocked();
    restartRequested_.store(false, std::memory_order_release);
    streamErrorPending_.store(false, std::memory_order_release);
    streamErrorCode_.store(0, std::memory_order_release);
    stopRequested_.store(false, std::memory_order_release);
    silenceReached_.store(false, std::memory_order_release);
    generatorResetRequested_.store(true, std::memory_order_release);
    lastOpenError_ = 0;
    preferredSampleRate_ = validSampleRate(preferredSampleRate);
    selectedDeviceId_ = deviceId;
    wantRunning_ = true;
    signalMailbox_.publish(settings);
    beginStartingLocked(true);

    if (openAndStartLocked(preferredSampleRate_, deviceId)) return true;

    wantRunning_ = false;
    closeStreamLocked();
    markErrorLocked(lastOpenError_ != 0 ? lastOpenError_
                                        : static_cast<std::int32_t>(oboe::Result::ErrorUnavailable));
    return false;
}

void AndroidOutputEngine::stop() {
    std::lock_guard<std::mutex> lock(controlMutex_);
    if (!wantRunning_ && !stream_) {
        markIdleLocked();
        return;
    }
    wantRunning_ = false;
    restartRequested_.store(false, std::memory_order_release);
    waitForFadeThenCloseLocked(kFadeOutWait);
    closeStreamLocked();
    stopRequested_.store(false, std::memory_order_release);
    silenceReached_.store(false, std::memory_order_release);
    streamErrorPending_.store(false, std::memory_order_release);
    markIdleLocked();
}

bool AndroidOutputEngine::configure(const spectra::SignalSettings& settings) noexcept {
    if (!spectra::isValidSignalSettings(settings)) return false;
    std::lock_guard<std::mutex> lock(controlMutex_);
    signalMailbox_.publish(settings);
    return true;
}

void AndroidOutputEngine::requestRestart() noexcept {
    bool expected = false;
    if (!restartRequested_.compare_exchange_strong(expected, true, std::memory_order_acq_rel)) {
        return;
    }
    controlSignal_.notify_one();
}

GeneratorTelemetry AndroidOutputEngine::telemetry() noexcept {
    telemetryBuffer_.loadLatest(lastTelemetry_);
    return lastTelemetry_;
}

std::string AndroidOutputEngine::lastErrorText() noexcept {
    const std::int32_t code = errorCode_.load(std::memory_order_acquire);
    if (code == 0) return {};
    return oboe::convertToText(static_cast<oboe::Result>(code));
}

std::string AndroidOutputEngine::buildInfo() {
    std::ostringstream out;
    out << spectra::kVersionString << "|" << OBOE_VERSION_TEXT;
    return out.str();
}

oboe::DataCallbackResult AndroidOutputEngine::onAudioReady(oboe::AudioStream* /*audioStream*/,
                                                           void* audioData,
                                                           std::int32_t numFrames) {
    if (audioData == nullptr || numFrames <= 0) return oboe::DataCallbackResult::Continue;
    auto* out = static_cast<float*>(audioData);
    const auto channels = activeChannels_.load(std::memory_order_relaxed);
    const auto rate = activeSampleRate_.load(std::memory_order_relaxed);
    if (channels == 0 || rate == 0) {
        std::fill(out, out + static_cast<std::size_t>(numFrames) * channels, 0.0f);
        return oboe::DataCallbackResult::Continue;
    }

    if (generatorResetRequested_.exchange(false, std::memory_order_acq_rel)) {
        generator_.reset(rate);
    }

    spectra::SignalSettings latest{};
    signalMailbox_.loadLatest(latest);
    generator_.applySettings(latest);
    if (stopRequested_.load(std::memory_order_acquire)) {
        generator_.beginFadeOut();
    }
    generator_.process(out, static_cast<std::uint32_t>(numFrames), channels);

    const std::size_t sampleCount = static_cast<std::size_t>(numFrames) * channels;
    double peak = 0.0;
    double sumSquares = 0.0;
    std::uint32_t clippedNow = 0;
    for (std::size_t i = 0; i < sampleCount; ++i) {
        const double value = static_cast<double>(out[i]);
        const double magnitude = std::fabs(value);
        if (magnitude > peak) peak = magnitude;
        sumSquares += value * value;
        if (magnitude >= static_cast<double>(spectra::kGeneratorSampleCeiling) - 1.0e-6) {
            ++clippedNow;
        }
    }

    callbackFrames_.store(static_cast<std::uint32_t>(numFrames), std::memory_order_relaxed);
    framesRendered_.fetch_add(static_cast<std::uint64_t>(numFrames), std::memory_order_relaxed);
    if (clippedNow != 0) {
        clippedSamples_.fetch_add(clippedNow, std::memory_order_relaxed);
    }

    // Peak and RMS cover the whole stream since the last (re)open, not just one block.
    accumulatedPeak_ = std::max(accumulatedPeak_, peak);
    accumulatedEnergy_ += sumSquares;
    accumulatedSamples_ += static_cast<std::uint64_t>(sampleCount);
    const double mergedPeak = accumulatedPeak_;
    const double mergedRms = accumulatedSamples_ == 0
        ? 0.0
        : std::sqrt(accumulatedEnergy_ / static_cast<double>(accumulatedSamples_));
    peakDb_.store(mergedPeak <= 1.0e-6
                      ? static_cast<float>(kFloorDb)
                      : static_cast<float>(20.0 * std::log10(mergedPeak)),
                  std::memory_order_relaxed);
    rmsDb_.store(mergedRms <= 1.0e-6
                     ? static_cast<float>(kFloorDb)
                     : static_cast<float>(20.0 * std::log10(mergedRms)),
                 std::memory_order_relaxed);
    signalActive_.store(generator_.isSilent() ? 0u : 1u, std::memory_order_relaxed);
    if (stopRequested_.load(std::memory_order_acquire) && generator_.isSilent()) {
        silenceReached_.store(true, std::memory_order_release);
    }
    publishFromAudio();
    return oboe::DataCallbackResult::Continue;
}

void AndroidOutputEngine::onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) {
    oboe::AudioStream* active = activeStreamRaw_.load(std::memory_order_acquire);
    if (active != nullptr && audioStream != active) return;
    streamErrorCode_.store(static_cast<std::int32_t>(error), std::memory_order_release);
    streamErrorPending_.store(true, std::memory_order_release);
    controlSignal_.notify_one();
}

void AndroidOutputEngine::beginStartingLocked(bool freshSession) noexcept {
    if (freshSession) {
        restartCount_.store(0, std::memory_order_relaxed);
        xRuns_.store(0, std::memory_order_relaxed);
    }
    errorCode_.store(0, std::memory_order_relaxed);
    sampleRate_.store(0, std::memory_order_relaxed);
    channelCount_.store(0, std::memory_order_relaxed);
    framesPerBurst_.store(0, std::memory_order_relaxed);
    callbackFrames_.store(0, std::memory_order_relaxed);
    framesRendered_.store(0, std::memory_order_relaxed);
    exclusive_.store(0, std::memory_order_relaxed);
    deviceId_.store(0, std::memory_order_relaxed);
    signalActive_.store(0, std::memory_order_relaxed);
    clippedSamples_.store(0, std::memory_order_relaxed);
    peakDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    rmsDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    state_.store(static_cast<std::uint32_t>(spectra::EngineState::Starting),
                 std::memory_order_relaxed);
    publishFromControl();
}

bool AndroidOutputEngine::openAndStartLocked(std::int32_t preferredSampleRate,
                                             std::int32_t deviceId) {
    static constexpr Attempt kAttempts[] = {
        {oboe::SharingMode::Exclusive, oboe::PerformanceMode::LowLatency, 2},
        {oboe::SharingMode::Shared, oboe::PerformanceMode::LowLatency, 2},
        {oboe::SharingMode::Shared, oboe::PerformanceMode::LowLatency, 1},
        {oboe::SharingMode::Shared, oboe::PerformanceMode::None, 2},
    };

    std::int32_t lastFailure = 0;
    for (std::size_t index = 0; index < std::size(kAttempts); ++index) {
        const Attempt& attempt = kAttempts[index];
        if (index > 0) beginStartingLocked(false);

        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(attempt.performanceMode)
            ->setSharingMode(attempt.sharingMode)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(attempt.channelCount)
            ->setSampleRate(preferredSampleRate)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        if (deviceId > 0) builder.setDeviceId(deviceId);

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

        activeChannels_.store(static_cast<std::uint32_t>(candidate->getChannelCount()),
                              std::memory_order_relaxed);
        activeSampleRate_.store(static_cast<std::uint32_t>(candidate->getSampleRate()),
                                std::memory_order_relaxed);
        stream_ = candidate;
        activeStreamRaw_.store(candidate.get(), std::memory_order_release);
        streamErrorPending_.store(false, std::memory_order_release);
        streamErrorCode_.store(0, std::memory_order_release);
        stopRequested_.store(false, std::memory_order_release);
        silenceReached_.store(false, std::memory_order_release);
        generatorResetRequested_.store(true, std::memory_order_release);
        accumulatedPeak_ = 0.0;
        accumulatedEnergy_ = 0.0;
        accumulatedSamples_ = 0;

        sampleRate_.store(static_cast<std::uint32_t>(candidate->getSampleRate()),
                          std::memory_order_relaxed);
        channelCount_.store(static_cast<std::uint32_t>(candidate->getChannelCount()),
                            std::memory_order_relaxed);
        framesPerBurst_.store(static_cast<std::uint32_t>(
                                  std::max(0, candidate->getFramesPerBurst())),
                              std::memory_order_relaxed);
        callbackFrames_.store(0, std::memory_order_relaxed);
        framesRendered_.store(0, std::memory_order_relaxed);
        exclusive_.store(candidate->getSharingMode() == oboe::SharingMode::Exclusive ? 1u : 0u,
                         std::memory_order_relaxed);
        deviceId_.store(candidate->getDeviceId(), std::memory_order_relaxed);
        signalActive_.store(0, std::memory_order_relaxed);
        clippedSamples_.store(0, std::memory_order_relaxed);
        peakDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
        rmsDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
        xRuns_.store(0, std::memory_order_relaxed);
        state_.store(static_cast<std::uint32_t>(spectra::EngineState::Running),
                     std::memory_order_relaxed);
        publishFromControl();

        result = candidate->requestStart();
        if (result != oboe::Result::OK) {
            lastFailure = static_cast<std::int32_t>(result);
            activeStreamRaw_.store(nullptr, std::memory_order_release);
            candidate->stop();
            candidate->close();
            stream_.reset();
            continue;
        }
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

void AndroidOutputEngine::closeStreamLocked() {
    activeStreamRaw_.store(nullptr, std::memory_order_release);
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
    activeChannels_.store(0, std::memory_order_relaxed);
    activeSampleRate_.store(0, std::memory_order_relaxed);
    sampleRate_.store(0, std::memory_order_relaxed);
    channelCount_.store(0, std::memory_order_relaxed);
    framesPerBurst_.store(0, std::memory_order_relaxed);
    exclusive_.store(0, std::memory_order_relaxed);
    deviceId_.store(0, std::memory_order_relaxed);
    signalActive_.store(0, std::memory_order_relaxed);
}

void AndroidOutputEngine::waitForFadeThenCloseLocked(std::chrono::milliseconds timeout) {
    if (!stream_) return;
    stopRequested_.store(true, std::memory_order_release);
    const auto deadline = std::chrono::steady_clock::now() + timeout;
    while (!silenceReached_.load(std::memory_order_acquire) &&
           std::chrono::steady_clock::now() < deadline) {
        if (streamErrorPending_.load(std::memory_order_acquire)) break;
        std::this_thread::sleep_for(std::chrono::milliseconds(2));
    }
}

void AndroidOutputEngine::markIdleLocked() noexcept {
    state_.store(static_cast<std::uint32_t>(spectra::EngineState::Idle),
                 std::memory_order_relaxed);
    sampleRate_.store(0, std::memory_order_relaxed);
    channelCount_.store(0, std::memory_order_relaxed);
    framesPerBurst_.store(0, std::memory_order_relaxed);
    callbackFrames_.store(0, std::memory_order_relaxed);
    framesRendered_.store(0, std::memory_order_relaxed);
    exclusive_.store(0, std::memory_order_relaxed);
    deviceId_.store(0, std::memory_order_relaxed);
    xRuns_.store(0, std::memory_order_relaxed);
    errorCode_.store(0, std::memory_order_relaxed);
    restartCount_.store(0, std::memory_order_relaxed);
    signalActive_.store(0, std::memory_order_relaxed);
    clippedSamples_.store(0, std::memory_order_relaxed);
    peakDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    rmsDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    publishFromControl();
}

void AndroidOutputEngine::markErrorLocked(std::int32_t errorCode) noexcept {
    errorCode_.store(errorCode, std::memory_order_relaxed);
    state_.store(static_cast<std::uint32_t>(spectra::EngineState::Error),
                 std::memory_order_relaxed);
    signalActive_.store(0, std::memory_order_relaxed);
    peakDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    rmsDb_.store(static_cast<float>(kFloorDb), std::memory_order_relaxed);
    publishFromControl();
}

void AndroidOutputEngine::fillTelemetry(GeneratorTelemetry& out) noexcept {
    out.sequence = ++sequence_;
    out.state = state_.load(std::memory_order_relaxed);
    out.sampleRate = sampleRate_.load(std::memory_order_relaxed);
    out.channelCount = channelCount_.load(std::memory_order_relaxed);
    out.framesPerBurst = framesPerBurst_.load(std::memory_order_relaxed);
    out.callbackFrames = callbackFrames_.load(std::memory_order_relaxed);
    out.framesRendered = framesRendered_.load(std::memory_order_relaxed);
    out.xRuns = xRuns_.load(std::memory_order_relaxed);
    out.errorCode = errorCode_.load(std::memory_order_relaxed);
    out.restartCount = restartCount_.load(std::memory_order_relaxed);
    out.exclusive = exclusive_.load(std::memory_order_relaxed);
    out.deviceId = deviceId_.load(std::memory_order_relaxed);
    out.signalActive = signalActive_.load(std::memory_order_relaxed);
    out.clippedSamples = clippedSamples_.load(std::memory_order_relaxed);
    out.peakDb = peakDb_.load(std::memory_order_relaxed);
    out.rmsDb = rmsDb_.load(std::memory_order_relaxed);
    const std::uint32_t rate = out.sampleRate;
    out.elapsedMillis = rate == 0
        ? 0
        : (out.framesRendered * 1000ULL) / static_cast<std::uint64_t>(rate);
}

void AndroidOutputEngine::publishFromControl() noexcept {
    GeneratorTelemetry snapshot{};
    fillTelemetry(snapshot);
    telemetryBuffer_.publish(snapshot);
}

void AndroidOutputEngine::publishFromAudio() noexcept {
    publishFromControl();
}

void AndroidOutputEngine::supervisorLoop() {
    std::unique_lock<std::mutex> lock(controlMutex_);
    while (!supervisorExit_) {
        controlSignal_.wait_for(lock, kSupervisorTick, [this]() {
            return supervisorExit_ || restartRequested_.load(std::memory_order_acquire) ||
                   streamErrorPending_.load(std::memory_order_acquire);
        });
        if (supervisorExit_) break;
        const bool routeChanged = restartRequested_.exchange(false, std::memory_order_acq_rel);
        const bool disconnected = streamErrorPending_.exchange(false, std::memory_order_acq_rel);
        if (!wantRunning_) continue;
        if (!routeChanged && !disconnected) {
            if (stream_) {
                const auto xRuns = stream_->getXRunCount();
                if (xRuns.error() == oboe::Result::OK) {
                    xRuns_.store(static_cast<std::uint32_t>(std::max(0, xRuns.value())),
                                 std::memory_order_relaxed);
                }
            }
            continue;
        }
        const std::int32_t reasonCode = streamErrorCode_.exchange(0, std::memory_order_acq_rel);
        if (!disconnected) {
            // Route change: give the current output a short fade before closing/reopening.
            waitForFadeThenCloseLocked(kFadeOutWait);
        }
        closeStreamLocked();
        restartCount_.fetch_add(1, std::memory_order_relaxed);
        bool restarted = false;
        for (std::int32_t attempt = 0; attempt < kReconnectAttempts; ++attempt) {
            if (!wantRunning_ || supervisorExit_) break;
            controlSignal_.wait_for(lock, kReconnectBackoff);
            if (!wantRunning_ || supervisorExit_) break;
            beginStartingLocked(false);
            if (openAndStartLocked(preferredSampleRate_, selectedDeviceId_)) {
                restarted = true;
                break;
            }
        }
        if (!restarted && wantRunning_ && !supervisorExit_) {
            const std::int32_t error = lastOpenError_ != 0 ? lastOpenError_ : reasonCode;
            markErrorLocked(error != 0 ? error
                                       : static_cast<std::int32_t>(
                                             oboe::Result::ErrorDisconnected));
        }
    }
}
