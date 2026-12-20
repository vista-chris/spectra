#include "spectra/signal_generator.hpp"

#include <algorithm>
#include <cmath>

namespace spectra {
namespace {

constexpr double kTwoPi = 6.283185307179586476925286766559;
constexpr double kWhiteUniformRms = 1.7320508075688772935274463415059;  // sqrt(3)
constexpr double kPinkNormalization = 0.32970065092036416;  // calibrated to unit RMS (Kellet)
constexpr double kMinimumSweepFrequencyHz = 1.0;
constexpr double kNyquistGuardFraction = 0.45;

bool isFiniteInRange(float value, float low, float high) noexcept {
    return std::isfinite(value) && value >= low && value <= high;
}

double targetAmplitudeFor(const SignalSettings& settings) noexcept {
    // Noise samples are already normalized to unit RMS; a full-scale sine has RMS 1/sqrt(2).
    const bool deterministic = settings.waveform == GeneratorWaveform::Sine ||
                               settings.waveform == GeneratorWaveform::Sweep;
    const double rmsGain = std::pow(10.0, static_cast<double>(settings.levelDbFsRms) / 20.0);
    return deterministic ? rmsGain * 1.4142135623730950488016887242097 : rmsGain;
}

}  // namespace

float maxSignalLevelDbFs(GeneratorWaveform waveform) noexcept {
    switch (waveform) {
        case GeneratorWaveform::Sine:
        case GeneratorWaveform::Sweep:
            return kGeneratorMaxToneLevelDbFs;
        case GeneratorWaveform::WhiteNoise:
        case GeneratorWaveform::PinkNoise:
            return kGeneratorMaxNoiseLevelDbFs;
    }
    return kGeneratorMaxNoiseLevelDbFs;
}

bool isValidSignalSettings(const SignalSettings& settings) noexcept {
    switch (settings.waveform) {
        case GeneratorWaveform::Sine:
        case GeneratorWaveform::WhiteNoise:
        case GeneratorWaveform::PinkNoise:
        case GeneratorWaveform::Sweep:
            break;
        default:
            return false;
    }
    if (settings.sweepCurve != SweepCurve::Linear &&
        settings.sweepCurve != SweepCurve::Logarithmic) {
        return false;
    }
    if (!isFiniteInRange(settings.frequencyHz, kGeneratorMinFrequencyHz,
                         kGeneratorMaxFrequencyHz)) {
        return false;
    }
    if (!isFiniteInRange(settings.sweepStartHz, kGeneratorMinFrequencyHz,
                         kGeneratorMaxFrequencyHz) ||
        !isFiniteInRange(settings.sweepEndHz, kGeneratorMinFrequencyHz,
                         kGeneratorMaxFrequencyHz) ||
        !(settings.sweepStartHz < settings.sweepEndHz)) {
        return false;
    }
    if (!isFiniteInRange(settings.sweepDurationSeconds,
                         kGeneratorMinSweepDurationSeconds,
                         kGeneratorMaxSweepDurationSeconds)) {
        return false;
    }
    return isFiniteInRange(settings.levelDbFsRms, kGeneratorMinLevelDbFs,
                           maxSignalLevelDbFs(settings.waveform));
}

void SignalGenerator::reset(std::uint32_t sampleRate) noexcept {
    if (sampleRate >= 8000U && sampleRate <= 384000U) {
        sampleRate_ = static_cast<double>(sampleRate);
    } else {
        sampleRate_ = 48000.0;
    }
    initialized_ = true;
    hasSettings_ = false;
    fadeIn_ = false;
    fadingOut_ = false;
    silenced_ = true;
    envelope_ = 0.0;
    smoothedGain_ = 0.0;
    targetGain_ = 0.0;
    phase_ = 0.0;
    sweepTime_ = 0.0;
    whiteState_ = 0x9E3779B97F4A7C15ULL;
    pink_[0] = pink_[1] = pink_[2] = pink_[3] = pink_[4] = pink_[5] = pink_[6] = 0.0;
}

void SignalGenerator::resetWaveformState() noexcept {
    phase_ = 0.0;
    sweepTime_ = 0.0;
    whiteState_ = 0x9E3779B97F4A7C15ULL;
    pink_[0] = pink_[1] = pink_[2] = pink_[3] = pink_[4] = pink_[5] = pink_[6] = 0.0;
}

void SignalGenerator::applySettings(const SignalSettings& settings) noexcept {
    if (!initialized_ || !isValidSignalSettings(settings)) return;

    if (!hasSettings_) {
        settings_ = settings;
        targetGain_ = targetAmplitudeFor(settings);
        smoothedGain_ = targetGain_;
        envelope_ = 0.0;
        fadeIn_ = true;
        fadingOut_ = false;
        silenced_ = false;
        resetWaveformState();
        hasSettings_ = true;
        return;
    }

    const bool waveformChanged = settings_.waveform != settings.waveform;
    const bool sweepChanged = settings_.sweepCurve != settings.sweepCurve ||
                              settings_.sweepStartHz != settings.sweepStartHz ||
                              settings_.sweepEndHz != settings.sweepEndHz ||
                              settings_.sweepDurationSeconds != settings.sweepDurationSeconds;
    settings_ = settings;
    targetGain_ = targetAmplitudeFor(settings);

    if (waveformChanged) {
        resetWaveformState();
        if (!fadingOut_ && !silenced_) {
            // Changing source character while live must not jump the amplitude. Retrigger a short
            // fade-in for the new source; normal UI also keeps waveform locked while output runs.
            envelope_ = 0.0;
            fadeIn_ = true;
        }
    } else if (sweepChanged && settings.waveform == GeneratorWaveform::Sweep) {
        // Keep oscillator phase continuous across a sweep-parameter change.
        sweepTime_ = 0.0;
    }
}

void SignalGenerator::beginFadeOut() noexcept {
    if (!initialized_ || !hasSettings_ || silenced_) {
        silenced_ = true;
        fadingOut_ = true;
        fadeIn_ = false;
        return;
    }
    fadingOut_ = true;
    fadeIn_ = false;
    if (envelope_ <= 0.0) {
        silenced_ = true;
    }
}

double SignalGenerator::nextUniform() noexcept {
    // xorshift64*: deterministic, allocation-free, well distributed for noise test signals.
    std::uint64_t x = whiteState_;
    x ^= x >> 12;
    x ^= x << 25;
    x ^= x >> 27;
    whiteState_ = x;
    const std::uint64_t bits = (x * 2685821657736338717ULL) >> 11;
    const double unit = static_cast<double>(bits) * (1.0 / 9007199254740992.0);
    return unit * 2.0 - 1.0;
}

double SignalGenerator::renderSample() noexcept {
    const double sampleRate = sampleRate_;
    const double nyquistGuard = sampleRate * kNyquistGuardFraction;
    switch (settings_.waveform) {
        case GeneratorWaveform::Sine: {
            const double frequency =
                std::min(static_cast<double>(settings_.frequencyHz), nyquistGuard);
            const double sample = std::sin(phase_);
            phase_ += kTwoPi * frequency / sampleRate;
            if (phase_ >= kTwoPi) phase_ -= kTwoPi;
            return sample;
        }
        case GeneratorWaveform::Sweep: {
            const double duration = std::max(1.0e-3,
                                             static_cast<double>(settings_.sweepDurationSeconds));
            const double startFrequency =
                std::min(static_cast<double>(settings_.sweepStartHz), nyquistGuard);
            const double endFrequency =
                std::min(static_cast<double>(settings_.sweepEndHz), nyquistGuard);
            const double normalizedTime = sweepTime_ / duration;
            const double frequencyIncrement =
                std::max(kMinimumSweepFrequencyHz, endFrequency - startFrequency);
            double frequency = startFrequency;
            if (settings_.sweepCurve == SweepCurve::Logarithmic &&
                startFrequency > 0.0 && endFrequency > startFrequency) {
                frequency = startFrequency * std::pow(endFrequency / startFrequency,
                                                       normalizedTime);
            } else {
                frequency = startFrequency + frequencyIncrement * normalizedTime;
            }
            frequency = std::min(std::max(frequency, kMinimumSweepFrequencyHz), nyquistGuard);
            const double sample = std::sin(phase_);
            phase_ += kTwoPi * frequency / sampleRate;
            if (phase_ >= kTwoPi) phase_ -= kTwoPi;
            sweepTime_ += 1.0 / sampleRate;
            if (sweepTime_ >= duration) sweepTime_ -= duration;
            return sample;
        }
        case GeneratorWaveform::WhiteNoise: {
            return nextUniform() * kWhiteUniformRms;
        }
        case GeneratorWaveform::PinkNoise: {
            const double white = nextUniform() * kWhiteUniformRms;
            pink_[0] = 0.99886 * pink_[0] + white * 0.0555179;
            pink_[1] = 0.99332 * pink_[1] + white * 0.0750759;
            pink_[2] = 0.96900 * pink_[2] + white * 0.1538520;
            pink_[3] = 0.86650 * pink_[3] + white * 0.3104856;
            pink_[4] = 0.55000 * pink_[4] + white * 0.5329522;
            pink_[5] = -0.7616 * pink_[5] - white * 0.0168980;
            double pink = pink_[0] + pink_[1] + pink_[2] + pink_[3] + pink_[4] + pink_[5] +
                          pink_[6] + white * 0.5362;
            pink_[6] = white * 0.115926;
            pink *= kPinkNormalization;
            return pink;
        }
    }
    return 0.0;
}

void SignalGenerator::process(float* interleaved, std::uint32_t frames,
                              std::uint32_t channels) noexcept {
    if (interleaved == nullptr || frames == 0 || channels == 0) return;
    const std::size_t sampleCount = static_cast<std::size_t>(frames) * channels;
    if (!initialized_ || !hasSettings_ || silenced_) {
        std::fill(interleaved, interleaved + sampleCount, 0.0f);
        return;
    }

    const double fadeStep = 1.0 / (sampleRate_ * static_cast<double>(kGeneratorFadeSeconds));
    const double levelAlpha =
        1.0 - std::exp(-1.0 / (sampleRate_ * static_cast<double>(kGeneratorLevelSmoothingSeconds)));
    bool finished = false;
    for (std::uint32_t frame = 0; frame < frames; ++frame) {
        float* output = interleaved + static_cast<std::size_t>(frame) * channels;
        if (finished) {
            std::fill(output, output + channels, 0.0f);
            continue;
        }
        if (fadeIn_) {
            envelope_ += fadeStep;
            if (envelope_ >= 1.0) {
                envelope_ = 1.0;
                fadeIn_ = false;
            }
        } else if (fadingOut_) {
            envelope_ -= fadeStep;
            if (envelope_ <= 0.0) {
                envelope_ = 0.0;
                silenced_ = true;
                finished = true;
                std::fill(output, output + channels, 0.0f);
                continue;
            }
        }

        smoothedGain_ += (targetGain_ - smoothedGain_) * levelAlpha;
        double value = renderSample() * envelope_ * smoothedGain_;
        if (value > kGeneratorSampleCeiling) {
            value = kGeneratorSampleCeiling;
        } else if (value < -kGeneratorSampleCeiling) {
            value = -kGeneratorSampleCeiling;
        }
        const auto sample = static_cast<float>(value);
        for (std::uint32_t channel = 0; channel < channels; ++channel) {
            output[channel] = sample;
        }
    }
}

}  // namespace spectra
