// [v1.0.0-r8] fix(dsp): add JNI nativeGetEngineVersion introspection with pure-Kotlin fallback
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.EqBand
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

object NativeBiquadBridge {

    private var nativeLoaded = false

    init {
        nativeLoaded = try {
            System.loadLibrary("hazyfx_dsp")
            true
        } catch (_: Throwable) {
            false
        }
    }

    private external fun nativeGetEngineVersion(): String

    private external fun nativeComputeMagnitudeCurve(
        centerFreqsHz: FloatArray,
        gainsDb: FloatArray,
        qFactors: FloatArray,
        preampDb: Float,
        sampleRate: Float,
        numPoints: Int
    ): FloatArray

    fun getEngineVersion(fallbackVersion: String = "v1.0.0-r8"): String {
        if (nativeLoaded) {
            return try {
                nativeGetEngineVersion()
            } catch (_: Throwable) {
                fallbackVersion
            }
        }
        return fallbackVersion
    }

    fun computeFrequencyResponseCurveDb(
        bands: List<EqBand>,
        preampDb: Float,
        sampleRate: Float = 48000.0f,
        numPoints: Int = 128
    ): List<Float> {
        val activeBands = bands.filter { it.enabled }
        val freqs = activeBands.map { it.centerFreqHz }.toFloatArray()
        val gains = activeBands.map { it.gainDb }.toFloatArray()
        val qs = activeBands.map { it.qFactor }.toFloatArray()

        if (nativeLoaded) {
            return try {
                nativeComputeMagnitudeCurve(freqs, gains, qs, preampDb, sampleRate, numPoints).toList()
            } catch (_: Throwable) {
                computePureKotlinCurve(activeBands, preampDb, sampleRate, numPoints)
            }
        }
        return computePureKotlinCurve(activeBands, preampDb, sampleRate, numPoints)
    }

    internal fun computePureKotlinCurve(
        bands: List<EqBand>,
        preampDb: Float,
        sampleRate: Float = 48000.0f,
        numPoints: Int = 128
    ): List<Float> {
        val safePoints = numPoints.coerceIn(16, 2048)
        val safeSampleRate = max(8000.0f, sampleRate).toDouble()
        val minLog = log10(20.0)
        val maxLog = log10(20000.0)

        return List(safePoints) { index ->
            val t = index.toDouble() / (safePoints - 1).toDouble()
            val evalHz = 10.0.pow(minLog + t * (maxLog - minLog))
            var totalDb = preampDb.toDouble()
            for (band in bands) {
                if (band.enabled && abs(band.gainDb) > 1e-4f) {
                    totalDb += evaluatePeakingBiquadDb(
                        freqHz = band.centerFreqHz.toDouble(),
                        gainDb = band.gainDb.toDouble(),
                        qFactor = band.qFactor.toDouble(),
                        evalFreqHz = evalHz,
                        sampleRate = safeSampleRate
                    )
                }
            }
            totalDb.toFloat()
        }
    }

    private fun evaluatePeakingBiquadDb(
        freqHz: Double,
        gainDb: Double,
        qFactor: Double,
        evalFreqHz: Double,
        sampleRate: Double
    ): Double {
        val clampedFreq = freqHz.coerceIn(10.0, sampleRate * 0.495)
        val a = 10.0.pow(gainDb.coerceIn(-24.0, 24.0) / 40.0)
        val w0 = 2.0 * Math.PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * qFactor.coerceIn(0.1, 24.0))

        val a0 = 1.0 + alpha / a
        val b0 = (1.0 + alpha * a) / a0
        val b1 = (-2.0 * cosW0) / a0
        val b2 = (1.0 - alpha * a) / a0
        val a1 = (-2.0 * cosW0) / a0
        val a2 = (1.0 - alpha / a) / a0

        val w = 2.0 * Math.PI * evalFreqHz / sampleRate
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        val numReal = b0 + b1 * cosW + b2 * cos2W
        val numImag = -(b1 * sinW + b2 * sin2W)
        val denReal = 1.0 + a1 * cosW + a2 * cos2W
        val denImag = -(a1 * sinW + a2 * sin2W)

        val numMagSq = numReal * numReal + numImag * numImag
        val denMagSq = max(1e-18, denReal * denReal + denImag * denImag)
        return 10.0 * log10(max(1e-18, numMagSq / denMagSq))
    }
}
