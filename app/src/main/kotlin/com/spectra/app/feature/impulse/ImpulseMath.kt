package com.spectra.app.feature.impulse

import com.spectra.model.TransferSpectrum
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A reflection peak in the energy-time curve after the direct arrival. */
data class ImpulseReflection(
    val relativeMillis: Float,
    val levelDb: Float,
    val extraDistanceMeters: Float,
)

/**
 * Phase 6 time-domain result derived from one coherent dual-channel H1 snapshot.
 * [impulse] is bipolar and uncalibrated; [etcDb] is the energy-time curve (smoothed squared
 * impulse energy in dB) relative to its peak. RT60 values are estimates, not a claim of standard-compliant room acoustics, and are
 * bounded by [windowMillis].
 */
data class ImpulseResult(
    val sampleRateHz: Int,
    val fftSize: Int,
    val windowMillis: Float,
    val arrivalIndex: Int,
    val arrivalMillis: Float,
    val impulse: FloatArray,
    val etcDb: FloatArray,
    val reliableFraction: Float,
    val coherenceGate: Float,
    val reflections: List<ImpulseReflection>,
    val edtSeconds: Float?,
    val t20Seconds: Float?,
    val t30Seconds: Float?,
) {
    val rt60Seconds: Float? get() = t30Seconds ?: t20Seconds
}

/**
 * Reconstructs a time-domain impulse response from the real dual-channel H1 transfer function.
 * Bins below [coherenceGate] are excluded rather than treated as valid phase/magnitude. The
 * inverse FFT is Hermitian-mirrored; ETC uses the squared instantaneous impulse energy
 * (10 log10(h[n]^2 / peak)).
 * Delay/reflection/RT60 estimates are derived only from this measured result, never synthesized.
 */
object ImpulseMath {
    private const val SPEED_OF_SOUND_MPS = 343.0
    const val DEFAULT_COHERENCE_GATE = 0.5f
    const val DEFAULT_REFLECTION_THRESHOLD_DB = -24f

