#include <jni.h>

#include <array>
#include <cstdint>
#include <memory>
#include <new>
#include <string>
#include <vector>

#include "android_input_engine.h"
#include "android_output_engine.h"

namespace {

constexpr jsize kTelemetrySize = 16;
constexpr jsize kRtaHeaderSize = 16;
constexpr jsize kSplHeaderSize = 8;
constexpr jsize kSplWeightingCount = 3;
constexpr jsize kSplValuesPerWeighting = 8;
constexpr jsize kSplBufferSize =
    kSplHeaderSize + kSplWeightingCount * kSplValuesPerWeighting;
constexpr jsize kGeneratorTelemetrySize = 18;
constexpr jsize kTransferHeaderSize = 16;

AndroidInputEngine* fromHandle(jlong handle) {
    return reinterpret_cast<AndroidInputEngine*>(static_cast<std::intptr_t>(handle));
}

AndroidOutputEngine* outputFromHandle(jlong handle) {
    return reinterpret_cast<AndroidOutputEngine*>(static_cast<std::intptr_t>(handle));
}

spectra::SignalSettings signalSettingsFromJni(jint waveform, jint sweepCurve, jfloat frequencyHz,
                                               jfloat sweepStartHz, jfloat sweepEndHz,
                                               jfloat sweepDurationSeconds,
                                               jfloat levelDbFsRms) {
    spectra::SignalSettings settings{};
    settings.waveform = static_cast<spectra::GeneratorWaveform>(
        static_cast<std::uint32_t>(waveform));
    settings.sweepCurve = static_cast<spectra::SweepCurve>(
        static_cast<std::uint32_t>(sweepCurve));
    settings.frequencyHz = static_cast<float>(frequencyHz);
    settings.sweepStartHz = static_cast<float>(sweepStartHz);
    settings.sweepEndHz = static_cast<float>(sweepEndHz);
    settings.sweepDurationSeconds = static_cast<float>(sweepDurationSeconds);
    settings.levelDbFsRms = static_cast<float>(levelDbFsRms);
    return settings;
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_spectra_audio_NativeBridge_nativeBuildInfo(JNIEnv* env, jclass /*clazz*/) {
    const std::string info = AndroidInputEngine::buildInfo();
    return env->NewStringUTF(info.c_str());
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeCreate(JNIEnv* /*env*/, jclass /*clazz*/) {
    try {
        auto* engine = new (std::nothrow) AndroidInputEngine();
        return reinterpret_cast<jlong>(engine);
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeDestroy(JNIEnv* /*env*/,
                                                       jobject /*thiz*/,
                                                       jlong handle) {
    delete fromHandle(handle);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeStart(JNIEnv* /*env*/,
                                                     jobject /*thiz*/,
                                                     jlong handle,
                                                     jint preferredSampleRate,
                                                     jint deviceId,
                                                     jint preferredChannels) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr) {
        return JNI_FALSE;
    }
    try {
        return engine->start(static_cast<std::int32_t>(preferredSampleRate),
                             static_cast<std::int32_t>(deviceId),
                             static_cast<std::int32_t>(preferredChannels))
                   ? JNI_TRUE
                   : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeStop(JNIEnv* /*env*/,
                                                    jobject /*thiz*/,
                                                    jlong handle) {
    if (AndroidInputEngine* engine = fromHandle(handle)) {
        engine->stop();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeRequestRestart(JNIEnv* /*env*/,
                                                              jobject /*thiz*/,
                                                              jlong handle) {
    if (AndroidInputEngine* engine = fromHandle(handle)) {
        engine->requestRestart();
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeReadTelemetry(JNIEnv* env,
                                                             jobject /*thiz*/,
                                                             jlong handle,
                                                             jdoubleArray out) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr || out == nullptr || env->GetArrayLength(out) < kTelemetrySize) {
        return;
    }

    const spectra::EngineTelemetry t = engine->telemetry();
    const std::array<jdouble, kTelemetrySize> values = {
        static_cast<jdouble>(t.state),
        static_cast<jdouble>(t.sampleRate),
        static_cast<jdouble>(t.channelCount),
        static_cast<jdouble>(t.framesPerBurst),
        static_cast<jdouble>(t.callbackFrames),
        static_cast<jdouble>(t.framesCaptured),
        static_cast<jdouble>(t.xRuns),
        static_cast<jdouble>(t.errorCode),
        static_cast<jdouble>(t.restartCount),
        static_cast<jdouble>(t.exclusive),
        static_cast<jdouble>(t.deviceId),
        static_cast<jdouble>(t.peakDb),
        static_cast<jdouble>(t.rmsDb),
        static_cast<jdouble>(t.elapsedMillis),
        static_cast<jdouble>(t.inputPreset),
        static_cast<jdouble>(t.sequence),
    };
    env->SetDoubleArrayRegion(out, 0, kTelemetrySize, values.data());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeErrorText(JNIEnv* env,
                                                         jobject /*thiz*/,
                                                         jlong handle) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr) {
        return env->NewStringUTF("");
    }
    const std::string text = engine->lastErrorText();
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeConfigureRta(JNIEnv* /*env*/,
                                                              jobject /*thiz*/,
                                                              jlong handle,
                                                              jint fftSize,
                                                              jint bandFraction,
                                                              jint averagingMillis,
                                                              jint weighting,
                                                              jboolean peakHold) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr) return JNI_FALSE;
    spectra::RtaConfig config{};
    config.fftSize = static_cast<std::uint32_t>(fftSize);
    config.bandFraction = static_cast<std::uint32_t>(bandFraction);
    config.averagingMillis = static_cast<std::uint32_t>(averagingMillis);
    config.weighting = static_cast<spectra::RtaWeighting>(static_cast<std::uint32_t>(weighting));
    config.peakHold = peakHold == JNI_TRUE;
    return engine->configureRta(config) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeResetRtaPeakHold(JNIEnv* /*env*/,
                                                                  jobject /*thiz*/,
                                                                  jlong handle) {
    if (AndroidInputEngine* engine = fromHandle(handle)) {
        engine->resetRtaPeakHold();
    }
}

/**
 * Pack the newest RTA frame into a caller-provided reusable double array. Layout:
 *   header[16] = { sequence, sampleRate, fftSize, hopSize, binCount, bandCount, bandFraction,
 *                  binSpacingHz, averagingMillis, weighting, peakHoldEnabled, enbw,
 *                  spectraComputed, 0, 0, 0 }
 *   spectrumDb[binCount], peakHoldDb[binCount], bandDb[bandCount], bandPeakDb[bandCount],
 *   bandCentreHz[bandCount].
 * Returns the number of doubles written, or 0 on an unusable argument/buffer.
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeReadRta(JNIEnv* env,
                                                        jobject /*thiz*/,
                                                        jlong handle,
                                                        jdoubleArray out) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr || out == nullptr) return 0;
    const jsize capacity = env->GetArrayLength(out);
    if (capacity < kRtaHeaderSize) return 0;

    spectra::RtaFrame frame{};
    engine->rtaFrame(frame);
    const std::int64_t required =
        static_cast<std::int64_t>(kRtaHeaderSize) +
        2LL * static_cast<std::int64_t>(frame.binCount) +
        3LL * static_cast<std::int64_t>(frame.bandCount);
    if (required < kRtaHeaderSize || required > capacity) return 0;
    const auto count = static_cast<jsize>(required);

    thread_local std::vector<jdouble> packed;
    packed.assign(static_cast<std::size_t>(count), 0.0);
    packed[0] = static_cast<jdouble>(frame.sequence);
    packed[1] = static_cast<jdouble>(frame.sampleRate);
    packed[2] = static_cast<jdouble>(frame.fftSize);
    packed[3] = static_cast<jdouble>(frame.hopSize);
    packed[4] = static_cast<jdouble>(frame.binCount);
    packed[5] = static_cast<jdouble>(frame.bandCount);
    packed[6] = static_cast<jdouble>(frame.bandFraction);
    packed[7] = static_cast<jdouble>(frame.binSpacingHz);
    packed[8] = static_cast<jdouble>(frame.averagingMillis);
    packed[9] = static_cast<jdouble>(frame.weighting);
    packed[10] = static_cast<jdouble>(frame.peakHoldEnabled);
    packed[11] = static_cast<jdouble>(frame.enbw);
    packed[12] = static_cast<jdouble>(frame.spectraComputed);

    std::size_t cursor = static_cast<std::size_t>(kRtaHeaderSize);
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        packed[cursor++] = static_cast<jdouble>(frame.spectrumDb[i]);
    }
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        packed[cursor++] = static_cast<jdouble>(frame.peakHoldDb[i]);
    }
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        packed[cursor++] = static_cast<jdouble>(frame.bandDb[i]);
    }
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        packed[cursor++] = static_cast<jdouble>(frame.bandPeakDb[i]);
    }
    for (std::uint32_t i = 0; i < frame.bandCount; ++i) {
        packed[cursor++] = static_cast<jdouble>(frame.bandCentreHz[i]);
    }

