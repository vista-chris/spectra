package com.spectra.data.session

import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedImpulseReflection
import com.spectra.model.TraceKind
import com.spectra.model.TracePayload
import com.spectra.model.TransferTracePayload
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Versioned, big-endian binary payload codec for session traces. No lossy text/JSON floats. */
object TraceCodec {
    const val VERSION = 1
    private const val KIND_TRANSFER = 1
    private const val KIND_IMPULSE = 2
    private const val MAX_ARRAY = 1_000_000

    fun encode(payload: TracePayload): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(VERSION)
            when (payload) {
                is TransferTracePayload -> encodeTransfer(out, payload)
                is ImpulseTracePayload -> encodeImpulse(out, payload)
            }
        }
        return bytes.toByteArray()
    }

    /** Returns null for an unknown version/kind or truncated/corrupt data. */
    fun decode(kind: TraceKind, payloadVersion: Int, bytes: ByteArray): TracePayload? {
        if (payloadVersion != VERSION) return null
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                if (input.readUnsignedByte() != VERSION) return null
                when (kind) {
                    TraceKind.TRANSFER -> decodeTransfer(input)
                    TraceKind.IMPULSE -> decodeImpulse(input)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeTransfer(out: DataOutputStream, payload: TransferTracePayload) {
        out.writeByte(KIND_TRANSFER)
        out.writeInt(payload.sampleRateHz)
        out.writeInt(payload.fftSize)
        out.writeInt(payload.hopSize)
        out.writeFloat(payload.binSpacingHz)
        out.writeInt(payload.averagingMillis)
        out.writeInt(payload.channelCount)
        out.writeBoolean(payload.alignmentEnabled)
        out.writeLong(payload.spectraComputed)
        out.writeInt(payload.delaySamples)
        out.writeFloat(payload.delayMs)
        out.writeFloat(payload.delayConfidence)
        out.writeInt(payload.binCount)
        writeFloats(out, payload.magnitudeDb)
        writeFloats(out, payload.phaseDeg)
        writeFloats(out, payload.coherence)
    }

    private fun decodeTransfer(input: DataInputStream): TransferTracePayload? {
        if (input.readUnsignedByte() != KIND_TRANSFER) return null
        val sampleRate = input.readInt()
        val fftSize = input.readInt()
        val hopSize = input.readInt()
        val spacing = input.readFloat()
        val averaging = input.readInt()
        val channelCount = input.readInt()
        val alignment = input.readBoolean()
        val computed = input.readLong()
        val delaySamples = input.readInt()
        val delayMs = input.readFloat()
        val confidence = input.readFloat()
        val binCount = input.readInt()
        if (sampleRate <= 0 || fftSize <= 0 || hopSize <= 0 || binCount < 0 || binCount > MAX_ARRAY) {
            return null
        }
        val magnitude = readFloats(input, binCount)
        val phase = readFloats(input, binCount)
        val coherence = readFloats(input, binCount)
        if (input.available() != 0) return null
        return TransferTracePayload(
            sampleRateHz = sampleRate,
            fftSize = fftSize,
            hopSize = hopSize,
            binSpacingHz = spacing,
            averagingMillis = averaging,
            channelCount = channelCount,
            alignmentEnabled = alignment,
            spectraComputed = computed,
            delaySamples = delaySamples,
            delayMs = delayMs,
            delayConfidence = confidence,
            magnitudeDb = magnitude,
            phaseDeg = phase,
            coherence = coherence,
        )
    }

    private fun encodeImpulse(out: DataOutputStream, payload: ImpulseTracePayload) {
        out.writeByte(KIND_IMPULSE)
        out.writeInt(payload.sampleRateHz)
        out.writeInt(payload.fftSize)
        out.writeFloat(payload.windowMillis)
        out.writeInt(payload.arrivalIndex)
        out.writeFloat(payload.arrivalMillis)
        out.writeFloat(payload.reliableFraction)
        out.writeFloat(payload.coherenceGate)
        out.writeInt(payload.impulse.size)
        writeFloats(out, payload.impulse)
        out.writeInt(payload.etcDb.size)
        writeFloats(out, payload.etcDb)
        out.writeInt(payload.reflections.size)
        payload.reflections.forEach { reflection ->
            out.writeFloat(reflection.relativeMillis)
            out.writeFloat(reflection.levelDb)
            out.writeFloat(reflection.extraDistanceMeters)
        }
        writeNullableFloat(out, payload.edtSeconds)
        writeNullableFloat(out, payload.t20Seconds)
        writeNullableFloat(out, payload.t30Seconds)
    }

    private fun decodeImpulse(input: DataInputStream): ImpulseTracePayload? {
        if (input.readUnsignedByte() != KIND_IMPULSE) return null
        val sampleRate = input.readInt()
        val fftSize = input.readInt()
        val windowMillis = input.readFloat()
        val arrivalIndex = input.readInt()
        val arrivalMillis = input.readFloat()
        val reliability = input.readFloat()
        val gate = input.readFloat()
        val impulseCount = input.readInt()
        if (sampleRate <= 0 || fftSize <= 0 || impulseCount < 0 || impulseCount > MAX_ARRAY) return null
        val impulse = readFloats(input, impulseCount)
        val etcCount = input.readInt()
        if (etcCount < 0 || etcCount > MAX_ARRAY) return null
        val etc = readFloats(input, etcCount)
        val reflectionCount = input.readInt()
        if (reflectionCount < 0 || reflectionCount > 1000) return null
        val reflections = ArrayList<SavedImpulseReflection>(reflectionCount)
        repeat(reflectionCount) {
            reflections += SavedImpulseReflection(
                relativeMillis = input.readFloat(),
                levelDb = input.readFloat(),
                extraDistanceMeters = input.readFloat(),
            )
        }
        val edt = readNullableFloat(input)
        val t20 = readNullableFloat(input)
        val t30 = readNullableFloat(input)
        if (input.available() != 0) return null
        return ImpulseTracePayload(
            sampleRateHz = sampleRate,
            fftSize = fftSize,
            windowMillis = windowMillis,
            arrivalIndex = arrivalIndex,
            arrivalMillis = arrivalMillis,
            reliableFraction = reliability,
            coherenceGate = gate,
            impulse = impulse,
            etcDb = etc,
            reflections = reflections,
            edtSeconds = edt,
            t20Seconds = t20,
            t30Seconds = t30,
        )
    }

    private fun writeFloats(out: DataOutputStream, values: FloatArray) {
        for (value in values) out.writeFloat(value)
    }

    private fun readFloats(input: DataInputStream, count: Int): FloatArray {
        val values = FloatArray(count)
        for (index in 0 until count) values[index] = input.readFloat()
        return values
    }

    private fun writeNullableFloat(out: DataOutputStream, value: Float?) {
        out.writeBoolean(value != null)
        if (value != null) out.writeFloat(value)
    }

    private fun readNullableFloat(input: DataInputStream): Float? =
        if (input.readBoolean()) input.readFloat() else null
}
