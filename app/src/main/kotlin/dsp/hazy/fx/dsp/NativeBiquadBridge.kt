// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 JNI Bridge & Pure-Kotlin 6-Topology RBJ Fallback [v1.1.0-r12]
package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.BiquadFilterType
import dsp.hazy.fx.model.EqBand
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object NativeBiquadBridge {
    private var nativeLoaded: Boolean = false

    init {
        nativeLoaded = try {
            System.loadLibrary("hazyfx_dsp")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    @JvmStatic
    private external fun nativeGetEngineVersion(): String?

    @JvmStatic
    private external fun nativeComputeFrequencyResponseDb(
        centerFreqsHz: FloatArray,
        gainsDb: FloatArray,
        qFactors: FloatArray,
        filterTypes: IntArray,
        preampDb: Float,
        sampleRate: Float,
        numPoints: Int
    ): FloatArray?

    @JvmStatic
    private external fun nativeDecimateFftLogBins(
        rawFftBytes: ByteArray,
        sampleRate: Int,
        outBinCount: Int
    ): FloatArray?

    fun getEngineVersion(): String {
        if (nativeLoaded) {
            runCatching { nativeGetEngineVersion() }.getOrNull()?.let { return it }
        }
        return "v1.1.0-r12"
    }

    fun computeFrequencyResponseCurveDb(
        bands: List<EqBand>,
        preampDb: Float,
        sampleRate: Float = 48000.0f,
        numPoints: Int = 128
    ): List<Float> {
        val safePoints = numPoints.coerceIn(8, 512)
        val enabledBands = bands.filter { it.enabled }
        val freqs = enabledBands.map { it.frequencyHz }.toFloatArray()
        val gains = enabledBands.map { it.gainDb }.toFloatArray()
        val qs = enabledBands.map { it.qFactor }.toFloatArray()
        val types = enabledBands.map { it.filterType.id }.toIntArray()

        if (nativeLoaded) {
            runCatching {
                nativeComputeFrequencyResponseDb(freqs, gains, qs, types, preampDb, sampleRate, safePoints)
            }.getOrNull()?.let { return it.toList() }
        }

        val minLog = log10(20.0)
        val maxLog = log10(20000.0)
        val sr = sampleRate.toDouble().coerceIn(8000.0, 384000.0)

        return List(safePoints) { idx ->
            val ratio = idx.toDouble() / (safePoints - 1).toDouble()
            val probeHz = 10.0.pow(minLog + ratio * (maxLog - minLog))
            var totalDb = preampDb.toDouble()
            for (band in enabledBands) {
                totalDb += evaluateRbjBiquadDb(
                    filterType = band.filterType,
                    freqHz = band.frequencyHz.toDouble(),
                    gainDb = band.gainDb.toDouble(),
                    qFactor = band.qFactor.toDouble(),
                    probeFreqHz = probeHz,
                    sampleRate = sr
                )
            }
            totalDb.coerceIn(-24.0, 24.0).toFloat()
        }
    }

    fun evaluateRbjBiquadDb(
        filterType: BiquadFilterType,
        freqHz: Double,
        gainDb: Double,
        qFactor: Double,
        probeFreqHz: Double,
        sampleRate: Double = 48000.0
    ): Double {
        val safeSr = sampleRate.coerceIn(8000.0, 384000.0)
        val safeFreq = freqHz.coerceIn(10.0, 0.49 * safeSr)
        val safeQ = qFactor.coerceIn(0.1, 24.0)
        val safeGain = gainDb.coerceIn(-24.0, 24.0)

        val omega = 2.0 * PI * safeFreq / safeSr
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * safeQ)
        val aAmp = 10.0.pow(safeGain / 40.0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double

        when (filterType) {
            BiquadFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cs + twoSqrtAAlpha)
                b1 = 2.0 * aAmp * ((aAmp - 1.0) - (aAmp + 1.0) * cs)
                b2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cs - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) + (aAmp - 1.0) * cs + twoSqrtAAlpha
                a1 = -2.0 * ((aAmp - 1.0) + (aAmp + 1.0) * cs)
                a2 = (aAmp + 1.0) + (aAmp - 1.0) * cs - twoSqrtAAlpha
            }
            BiquadFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cs + twoSqrtAAlpha)
                b1 = -2.0 * aAmp * ((aAmp - 1.0) + (aAmp + 1.0) * cs)
                b2 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cs - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) - (aAmp - 1.0) * cs + twoSqrtAAlpha
                a1 = 2.0 * ((aAmp - 1.0) - (aAmp + 1.0) * cs)
                a2 = (aAmp + 1.0) - (aAmp - 1.0) * cs - twoSqrtAAlpha
            }
            BiquadFilterType.BAND_PASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cs
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.ALL_PASS -> {
                b0 = 1.0 - alpha
                b1 = -2.0 * cs
                b2 = 1.0 + alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.PEAKING -> {
                b0 = 1.0 + alpha * aAmp
                b1 = -2.0 * cs
                b2 = 1.0 - alpha * aAmp
                a0 = 1.0 + alpha / aAmp
                a1 = -2.0 * cs
                a2 = 1.0 - alpha / aAmp
            }
        }

        val invA0 = if (abs(a0) > 1e-12) 1.0 / a0 else 1.0
        val nb0 = b0 * invA0
        val nb1 = b1 * invA0
        val nb2 = b2 * invA0
        val na1 = a1 * invA0
        val na2 = a2 * invA0

        val w = 2.0 * PI * probeFreqHz / safeSr
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        val numReal = nb0 + nb1 * cosW + nb2 * cos2W
        val numImag = -(nb1 * sinW + nb2 * sin2W)
        val denReal = 1.0 + na1 * cosW + na2 * cos2W
        val denImag = -(na1 * sinW + na2 * sin2W)

        val numMagSq = numReal * numReal + numImag * numImag
        val denMagSq = max(1e-18, denReal * denReal + denImag * denImag)
        return 10.0 * log10(max(1e-18, numMagSq / denMagSq))
    }

    fun decimateFftLogBins(
        rawFftBytes: ByteArray,
        sampleRate: Int = 48000,
        outBinCount: Int = 64
    ): List<Float> {
        val safeBins = outBinCount.coerceIn(8, 128)
        if (nativeLoaded && rawFftBytes.size >= 4) {
            runCatching {
                nativeDecimateFftLogBins(rawFftBytes, sampleRate, safeBins)
            }.getOrNull()?.let { return it.toList() }
        }
        if (rawFftBytes.size < 4) return List(safeBins) { -90.0f }

        val numComplexBins = rawFftBytes.size / 2
        val sr = sampleRate.toDouble().coerceIn(8000.0, 192000.0)
        val nyquist = sr * 0.5
        val minLog = log10(20.0)
        val maxLog = log10(min(20000.0, nyquist))

        return List(safeBins) { b ->
            val r0 = b.toDouble() / safeBins.toDouble()
            val r1 = (b + 1).toDouble() / safeBins.toDouble()
            val f0 = 10.0.pow(minLog + r0 * (maxLog - minLog))
            val f1 = 10.0.pow(minLog + r1 * (maxLog - minLog))
            val k0 = floor(f0 / nyquist * (numComplexBins - 1)).toInt().coerceIn(1, numComplexBins - 1)
            val k1 = ceil(f1 / nyquist * (numComplexBins - 1)).toInt().coerceIn(k0, numComplexBins - 1)

            var maxMag = 0.0
            for (k in k0..k1) {
                val re = rawFftBytes[2 * k].toDouble()
                val im = rawFftBytes[2 * k + 1].toDouble()
                val mag = sqrt(re * re + im * im) / 128.0
                if (mag > maxMag) maxMag = mag
            }
            val db = if (maxMag > 1e-6) 20.0 * log10(maxMag) else -90.0
            db.coerceIn(-90.0, 0.0).toFloat()
        }
    }
}
