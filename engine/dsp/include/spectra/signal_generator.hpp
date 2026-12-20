#pragma once

#include <cstdint>

namespace spectra {

/**
 * Phase 4 test-signal waveforms. Sine and sweep are deterministic; white and pink noise use a
 * seeded, bounded PRNG so a fresh stream (or reset) is reproducible for a given configuration.
 */
enum class GeneratorWaveform : std::uint32_t {
    Sine = 0,
    WhiteNoise = 1,
    PinkNoise = 2,
    Sweep = 3,
};

enum class SweepCurve : std::uint32_t {
    Linear = 0,
    Logarithmic = 1,
};

inline constexpr std::uint32_t kGeneratorWaveformCount = 4;

/** Static setting limits. The sample-rate safety limit (<= 0.45 * actual rate) is applied at run time. */
inline constexpr float kGeneratorMinFrequencyHz = 20.0f;
inline constexpr float kGeneratorMaxFrequencyHz = 20000.0f;
inline constexpr float kGeneratorMinSweepDurationSeconds = 0.1f;
inline constexpr float kGeneratorMaxSweepDurationSeconds = 60.0f;
inline constexpr float kGeneratorMinLevelDbFs = -80.0f;
/** Sine/sweep RMS target ceiling. A −4 dBFS RMS sine peaks at 0.891, below the 0.98 ceiling. */
inline constexpr float kGeneratorMaxToneLevelDbFs = -4.0f;
/** Noise crest factors are higher, so white/pink RMS is capped 15 dB lower. */
inline constexpr float kGeneratorMaxNoiseLevelDbFs = -18.0f;
/** High output confirmation is required at or above this RMS level. */
inline constexpr float kGeneratorHighLevelDbFs = -6.0f;
/** Linear amplitude fade in and out. */
inline constexpr float kGeneratorFadeSeconds = 0.020f;
/** One-pole smoothing for live level changes only; start/stop use the linear fade. */
inline constexpr float kGeneratorLevelSmoothingSeconds = 0.010f;
/** Hard sample ceiling below digital full scale; a final safety net, not normal headroom. */
inline constexpr float kGeneratorSampleCeiling = 0.98f;

/**
 * All values are digital stream-domain values. levelDbFsRms is the target RMS of the generated
 * test signal with 0 dBFS = a full-scale sine's peak amplitude (1.0). No microphone or acoustic
 * calibration is implied.
 */
struct SignalSettings {
    GeneratorWaveform waveform = GeneratorWaveform::Sine;
    SweepCurve sweepCurve = SweepCurve::Logarithmic;
    float frequencyHz = 1000.0f;
    float sweepStartHz = 20.0f;
    float sweepEndHz = 20000.0f;
    float sweepDurationSeconds = 5.0f;
    float levelDbFsRms = -20.0f;
};

float maxSignalLevelDbFs(GeneratorWaveform waveform) noexcept;
bool isValidSignalSettings(const SignalSettings& settings) noexcept;

/**
 * Audio-thread-only, allocation/lock/log-free test signal generator.
 *
 * Usage on the audio callback:
 *   reset(sampleRate); applySettings(latestSettings); process(interleavedOut, frames, channels);
 *   ... and call beginFadeOut() when a stop is requested; once isSilent() becomes true the stream
 *   may be closed by the control thread.
 *
 * The generator owns only plain fixed state. Output is mono repeated to every channel. A short
 * linear fade-in starts after reset; beginFadeOut() fades from the current envelope before
 * reporting silence. Frequency changes keep the oscillator phase continuous; level changes are
 * smoothed in amplitude; waveform changes retrigger a short fade-in. Invalid settings are ignored.
 */
class SignalGenerator {
public:
    SignalGenerator() noexcept = default;

    /** Set the actual output sample rate and reset phase, noise state, gain and fade state. */
    void reset(std::uint32_t sampleRate) noexcept;

    /** Apply the latest validated settings. Must only be called by the audio thread. */
    void applySettings(const SignalSettings& settings) noexcept;

    /** Begin a click-free fade to silence. Idempotent. */
    void beginFadeOut() noexcept;

    /** Fill interleaved output. Once silent, writes zeros until reset/applySettings on a new stream. */
    void process(float* interleaved, std::uint32_t frames, std::uint32_t channels) noexcept;

    bool isSilent() const noexcept { return !hasSettings_ || silenced_ || !initialized_; }
    bool isFadingOut() const noexcept { return fadingOut_; }
    bool isFadeInActive() const noexcept { return fadeIn_; }

private:
    double nextUniform() noexcept;
    double renderSample() noexcept;
    void resetWaveformState() noexcept;

    double sampleRate_ = 48000.0;
    SignalSettings settings_{};
    bool initialized_ = false;
    bool hasSettings_ = false;
    bool fadeIn_ = false;
    bool fadingOut_ = false;
    bool silenced_ = true;

    double envelope_ = 0.0;
    double smoothedGain_ = 0.0;
    double targetGain_ = 0.0;
    double phase_ = 0.0;
    double sweepTime_ = 0.0;
    std::uint64_t whiteState_ = 0x9E3779B97F4A7C15ULL;
    double pink_[7]{};
};

}  // namespace spectra
