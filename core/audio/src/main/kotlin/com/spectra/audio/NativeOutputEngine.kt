package com.spectra.audio

import android.util.Log
import com.spectra.model.GeneratorSettings
import java.io.Closeable

/**
 * Thin synchronized JNI owner for the native AndroidOutputEngine. The Oboe output callback is
 * entirely in C++; this class is only touched by control/polling coroutines on worker threads.
 */
internal class NativeOutputEngine private constructor(
    private var handle: Long,
) : Closeable {
    private val lock = Any()

    fun start(preferredSampleRate: Int, deviceId: Int, settings: GeneratorSettings): Boolean =
        synchronized(lock) {
            handle != 0L && nativeStart(
                handle,
                preferredSampleRate,
                deviceId,
                settings.waveform.code,
                settings.sweepCurve.code,
                settings.frequencyHz,
                settings.sweepStartHz,
                settings.sweepEndHz,
                settings.sweepDurationSeconds,
                settings.levelDbFsRms,
            )
        }

    fun configure(settings: GeneratorSettings): Boolean = synchronized(lock) {
        handle != 0L && nativeConfigure(
            handle,
            settings.waveform.code,
            settings.sweepCurve.code,
            settings.frequencyHz,
            settings.sweepStartHz,
            settings.sweepEndHz,
            settings.sweepDurationSeconds,
            settings.levelDbFsRms,
        )
    }

    fun stop() = synchronized(lock) {
        if (handle != 0L) nativeStop(handle)
    }

    fun requestRestart() = synchronized(lock) {
        if (handle != 0L) nativeRequestRestart(handle)
    }

    fun readTelemetry(out: DoubleArray): Boolean = synchronized(lock) {
        handle != 0L &&
            out.size >= GENERATOR_TELEMETRY_SIZE &&
            nativeReadTelemetry(handle, out) == GENERATOR_TELEMETRY_SIZE
    }

    fun errorText(): String = synchronized(lock) {
        if (handle == 0L) "" else nativeErrorText(handle)
    }

    override fun close() = synchronized(lock) {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    private external fun nativeStart(
        handle: Long,
        preferredSampleRate: Int,
        deviceId: Int,
        waveform: Int,
        sweepCurve: Int,
        frequencyHz: Float,
        sweepStartHz: Float,
        sweepEndHz: Float,
        sweepDurationSeconds: Float,
        levelDbFsRms: Float,
    ): Boolean

    private external fun nativeConfigure(
        handle: Long,
        waveform: Int,
        sweepCurve: Int,
        frequencyHz: Float,
        sweepStartHz: Float,
        sweepEndHz: Float,
        sweepDurationSeconds: Float,
        levelDbFsRms: Float,
    ): Boolean

    private external fun nativeStop(handle: Long)
    private external fun nativeRequestRestart(handle: Long)
    private external fun nativeReadTelemetry(handle: Long, out: DoubleArray): Int
    private external fun nativeErrorText(handle: Long): String
    private external fun nativeDestroy(handle: Long)

    companion object {
        const val GENERATOR_TELEMETRY_SIZE = 18

        fun createOrNull(): NativeOutputEngine? = try {
            NativeBridge.ensureLoaded()
            val handle = nativeCreate()
            if (handle == 0L) null else NativeOutputEngine(handle)
        } catch (error: Throwable) {
            Log.e("SpectraAudio", "Native output engine initialization failed", error)
            null
        }

        @JvmStatic
        private external fun nativeCreate(): Long
    }
}