    fun capture(
        spectrum: TransferSpectrum,
        coherenceGate: Float = DEFAULT_COHERENCE_GATE,
        reflectionThresholdDb: Float = DEFAULT_REFLECTION_THRESHOLD_DB,
        maxReflections: Int = 6,
    ): ImpulseResult? {
        if (!spectrum.isDualChannel) return null
        val n = spectrum.fftSize
        if (n < 16 || (n and (n - 1)) != 0) return null
        val half = n / 2
        val bins = minOf(spectrum.binCount, half - 1)
        if (bins < 4 || spectrum.sampleRateHz <= 0) return null
        val spacing = spectrum.binSpacingHz
        if (!spacing.isFinite() || spacing <= 0f) return null
        val gate = coherenceGate.coerceIn(0f, 1f)

        val hRe = DoubleArray(n)
        val hIm = DoubleArray(n)
        var totalBins = 0
        var reliableBins = 0
        for (k in 1..bins) {
            val index = k - 1
            val hz = k * spacing
            val candidate = hz >= 20f && hz <= minOf(20_000f, spectrum.sampleRateHz * 0.49f)
            if (candidate) totalBins++
            val coherence = spectrum.coherence[index]
            if (candidate && coherence >= gate && coherence.isFinite()) reliableBins++
            val db = spectrum.magnitudeDb[index]
            val phase = spectrum.phaseDeg[index]
            if (!db.isFinite() || !phase.isFinite() || !coherence.isFinite() || coherence < gate) continue
            val magnitude = 10.0.pow(db.toDouble() / 20.0)
            if (!magnitude.isFinite() || magnitude <= 0.0) continue
            val radians = Math.toRadians(phase.toDouble())
            hRe[k] = magnitude * cos(radians)
            hIm[k] = magnitude * sin(radians)
        }
        if (reliableBins == 0) return null
        // TransferFrame stores bins 1..N/2-1. For a real-valued IR, DC and Nyquist are real;
        // estimate them from the nearest measured bin's magnitude so the inverse FFT does not
        // introduce a large DC pedestal / alternating edge error.
        fun edgeMagnitude(index: Int): Double {
            val db = spectrum.magnitudeDb[index]
            val coherence = spectrum.coherence[index]
            if (!db.isFinite() || !coherence.isFinite() || coherence < gate) return 0.0
            val value = 10.0.pow(db.toDouble() / 20.0)
            return if (value.isFinite()) value else 0.0
        }
        hRe[0] = edgeMagnitude(0)
        if (bins == half - 1) hRe[half] = edgeMagnitude(bins - 1)
        for (k in 1 until half) {
            hRe[n - k] = hRe[k]
            hIm[n - k] = -hIm[k]
        }

        val impulseRe = hRe.copyOf()
        val impulseIm = hIm.copyOf()
        fft(impulseRe, impulseIm, inverse = true)
        val impulseValues = DoubleArray(n) { index ->
            val value = impulseRe[index]
            if (value.isFinite()) value else 0.0
        }
        // Energy-time curve: triangular-smoothed squared IR energy. The 0.8 ms kernel bridges
        // oscillatory zeros of band-limited IRs without the circular Hilbert tail that an
        // analytic-signal envelope would leave at the end of the captured window.
        val instantaneousEnergy = DoubleArray(n) { index -> impulseValues[index] * impulseValues[index] }
        val smoothingRadius = maxOf(1, (spectrum.sampleRateHz * 0.0004).roundToInt())
        val fullSmoothingWeight = (smoothingRadius + 1.0) * (smoothingRadius + 1.0)
        val envelope = DoubleArray(n) { index ->
            var weightedEnergy = 0.0
            // Centered triangular energy kernel keeps reflection peaks at their measured delays.
            for (offset in -smoothingRadius..smoothingRadius) {
                val source = index + offset
                if (source !in 0 until n) continue
                val weight = (smoothingRadius + 1 - abs(offset)).toDouble()
                weightedEnergy += instantaneousEnergy[source] * weight
            }
            sqrt(weightedEnergy / fullSmoothingWeight)
        }
        val impulse = FloatArray(n) { index -> impulseValues[index].toFloat() }
        var peak = 0.0
        var arrivalIndex = 0
        for (i in envelope.indices) {
            if (envelope[i] > peak) {
                peak = envelope[i]
                arrivalIndex = i
            }
        }
        if (!(peak > 1.0e-15)) return null
        val etcDb = FloatArray(n) { index ->
            val ratio = (envelope[index] / peak).coerceAtLeast(1.0e-6)
            (20.0 * log10(ratio)).toFloat()
        }

        val relativeFloored = 10.0.pow(reflectionThresholdDb.toDouble() / 20.0) * peak
        val minimumGap = maxOf(1, (spectrum.sampleRateHz * 0.0005).roundToInt())
        val minimumReflectionSeparation = maxOf(1, (spectrum.sampleRateHz * 0.0008).roundToInt())
        data class Candidate(val index: Int, val envelope: Double)
        val candidates = ArrayList<Candidate>()
        for (i in (arrivalIndex + minimumGap) until n - 1) {
            if (envelope[i] < relativeFloored) continue
            if (envelope[i] >= envelope[i - 1] && envelope[i] > envelope[i + 1]) {
                candidates += Candidate(i, envelope[i])
            }
        }
        val chosen = ArrayList<Candidate>()
        for (candidate in candidates.sortedByDescending { it.envelope }) {
            if (chosen.any { abs(it.index - candidate.index) < minimumReflectionSeparation }) continue
            chosen += candidate
            if (chosen.size >= maxReflections) break
        }
        val reflections = chosen.sortedBy { it.index }.map { candidate ->
            val relativeSamples = candidate.index - arrivalIndex
            val levelDb = 20.0 * log10((candidate.envelope / peak).coerceAtLeast(1.0e-6))
            ImpulseReflection(
                relativeMillis = (relativeSamples * 1000.0 / spectrum.sampleRateHz).toFloat(),
                levelDb = levelDb.toFloat(),
                extraDistanceMeters = (relativeSamples * SPEED_OF_SOUND_MPS / spectrum.sampleRateHz).toFloat(),
            )
        }

        // Schroeder backward-integrated decay from the direct arrival to the end of the IR window.
        val cumulative = DoubleArray(n + 1)
        for (i in n - 1 downTo arrivalIndex) {
            cumulative[i] = cumulative[i + 1] + envelope[i] * envelope[i]
        }
        val total = cumulative[arrivalIndex]
        fun decayDb(index: Int): Double =
            if (total <= 0.0) -120.0 else 10.0 * log10((cumulative[index] / total).coerceAtLeast(1.0e-12))

        fun fit(lowDb: Float, highDb: Float): Float? {
            if (decayDb(n - 1) > lowDb) return null
            var count = 0
            var sumX = 0.0
            var sumY = 0.0
            var sumXX = 0.0
            var sumXY = 0.0
            for (i in arrivalIndex until n) {
                val db = decayDb(i)
                if (db > highDb || db < lowDb) continue
                val x = (i - arrivalIndex).toDouble() / spectrum.sampleRateHz
                val y = db
                count++
                sumX += x
                sumY += y
                sumXX += x * x
                sumXY += x * y
            }
            if (count < 12) return null
            val denominator = count * sumXX - sumX * sumX
            if (abs(denominator) < 1.0e-18) return null
            val slope = (count * sumXY - sumX * sumY) / denominator // dB per second
            if (!slope.isFinite() || slope >= -1.0e-3) return null
            val seconds = (-60.0 / slope).toFloat()
            return if (seconds.isFinite() && seconds > 0f) seconds else null
        }

        val edt = fit(-10f, -0.05f)
        val t20 = fit(-25f, -5f)
        val t30 = fit(-35f, -5f)

        return ImpulseResult(
            sampleRateHz = spectrum.sampleRateHz,
            fftSize = n,
            windowMillis = n * 1000f / spectrum.sampleRateHz,
            arrivalIndex = arrivalIndex,
            arrivalMillis = arrivalIndex * 1000f / spectrum.sampleRateHz,
            impulse = impulse,
            etcDb = etcDb,
            reliableFraction = if (totalBins == 0) 0f else reliableBins.toFloat() / totalBins,
            coherenceGate = gate,
            reflections = reflections,
            edtSeconds = edt,
            t20Seconds = t20,
            t30Seconds = t30,
        )
    }

