// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Event-Driven 64-Bin FFT & Soft-Knee MBC Gain-Reduction Engine [v1.2.0-r15]
package dsp.hazy.fx.dsp

import android.media.audiofx.Visualizer
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.LimiterConfig
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.MbcConfig
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

class SpectrumTelemetryEngine(
    private val binCount: Int = 64,
    private val alphaAttack: Float = 0.65f,
    private val alphaRelease: Float = 0.18f,
    private val peakHoldDecayDbPerFrame: Float = 0.45f
) {
    private var visualizer: Visualizer? = null
    private val smoothedBins = FloatArray(binCount) { -90.0f }
    private val peakHoldBins = FloatArray(binCount) { -90.0f }

    fun attachSession(
        sessionId: Int,
        onFrameCaptured: (binsDb: List<Float>, peakHoldDb: List<Float>) -> Unit
    ): Boolean {
        release()
        return runCatching {
            val vis = Visualizer(sessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null) {
                                val srHz = if (samplingRate > 100000) samplingRate / 1000 else samplingRate
                                val rawBins = NativeBiquadBridge.decimateFftLogBins(fft, srHz, binCount)
                                val (smoothed, peaks) = smoothFrame(rawBins)
                                onFrameCaptured(smoothed, peaks)
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
            visualizer = vis
            true
        }.getOrDefault(false)
    }

    fun smoothFrame(rawBinsDb: List<Float>): Pair<List<Float>, List<Float>> {
        for (i in 0 until min(binCount, rawBinsDb.size)) {
            val target = rawBinsDb[i].coerceIn(-90.0f, 0.0f)
            val prev = smoothedBins[i]
            val alpha = if (target > prev) alphaAttack else alphaRelease
            val current = (prev + alpha * (target - prev)).coerceIn(-90.0f, 0.0f)
            smoothedBins[i] = current
            peakHoldBins[i] = if (current >= peakHoldBins[i]) {
                current
            } else {
                max(-90.0f, peakHoldBins[i] - peakHoldDecayDbPerFrame)
            }
        }
        return smoothedBins.toList() to peakHoldBins.toList()
    }

    fun generatePinkNoiseReferenceBins(bands: List<EqBand>, preampDb: Float): List<Float> {
        val response = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = bands,
            preampDb = preampDb,
            sampleRate = 48000.0f,
            numPoints = binCount
        )
        return List(binCount) { idx ->
            val pinkSlopeDb = -3.0f * log10(1.0f + idx.toFloat() / 8.0f)
            (-26.0f + pinkSlopeDb + response[idx] * 0.85f).coerceIn(-90.0f, -0.5f)
        }
    }

    fun computePerBandGainReductionDb(
        fftBinsDb: List<Float>,
        bands: List<EqBand>,
        mbcConfig: MbcConfig,
        preampDb: Float
    ): List<Float> {
        if (!mbcConfig.enabled || mbcConfig.unityBypass) {
            return List(bands.size) { 0.0f }
        }
        return bands.mapIndexed { idx, eqBand ->
            val mbcBand = mbcConfig.bands.getOrNull(idx) ?: return@mapIndexed 0.0f
            if (!mbcBand.enabled || mbcBand.ratio <= 1.0f) return@mapIndexed 0.0f

            val binIndex = ((idx.toFloat() / max(1, bands.size - 1)) * (fftBinsDb.size - 1)).toInt()
                .coerceIn(0, max(0, fftBinsDb.size - 1))
            val binLevelDb = fftBinsDb.getOrElse(binIndex) { -40.0f }
            val preEqHalfGain = if (eqBand.enabled) eqBand.gainDb * 0.5f else 0.0f
            val inputDb = binLevelDb + preampDb + preEqHalfGain + mbcBand.preGainDb

            computeSoftKneeGainReductionDb(inputDb, mbcBand)
        }
    }

    fun computeSoftKneeGainReductionDb(inputLevelDb: Float, band: MbcBandConfig): Float {
        if (!band.enabled || band.ratio <= 1.0f) return 0.0f
        val slope = 1.0f - (1.0f / band.ratio.coerceAtLeast(1.0f))
        val overshoot = inputLevelDb - band.thresholdDb
        val knee = band.kneeWidthDb.coerceAtLeast(0.0f)

        val gr = when {
            knee <= 0.01f -> if (overshoot > 0.0f) overshoot * slope else 0.0f
            overshoot <= -knee * 0.5f -> 0.0f
            overshoot >= knee * 0.5f -> overshoot * slope
            else -> {
                val x = overshoot + knee * 0.5f
                slope * (x * x) / (2.0f * knee)
            }
        }
        return gr.coerceIn(0.0f, 36.0f)
    }

    fun computeMasterLimiterReductionDb(
        fftBinsDb: List<Float>,
        bands: List<EqBand>,
        preampDb: Float,
        limiter: LimiterConfig
    ): Float {
        if (!limiter.enabled) return 0.0f
        val peakBin = fftBinsDb.maxOrNull() ?: -90.0f
        val maxBandGain = bands.filter { it.enabled }.maxOfOrNull { it.gainDb } ?: 0.0f
        val estimatedPeakDb = peakBin + preampDb + maxBandGain
        val overshoot = estimatedPeakDb - limiter.thresholdDb
        if (overshoot <= 0.0f) return 0.0f
        val slope = 1.0f - (1.0f / limiter.ratio.coerceAtLeast(1.0f))
        return (overshoot * slope).coerceIn(0.0f, 24.0f)
    }

    fun release() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
    }
}
