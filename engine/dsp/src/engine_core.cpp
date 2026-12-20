#include "spectra/engine_core.hpp"

#include <algorithm>

namespace spectra {

void EngineCore::beginStarting(bool freshSession) noexcept {
    if (freshSession) {
        restartCount_.store(0, std::memory_order_relaxed);
        xRuns_.store(0, std::memory_order_relaxed);
    }
    errorCode_.store(0, std::memory_order_relaxed);
    levelAnalyzer_.reset();
    rtaAnalyzer_.resetForStream();
    splAnalyzer_.resetForStream();
    peakDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    rmsDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    framesCaptured_.store(0, std::memory_order_relaxed);
    callbackFrames_.store(0, std::memory_order_relaxed);
    state_.store(static_cast<std::uint32_t>(EngineState::Starting), std::memory_order_relaxed);
    publishFromControl();
}

void EngineCore::beginRunning(const AudioFormat& format) noexcept {
    sampleRate_.store(format.sampleRate, std::memory_order_relaxed);
    channelCount_.store(format.channelCount, std::memory_order_relaxed);
    framesPerBurst_.store(format.framesPerBurst, std::memory_order_relaxed);
    inputPreset_.store(format.inputPreset, std::memory_order_relaxed);
    exclusive_.store(format.exclusive ? 1u : 0u, std::memory_order_relaxed);
    deviceId_.store(format.deviceId, std::memory_order_relaxed);
    callbackFrames_.store(0, std::memory_order_relaxed);
    framesCaptured_.store(0, std::memory_order_relaxed);
    xRuns_.store(0, std::memory_order_relaxed);
    errorCode_.store(0, std::memory_order_relaxed);
    levelAnalyzer_.reset();
    rtaAnalyzer_.resetForStream();
    splAnalyzer_.resetForStream();
    peakDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    rmsDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    state_.store(static_cast<std::uint32_t>(EngineState::Running), std::memory_order_relaxed);
    // Called before requestStart(), while no data callback can run.
    publishFromControl();
}

void EngineCore::markStopped() noexcept {
    state_.store(static_cast<std::uint32_t>(EngineState::Idle), std::memory_order_relaxed);
    sampleRate_.store(0, std::memory_order_relaxed);
    channelCount_.store(0, std::memory_order_relaxed);
    framesPerBurst_.store(0, std::memory_order_relaxed);
    callbackFrames_.store(0, std::memory_order_relaxed);
    inputPreset_.store(0, std::memory_order_relaxed);
    exclusive_.store(0, std::memory_order_relaxed);
    deviceId_.store(0, std::memory_order_relaxed);
    xRuns_.store(0, std::memory_order_relaxed);
    restartCount_.store(0, std::memory_order_relaxed);
    errorCode_.store(0, std::memory_order_relaxed);
    framesCaptured_.store(0, std::memory_order_relaxed);
    peakDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    rmsDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    levelAnalyzer_.reset();
    rtaAnalyzer_.resetForStream();
    splAnalyzer_.resetForStream();
    // The caller closes the I/O stream before marking the engine stopped.
    publishFromControl();
}

void EngineCore::markError(std::int32_t errorCode) noexcept {
    errorCode_.store(errorCode, std::memory_order_relaxed);
    state_.store(static_cast<std::uint32_t>(EngineState::Error), std::memory_order_relaxed);
    peakDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    rmsDb_.store(LevelAnalyzer::kFloorDb, std::memory_order_relaxed);
    levelAnalyzer_.reset();
    rtaAnalyzer_.resetForStream();
    splAnalyzer_.resetForStream();
    // The I/O adapter calls this only after the failed/closed stream can no longer invoke callbacks.
    publishFromControl();
}

void EngineCore::recordRestart() noexcept {
    restartCount_.fetch_add(1, std::memory_order_relaxed);
}

void EngineCore::setXRuns(std::uint32_t xRuns) noexcept {
    xRuns_.store(xRuns, std::memory_order_relaxed);
}

bool EngineCore::configureRta(const RtaConfig& config) noexcept {
    const std::uint32_t packed = packRtaConfig(config);
    if (packed == kRtaInvalidConfig) return false;
    pendingRtaConfig_.store(packed, std::memory_order_release);
    return true;
}

void EngineCore::resetRtaPeakHold() noexcept {
    rtaAnalyzer_.requestPeakHoldReset();
}

bool EngineCore::rtaFrame(RtaFrame& out) noexcept {
    return rtaAnalyzer_.loadLatest(out);
}

bool EngineCore::splFrame(SplFrame& out) noexcept {
    return splAnalyzer_.loadLatest(out);
}

void EngineCore::resetSplMeasurement() noexcept {
    splAnalyzer_.requestReset();
}

void EngineCore::processInput(const float* interleavedSamples,
                              std::uint32_t frames,
                              std::uint32_t channels,
                              std::uint32_t sampleRate) noexcept {
    if (interleavedSamples == nullptr || frames == 0 || channels == 0 || sampleRate == 0) {
        return;
    }

    callbackFrames_.store(frames, std::memory_order_relaxed);
    channelCount_.store(channels, std::memory_order_relaxed);
    sampleRate_.store(sampleRate, std::memory_order_relaxed);

    const LevelReadings readings =
        levelAnalyzer_.process(interleavedSamples, frames, channels, sampleRate);
    peakDb_.store(readings.peakDb, std::memory_order_relaxed);
    rmsDb_.store(readings.rmsDb, std::memory_order_relaxed);
    framesCaptured_.fetch_add(frames, std::memory_order_relaxed);

    rtaAnalyzer_.process(
        interleavedSamples,
        frames,
        channels,
        sampleRate,
        pendingRtaConfig_.load(std::memory_order_acquire));
    splAnalyzer_.process(interleavedSamples, frames, channels, sampleRate);

    EngineTelemetry snapshot{};
    fillSnapshot(snapshot);
    telemetryBuffer_.publish(snapshot);
}

EngineTelemetry EngineCore::telemetry() noexcept {
    telemetryBuffer_.loadLatest(lastTelemetry_);
    return lastTelemetry_;
}

EngineState EngineCore::state() const noexcept {
    return static_cast<EngineState>(state_.load(std::memory_order_relaxed));
}

void EngineCore::publishFromControl() noexcept {
    EngineTelemetry snapshot{};
    fillSnapshot(snapshot);
    telemetryBuffer_.publish(snapshot);
}

void EngineCore::fillSnapshot(EngineTelemetry& snapshot) noexcept {
    snapshot.sequence = ++sequence_;
    snapshot.state = state_.load(std::memory_order_relaxed);
    snapshot.sampleRate = sampleRate_.load(std::memory_order_relaxed);
    snapshot.channelCount = channelCount_.load(std::memory_order_relaxed);
    snapshot.framesPerBurst = framesPerBurst_.load(std::memory_order_relaxed);
    snapshot.callbackFrames = callbackFrames_.load(std::memory_order_relaxed);
    snapshot.framesCaptured = framesCaptured_.load(std::memory_order_relaxed);
    snapshot.xRuns = xRuns_.load(std::memory_order_relaxed);
    snapshot.errorCode = errorCode_.load(std::memory_order_relaxed);
    snapshot.restartCount = restartCount_.load(std::memory_order_relaxed);
    snapshot.exclusive = exclusive_.load(std::memory_order_relaxed);
    snapshot.deviceId = deviceId_.load(std::memory_order_relaxed);
    snapshot.inputPreset = inputPreset_.load(std::memory_order_relaxed);
    snapshot.peakDb = peakDb_.load(std::memory_order_relaxed);
    snapshot.rmsDb = rmsDb_.load(std::memory_order_relaxed);
    const std::uint32_t rate = snapshot.sampleRate;
    snapshot.elapsedMillis =
        rate == 0 ? 0 : (snapshot.framesCaptured * 1000ULL) / static_cast<std::uint64_t>(rate);
}

}  // namespace spectra