    env->SetDoubleArrayRegion(out, 0, count, packed.data());
    return count;
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeResetSplMeasurement(JNIEnv* /*env*/,
                                                                    jobject /*thiz*/,
                                                                    jlong handle) {
    if (AndroidInputEngine* engine = fromHandle(handle)) {
        engine->resetSplMeasurement();
    }
}

/**
 * Pack the newest SPL detector frame into a caller-provided reusable double array.
 *   header[8] = { sequence, sampleRate, elapsedMillis, sampleCount, floorDb,
 *                 weightingFit (1 fitted / 0 plain bilinear), weightingCount (=3), 0 }
 *   then for weighting Z, A, C in that order, 8 values each:
 *     { fastDb, slowDb, fastMaxDb, slowMaxDb, fastMinDb, slowMinDb, peakDb, leqDb } (dBFS).
 * Returns the number of doubles written (32) or 0 on an unusable argument/buffer.
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeReadSpl(JNIEnv* env,
                                                        jobject /*thiz*/,
                                                        jlong handle,
                                                        jdoubleArray out) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr || out == nullptr) return 0;
    if (env->GetArrayLength(out) < kSplBufferSize) return 0;

    spectra::SplFrame frame{};
    engine->splFrame(frame);
    std::array<jdouble, kSplBufferSize> packed{};
    packed[0] = static_cast<jdouble>(frame.sequence);
    packed[1] = static_cast<jdouble>(frame.sampleRate);
    packed[2] = static_cast<jdouble>(frame.elapsedMillis);
    packed[3] = static_cast<jdouble>(frame.sampleCount);
    packed[4] = static_cast<jdouble>(frame.floorDb);
    packed[5] = static_cast<jdouble>(frame.weightingFit);
    packed[6] = static_cast<jdouble>(kSplWeightingCount);
    packed[7] = 0.0;

    std::size_t cursor = static_cast<std::size_t>(kSplHeaderSize);
    for (std::size_t weighting = 0; weighting < spectra::kSplWeightingCount; ++weighting) {
        packed[cursor++] = static_cast<jdouble>(frame.fastDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.slowDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.fastMaxDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.slowMaxDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.fastMinDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.slowMinDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.peakDb[weighting]);
        packed[cursor++] = static_cast<jdouble>(frame.leqDb[weighting]);
    }
    env->SetDoubleArrayRegion(out, 0, kSplBufferSize, packed.data());
    return kSplBufferSize;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeConfigureTransfer(JNIEnv* /*env*/,
                                                                    jobject /*thiz*/,
                                                                    jlong handle,
                                                                    jint fftSize,
                                                                    jint averagingMillis,
                                                                    jboolean alignmentEnabled) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr) return JNI_FALSE;
    spectra::TransferConfig config{};
    config.fftSize = static_cast<std::uint32_t>(fftSize);
    config.averagingMillis = static_cast<std::uint32_t>(averagingMillis);
    config.alignmentEnabled = alignmentEnabled == JNI_TRUE;
    return engine->configureTransfer(config) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeResetTransfer(JNIEnv* /*env*/,
                                                               jobject /*thiz*/,
                                                               jlong handle) {
    if (AndroidInputEngine* engine = fromHandle(handle)) engine->resetTransfer();
}