    /**
 * In-place radix-2 FFT used for the H1→IR inverse transform. [inverse] divides by
     * the transform length. Exposed internally so unit tests can build synthetic measured spectra.
     */
    internal fun fft(real: DoubleArray, imag: DoubleArray, inverse: Boolean) {
        val n = real.size
        require(n == imag.size && n > 0 && (n and (n - 1)) == 0) { "FFT size must be a power of two" }
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = (if (inverse) 2.0 else -2.0) * Math.PI / len
            val stepRe = cos(angle)
            val stepIm = sin(angle)
            var block = 0
            while (block < n) {
                var wr = 1.0
                var wi = 0.0
                val half = len / 2
                for (k in 0 until half) {
                    val a = block + k
                    val b = a + half
                    val tr = wr * real[b] - wi * imag[b]
                    val ti = wr * imag[b] + wi * real[b]
                    real[b] = real[a] - tr
                    imag[b] = imag[a] - ti
                    real[a] += tr
                    imag[a] += ti
                    val nextWr = wr * stepRe - wi * stepIm
                    wi = wr * stepIm + wi * stepRe
                    wr = nextWr
                }
                block += len
            }
            len = len shl 1
        }
        if (inverse) {
            for (i in 0 until n) {
                real[i] /= n
                imag[i] /= n
            }
        }
    }
}
