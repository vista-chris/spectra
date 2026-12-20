package com.spectra.audio

import android.util.Log
import java.io.Closeable

/**
 * Thin, synchronized JNI owner for the native AndroidInputEngine.
 *
 * Audio callbacks never enter this class; they run entirely in C++ and communicate via the
 * lock-free telemetry buffer. Calls here are made on a worker/polling coroutine only.
 */
internal class NativeInputEngine private constructor(
    private var handle: Long,
) : Closeable {
    private val lock = Any()

    fun start(
        preferredSampleRate: Int,
        deviceId: Int = 0,
        preferredChannels: Int = 1,
    ): Boolean = synchronized(lock) {
        handle != 0L && nativeStart(handle, preferredSampleRate, deviceId, preferredChannels)
    }

    fun stop() = synchronized(lock) {
        if (handle != 0L) nativeStop(handle)
    }

    fun requestRestart() = synchronized(lock) {
        if (handle != 0L) nativeRequestRestart(handle)
    }

    fun readTelemetry(out: DoubleArray): Boolean = synchronized(lock) {
        if (handle == 0L || out.size < TELEMETRY_SIZE) {
            false
        } else {
            nativeReadTelemetry(handle, out)
            true
        }
    }

    fun errorText(): String = synchronized(lock) {
        if (handle == 0L) "" else nativeErrorText(handle)
    }

    fun configureRta(
        fftSize: Int,
        bandFraction: Int,
        averagingMillis: Int,
        weightingCode: Int,
        peakHold: Boolean,
    ): Boolean = synchronized(lock) {
        handle != 0L &&
            nativeConfigureRta(
                handle,
                fftSize,
                bandFraction,
                averagingMillis,
                weightingCode,
                peakHold,
            )
    }

    /** Returns the number of doubles written to [out]; 0 means unavailable/invalid. */
    fun readRta(out: DoubleArray): Int = synchronized(lock) {
        if (handle == 0L || out.size < RTA_BUFFER_SIZE) 0 else nativeReadRta(handle, out)
    }

    fun resetRtaPeakHold() = synchronized(lock) {
        if (handle != 0L) nativeResetRtaPeakHold(handle)
    }

    /** Returns the number of doubles written to [out]; 0 means unavailable/invalid. */
    fun readSpl(out: DoubleArray): Int = synchronized(lock) {
        if (handle == 0L || out.size < SPL_BUFFER_SIZE) 0 else nativeReadSpl(handle, out)
    }

    fun resetSplMeasurement() = synchronized(lock) {
        if (handle != 0L) nativeResetSplMeasurement(handle)
    }

    fun configureTransfer(
        fftSize: Int,
        averagingMillis: Int,
        alignmentEnabled: Boolean,
    ): Boolean = synchronized(lock) {
        handle != 0L &&
            nativeConfigureTransfer(handle, fftSize, averagingMillis, alignmentEnabled)
    }

    /** Returns the number of doubles written to [out]; 0 means unavailable/invalid. */
    fun readTransfer(out: DoubleArray): Int = synchronized(lock) {
        if (handle == 0L || out.size < TRANSFER_BUFFER_SIZE) {
            0
        } else {
            nativeReadTransfer(handle, out)
        }
    }

    fun resetTransfer() = synchronized(lock) {
        if (handle != 0L) nativeResetTransfer(handle)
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
        preferredChannels: Int,
    ): Boolean
    private external fun nativeStop(handle: Long)
    private external fun nativeRequestRestart(handle: Long)
    private external fun nativeReadTelemetry(handle: Long, out: DoubleArray)
    private external fun nativeErrorText(handle: Long): String
    private external fun nativeConfigureRta(
        handle: Long,
        fftSize: Int,
        bandFraction: Int,
        averagingMillis: Int,
        weightingCode: Int,
        peakHold: Boolean,
    ): Boolean
    private external fun nativeReadRta(handle: Long, out: DoubleArray): Int
    private external fun nativeResetRtaPeakHold(handle: Long)
    private external fun nativeReadSpl(handle: Long, out: DoubleArray): Int
    private external fun nativeResetSplMeasurement(handle: Long)
    private external fun nativeConfigureTransfer(
        handle: Long,
        fftSize: Int,
        averagingMillis: Int,
        alignmentEnabled: Boolean,
    ): Boolean
    private external fun nativeReadTransfer(handle: Long, out: DoubleArray): Int
    private external fun nativeResetTransfer(handle: Long)
    private external fun nativeDestroy(handle: Long)

    companion object {
        const val TELEMETRY_SIZE = 16
        const val RTA_HEADER_SIZE = 16
        const val RTA_MAX_BINS = 8191
        const val RTA_MAX_BANDS = 256
        const val RTA_BUFFER_SIZE = RTA_HEADER_SIZE + 2 * RTA_MAX_BINS + 3 * RTA_MAX_BANDS
        const val SPL_HEADER_SIZE = 8
        const val SPL_WEIGHTING_COUNT = 3
        const val SPL_VALUES_PER_WEIGHTING = 8
        const val SPL_BUFFER_SIZE = SPL_HEADER_SIZE + SPL_WEIGHTING_COUNT * SPL_VALUES_PER_WEIGHTING
        const val TRANSFER_HEADER_SIZE = 16
        const val TRANSFER_MAX_BINS = 8191
        const val TRANSFER_BUFFER_SIZE = TRANSFER_HEADER_SIZE + 3 * TRANSFER_MAX_BINS

        fun createOrNull(): NativeInputEngine? = try {
            // The JNI entry points live on this class while System.loadLibrary lives on
            // NativeBridge. Force that initializer before invoking nativeCreate(); otherwise the
            // first native lookup fails with "No implementation found".
            NativeBridge.ensureLoaded()
            val handle = nativeCreate()
            if (handle == 0L) null else NativeInputEngine(handle)
        } catch (error: Throwable) {
            // UnsatisfiedLinkError on an unsupported ABI, or native initialization failure.
            Log.e("SpectraAudio", "Native input engine initialization failed", error)
            null
        }

        @JvmStatic
        private external fun nativeCreate(): Long
    }
}