/**
 * Pack the newest transfer-function frame into a caller-provided reusable double array.
 * header[16] = { sequence, sampleRate, fftSize, hopSize, binCount, averagingMillis, channelCount,
 *                alignmentEnabled, spectraComputed, binSpacingHz, estimatedDelaySamples,
 *                delayConfidence, estimatedDelayMs, 0, 0, 0 }
 * then magnitudeDb[binCount], phaseDeg[binCount], coherence[binCount].
 * Positive delay means channel 2 (measurement) lags channel 1 (reference). Returns doubles written
 * or 0 for an invalid argument/buffer.
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_spectra_audio_NativeInputEngine_nativeReadTransfer(JNIEnv* env,
                                                              jobject /*thiz*/,
                                                              jlong handle,
                                                              jdoubleArray out) {
    AndroidInputEngine* engine = fromHandle(handle);
    if (engine == nullptr || out == nullptr) return 0;
    const jsize capacity = env->GetArrayLength(out);
    if (capacity < kTransferHeaderSize) return 0;

    thread_local spectra::TransferFrame frame{};
    engine->transferFrame(frame);
    if (frame.binCount > spectra::kTransferMaxBins) return 0;
    const std::int64_t required =
        static_cast<std::int64_t>(kTransferHeaderSize) +
        3LL * static_cast<std::int64_t>(frame.binCount);
    if (required < kTransferHeaderSize || required > capacity) return 0;
    const auto count = static_cast<jsize>(required);
    thread_local std::vector<jdouble> packed;
    packed.assign(static_cast<std::size_t>(count), 0.0);
    packed[0] = static_cast<jdouble>(frame.sequence);
    packed[1] = static_cast<jdouble>(frame.sampleRate);
    packed[2] = static_cast<jdouble>(frame.fftSize);
    packed[3] = static_cast<jdouble>(frame.hopSize);
    packed[4] = static_cast<jdouble>(frame.binCount);
    packed[5] = static_cast<jdouble>(frame.averagingMillis);
    packed[6] = static_cast<jdouble>(frame.channelCount);
    packed[7] = static_cast<jdouble>(frame.alignmentEnabled);
    packed[8] = static_cast<jdouble>(frame.spectraComputed);
    packed[9] = static_cast<jdouble>(frame.binSpacingHz);
    packed[10] = static_cast<jdouble>(frame.estimatedDelaySamples);
    packed[11] = static_cast<jdouble>(frame.delayConfidence);
    packed[12] = static_cast<jdouble>(frame.estimatedDelayMs);
    std::size_t cursor = static_cast<std::size_t>(kTransferHeaderSize);
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        packed[cursor + i] = static_cast<jdouble>(frame.magnitudeDb[i]);
    }
    cursor += frame.binCount;
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        packed[cursor + i] = static_cast<jdouble>(frame.phaseDeg[i]);
    }
    cursor += frame.binCount;
    for (std::uint32_t i = 0; i < frame.binCount; ++i) {
        packed[cursor + i] = static_cast<jdouble>(frame.coherence[i]);
    }
    env->SetDoubleArrayRegion(out, 0, count, packed.data());
    return count;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeCreate(JNIEnv* /*env*/, jclass /*clazz*/) {
    try {
        auto* engine = new (std::nothrow) AndroidOutputEngine();
        return reinterpret_cast<jlong>(engine);
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeDestroy(JNIEnv* /*env*/, jobject /*thiz*/,
                                                         jlong handle) {
    delete outputFromHandle(handle);
}

/**
 * Open the selected output stream and start a validated generator configuration.
 * deviceId 0 selects Android's default output route; a positive ID is passed to Oboe's builder.
 */
extern "C" JNIEXPORT jboolean JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeStart(
    JNIEnv* /*env*/, jobject /*thiz*/, jlong handle, jint preferredSampleRate, jint deviceId,
    jint waveform, jint sweepCurve, jfloat frequencyHz, jfloat sweepStartHz, jfloat sweepEndHz,
    jfloat sweepDurationSeconds, jfloat levelDbFsRms) {
    AndroidOutputEngine* engine = outputFromHandle(handle);
    if (engine == nullptr) return JNI_FALSE;
    try {
        const spectra::SignalSettings settings = signalSettingsFromJni(
            waveform, sweepCurve, frequencyHz, sweepStartHz, sweepEndHz, sweepDurationSeconds,
            levelDbFsRms);
        return engine->start(static_cast<std::int32_t>(preferredSampleRate),
                             static_cast<std::int32_t>(deviceId), settings)
            ? JNI_TRUE
            : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeConfigure(
    JNIEnv* /*env*/, jobject /*thiz*/, jlong handle, jint waveform, jint sweepCurve,
    jfloat frequencyHz, jfloat sweepStartHz, jfloat sweepEndHz, jfloat sweepDurationSeconds,
    jfloat levelDbFsRms) {
    AndroidOutputEngine* engine = outputFromHandle(handle);
    if (engine == nullptr) return JNI_FALSE;
    const spectra::SignalSettings settings = signalSettingsFromJni(
        waveform, sweepCurve, frequencyHz, sweepStartHz, sweepEndHz, sweepDurationSeconds,
        levelDbFsRms);
    return engine->configure(settings) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeStop(JNIEnv* /*env*/, jobject /*thiz*/,
                                                      jlong handle) {
    if (AndroidOutputEngine* engine = outputFromHandle(handle)) engine->stop();
}

extern "C" JNIEXPORT void JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeRequestRestart(JNIEnv* /*env*/,
                                                               jobject /*thiz*/, jlong handle) {
    if (AndroidOutputEngine* engine = outputFromHandle(handle)) engine->requestRestart();
}

/**
 * Pack output telemetry into a caller-owned reusable array of 18 doubles:
 * { sequence, state, sampleRate, channelCount, framesPerBurst, callbackFrames, framesRendered,
 *   elapsedMillis, xRuns, errorCode, restartCount, exclusive, deviceId, signalActive,
 *   clippedSamples, peakDb, rmsDb, 0 }.
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeReadTelemetry(JNIEnv* env, jobject /*thiz*/,
                                                               jlong handle, jdoubleArray out) {
    AndroidOutputEngine* engine = outputFromHandle(handle);
    if (engine == nullptr || out == nullptr) return 0;
    if (env->GetArrayLength(out) < kGeneratorTelemetrySize) return 0;
    const GeneratorTelemetry t = engine->telemetry();
    const std::array<jdouble, kGeneratorTelemetrySize> packed = {
        static_cast<jdouble>(t.sequence),
        static_cast<jdouble>(t.state),
        static_cast<jdouble>(t.sampleRate),
        static_cast<jdouble>(t.channelCount),
        static_cast<jdouble>(t.framesPerBurst),
        static_cast<jdouble>(t.callbackFrames),
        static_cast<jdouble>(t.framesRendered),
        static_cast<jdouble>(t.elapsedMillis),
        static_cast<jdouble>(t.xRuns),
        static_cast<jdouble>(t.errorCode),
        static_cast<jdouble>(t.restartCount),
        static_cast<jdouble>(t.exclusive),
        static_cast<jdouble>(t.deviceId),
        static_cast<jdouble>(t.signalActive),
        static_cast<jdouble>(t.clippedSamples),
        static_cast<jdouble>(t.peakDb),
        static_cast<jdouble>(t.rmsDb),
        0.0,
    };
    env->SetDoubleArrayRegion(out, 0, kGeneratorTelemetrySize, packed.data());
    return kGeneratorTelemetrySize;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_spectra_audio_NativeOutputEngine_nativeErrorText(JNIEnv* env, jobject /*thiz*/,
                                                           jlong handle) {
    AndroidOutputEngine* engine = outputFromHandle(handle);
    if (engine == nullptr) return env->NewStringUTF("");
    const std::string text = engine->lastErrorText();
    return env->NewStringUTF(text.c_str());
}
