// [v1.1.0-r9] feat(dsp): implement zero-sleep Visualizer FFT decimation & gain-reduction telemetry engine
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by Equalizer314 (https://github.com/bearinmindcat/Equalizer314)

package dsp.hazy.fx.dsp

import android.media.audiofx.Visualizer
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.LimiterConfig
import dsp.hazy.fx.model.SpectrumTelemetryState
import dsp.hazy.fx.model.VisualizerCaptureMode
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure-function and session-bound FFT spectrum analyzer & gain-reduction telemetry engine.
 * Uses Android's event-driven [Visualizer.OnDataCaptureListener] (zero polling loops or sleep timers)
 * with 64-bin logarithmic octave decimation (20 Hz - 20 kHz), attack/release ballistics,
 * and per-band / master compressor-limiter gain-reduction estimation.
 */
class SpectrumTelemetryEngine(
    private val onTelemetryUpdated: (SpectrumTelemetryState) -> Unit = {}
) {

    private var activeVisualizer: Visualizer? = null
    private var attachedSessionId: Int = -1
    private var smoothedBinsDb = FloatArray(DEFAULT_LOG_BIN_COUNT) { MIN_DB_FLOOR }
    private var peakHoldBinsDb = FloatArray(DEFAULT_LOG_BIN_COUNT) { MIN_DB_FLOOR }
    private var latestEqualizerState: EqualizerState = EqualizerState()

    fun attachToSession(sessionId: Int, currentState: EqualizerState): SpectrumTelemetryState {
        latestEqualizerState = currentState
        if (sessionId <= 0) {
            releaseVisualizer()
            val analytical = synthesizeAnalyticalSpectrum(currentState, VisualizerCaptureMode.ANALYTICAL_ENVELOPE_FALLBACK)
            onTelemetryUpdated(analytical)
            return analytical
        }

        if (attachedSessionId == sessionId && activeVisualizer != null) {
            return synthesizeAnalyticalSpectrum(currentState, VisualizerCaptureMode.LIVE_SESSION_VISUALIZER)
        }

        releaseVisualizer()
        return try {
            val captureRange = Visualizer.getCaptureSizeRange()
            val targetCaptureSize = captureRange.getOrNull(1)?.coerceIn(256, 1024) ?: DEFAULT_CAPTURE_SIZE
            val maxRateMilliHz = Visualizer.getMaxCaptureRate()
            val captureRateMilliHz = (maxRateMilliHz / 2).coerceAtLeast(10_000)

            val visualizer = Visualizer(sessionId).apply {
                enabled = false
                captureSize = targetCaptureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            // Waveform capture unused; FFT capture drives the 64-bin logarithmic spectrum.
                        }

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft == null || fft.size < 4) return
                            val rawBins = NativeBiquadBridge.decimateFftLogBins(
                                fftBytes = fft,
                                numBins = DEFAULT_LOG_BIN_COUNT
                            )
                            val ballisticBins = applyBallisticSmoothing(
                                previousBinsDb = smoothedBinsDb,
                                currentBinsDb = rawBins,
                                alphaAttack = ALPHA_ATTACK,
                                alphaRelease = ALPHA_RELEASE
                            )
                            val updatedPeaks = updatePeakHoldBins(
                                previousPeaksDb = peakHoldBinsDb,
                                currentBinsDb = ballisticBins
                            )
                            smoothedBinsDb = ballisticBins
                            peakHoldBinsDb = updatedPeaks

                            val bandGr = computePerBandGainReductionDb(
                                logBinsDb = ballisticBins,
                                bands = latestEqualizerState.bands,
                                preampDb = latestEqualizerState.preampDb,
                                limiter = latestEqualizerState.limiter
                            )
                            val masterGr = bandGr.maxOrNull() ?: 0.0f

                            val state = SpectrumTelemetryState(
                                captureMode = VisualizerCaptureMode.LIVE_SESSION_VISUALIZER,
                                attachedSessionId = sessionId,
                                logBinsDb = ballisticBins.toList(),
                                peakHoldBinsDb = updatedPeaks.toList(),
                                bandGainReductionDb = bandGr,
                                masterGainReductionDb = masterGr
                            )
                            onTelemetryUpdated(state)
                        }
                    },
                    captureRateMilliHz,
                    false,
                    true
                )
                enabled = currentState.masterEnabled && currentState.visualizerEnabled
            }

            activeVisualizer = visualizer
            attachedSessionId = sessionId
            val initialLive = synthesizeAnalyticalSpectrum(currentState, VisualizerCaptureMode.LIVE_SESSION_VISUALIZER)
            onTelemetryUpdated(initialLive)
            initialLive
        } catch (_: SecurityException) {
            val fallback = synthesizeAnalyticalSpectrum(
                currentState,
                VisualizerCaptureMode.PERMISSION_REQUIRED_FALLBACK
            )
            onTelemetryUpdated(fallback)
            fallback
        } catch (_: Throwable) {
            val fallback = synthesizeAnalyticalSpectrum(
                currentState,
                VisualizerCaptureMode.ANALYTICAL_ENVELOPE_FALLBACK
            )
            onTelemetryUpdated(fallback)
            fallback
        }
    }

    fun onStateChanged(newState: EqualizerState): SpectrumTelemetryState {
        latestEqualizerState = newState
        try {
            activeVisualizer?.enabled = newState.masterEnabled && newState.visualizerEnabled
        } catch (_: Throwable) {
        }
        val mode = if (activeVisualizer != null && attachedSessionId > 0) {
            VisualizerCaptureMode.LIVE_SESSION_VISUALIZER
        } else {
            VisualizerCaptureMode.ANALYTICAL_ENVELOPE_FALLBACK
        }
        val updated = synthesizeAnalyticalSpectrum(newState, mode)
        onTelemetryUpdated(updated)
        return updated
    }

    fun releaseVisualizer() {
        try {
            activeVisualizer?.enabled = false
            activeVisualizer?.release()
        } catch (_: Throwable) {
        } finally {
            activeVisualizer = null
            attachedSessionId = -1
        }
    }

    companion object {
        const val DEFAULT_CAPTURE_SIZE = 1024
        const val DEFAULT_LOG_BIN_COUNT = 64
        const val MIN_DB_FLOOR = -90.0f
        const val MAX_DB_CEILING = 0.0f
        const val ALPHA_ATTACK = 0.65f
        const val ALPHA_RELEASE = 0.18f
        const val PEAK_DECAY_DB_PER_FRAME = 0.45f

        /**
         * Decimates raw Android [Visualizer] FFT byte pairs `(R_k, I_k)` into [numBins]
         * logarithmically spaced octave bins spanning 20 Hz to 20 kHz.
         *
         * Formula:
         * `Mag_dB(k) = 20 * log10((hypot(R_k, I_k) + 1e-9) / 128.0)`
         */
        fun decimateFftToLogBins(fftBytes: ByteArray, numBins: Int = DEFAULT_LOG_BIN_COUNT): FloatArray {
            val safeBins = numBins.coerceIn(16, 256)
            val out = FloatArray(safeBins) { MIN_DB_FLOOR }
            if (fftBytes.size < 4) return out

            val nyquistBins = fftBytes.size / 2
            val minLog = ln(1.0)
            val maxLog = ln((nyquistBins - 1).toDouble().coerceAtLeast(2.0))

            for (binIdx in 0 until safeBins) {
                val t0 = binIdx.toDouble() / safeBins.toDouble()
                val t1 = (binIdx + 1).toDouble() / safeBins.toDouble()
                val kStart = exp(minLog + t0 * (maxLog - minLog)).toInt().coerceIn(1, nyquistBins - 1)
                val kEnd = max(kStart, exp(minLog + t1 * (maxLog - minLog)).toInt().coerceIn(1, nyquistBins - 1))

                var peakMag = 0.0f
                for (k in kStart..kEnd) {
                    val realIdx = 2 * k
                    val imagIdx = realIdx + 1
                    if (imagIdx < fftBytes.size) {
                        val real = fftBytes[realIdx].toFloat()
                        val imag = fftBytes[imagIdx].toFloat()
                        val mag = hypot(real, imag) / 128.0f
                        if (mag > peakMag) peakMag = mag
                    }
                }
                val db = 20.0f * log10(max(1e-5f, peakMag))
                out[binIdx] = db.coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING)
            }
            return out
        }

        /**
         * Applies asymmetric exponential attack/release ballistics to 64-bin FFT telemetry:
         * `y[n] = alpha * x[n] + (1 - alpha) * y[n - 1]`
         */
        fun applyBallisticSmoothing(
            previousBinsDb: FloatArray,
            currentBinsDb: FloatArray,
            alphaAttack: Float = ALPHA_ATTACK,
            alphaRelease: Float = ALPHA_RELEASE
        ): FloatArray {
            val count = min(previousBinsDb.size, currentBinsDb.size)
            val smoothed = FloatArray(count)
            val safeAttack = alphaAttack.coerceIn(0.05f, 1.0f)
            val safeRelease = alphaRelease.coerceIn(0.01f, 1.0f)

            for (i in 0 until count) {
                val prev = previousBinsDb[i].coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING)
                val curr = currentBinsDb[i].coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING)
                val alpha = if (curr >= prev) safeAttack else safeRelease
                smoothed[i] = (alpha * curr + (1.0f - alpha) * prev).coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING)
            }
            return smoothed
        }

        /**
         * Updates peak-hold spectrum trace with slow linear decay (`PEAK_DECAY_DB_PER_FRAME`).
         */
        fun updatePeakHoldBins(
            previousPeaksDb: FloatArray,
            currentBinsDb: FloatArray,
            decayDbPerFrame: Float = PEAK_DECAY_DB_PER_FRAME
        ): FloatArray {
            val count = min(previousPeaksDb.size, currentBinsDb.size)
            return FloatArray(count) { idx ->
                val decayed = (previousPeaksDb[idx] - decayDbPerFrame).coerceAtLeast(MIN_DB_FLOOR)
                max(decayed, currentBinsDb[idx].coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING))
            }
        }

        /**
         * Computes deterministic per-band compressor/limiter gain reduction (in positive dB of attenuation)
         * across the 10-band ISO bank given current FFT energy, PreEQ/PostEQ gains, preamp, and brickwall limiter.
         */
        fun computePerBandGainReductionDb(
            logBinsDb: FloatArray,
            bands: List<EqBand>,
            preampDb: Float,
            limiter: LimiterConfig
        ): List<Float> {
            if (bands.isEmpty()) return emptyList()
            val minLogHz = log10(20.0)
            val maxLogHz = log10(20000.0)

            return bands.map { band ->
                if (!band.enabled) return@map 0.0f
                val normPos = ((log10(band.centerFreqHz.toDouble().coerceIn(20.0, 20000.0)) - minLogHz) /
                    (maxLogHz - minLogHz)).coerceIn(0.0, 1.0)
                val binIndex = (normPos * (logBinsDb.size - 1)).toInt().coerceIn(0, max(0, logBinsDb.lastIndex))
                val inputBinDb = if (logBinsDb.isNotEmpty()) logBinsDb[binIndex] else -36.0f

                val postEqLevelDb = inputBinDb + preampDb + band.gainDb
                var reductionDb = 0.0f

                // Soft-knee MBC headroom protection above -12 dBFS
                val mbcThresholdDb = -12.0f
                if (postEqLevelDb > mbcThresholdDb) {
                    val overshoot = postEqLevelDb - mbcThresholdDb
                    reductionDb += overshoot * 0.25f
                }

                // Brickwall limiter stage protection above limiter.thresholdDb (-0.2 dBFS default)
                if (limiter.enabled && postEqLevelDb > limiter.thresholdDb) {
                    val limiterOvershoot = postEqLevelDb - limiter.thresholdDb
                    val ratioFactor = 1.0f - (1.0f / limiter.ratio.coerceAtLeast(1.0f))
                    reductionDb += limiterOvershoot * ratioFactor
                }

                reductionDb.coerceIn(0.0f, 24.0f)
            }
        }

        /**
         * Synthesizes a deterministic reference spectrum envelope from the active RBJ biquad curve
         * when no live audio session is playing or when running in host JVM / preview mode.
         */
        fun synthesizeAnalyticalSpectrum(
            state: EqualizerState,
            mode: VisualizerCaptureMode = VisualizerCaptureMode.ANALYTICAL_ENVELOPE_FALLBACK
        ): SpectrumTelemetryState {
            val curve64 = NativeBiquadBridge.computeFrequencyResponseCurveDb(
                bands = state.bands,
                preampDb = state.preampDb,
                sampleRate = state.sampleRateHz,
                numPoints = DEFAULT_LOG_BIN_COUNT
            )
            val minLog = log10(20.0)
            val maxLog = log10(20000.0)

            val bins = FloatArray(DEFAULT_LOG_BIN_COUNT) { idx ->
                val t = idx.toDouble() / (DEFAULT_LOG_BIN_COUNT - 1).toDouble()
                val freqHz = 10.0.pow(minLog + t * (maxLog - minLog))
                // Pink-noise (-3 dB/octave) reference contour shaped by the active RBJ biquad curve
                val pinkTiltDb = -3.0f * (log10(freqHz / 100.0) / log10(2.0)).toFloat()
                val baseLevelDb = -22.0f + pinkTiltDb * 0.55f + (curve64.getOrElse(idx) { 0.0f } * 0.85f)
                if (state.masterEnabled && state.visualizerEnabled) {
                    baseLevelDb.coerceIn(-78.0f, -0.5f)
                } else {
                    MIN_DB_FLOOR
                }
            }

            val peaks = FloatArray(DEFAULT_LOG_BIN_COUNT) { idx ->
                if (state.masterEnabled && state.visualizerEnabled) {
                    (bins[idx] + 3.2f).coerceIn(MIN_DB_FLOOR, MAX_DB_CEILING)
                } else {
                    MIN_DB_FLOOR
                }
            }

            val bandGr = computePerBandGainReductionDb(
                logBinsDb = bins,
                bands = state.bands,
                preampDb = state.preampDb,
                limiter = state.limiter
            )
            val masterGr = bandGr.maxOrNull() ?: 0.0f

            return SpectrumTelemetryState(
                captureMode = mode,
                attachedSessionId = state.activeSessions.firstOrNull() ?: -1,
                logBinsDb = bins.toList(),
                peakHoldBinsDb = peaks.toList(),
                bandGainReductionDb = bandGr,
                masterGainReductionDb = masterGr
            )
        }
    }
}
