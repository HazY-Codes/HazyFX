// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Tier 1 Standard Rootless AOSP DynamicsProcessing Engine [v1.3.0-r19]
package dsp.hazy.fx.dsp

import android.media.audiofx.DynamicsProcessing
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.ISO_10_BAND_FREQUENCIES_HZ
import java.util.concurrent.ConcurrentHashMap

class Tier1DynamicsProcessingEngine(
    private val sampleRateHz: Int = 48000,
    private val blockSizeSamples: Int = 1024
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING
    private val activeSessions = ConcurrentHashMap<Int, DynamicsProcessing>()

    companion object {
        fun computePreferredFrameDurationMs(
            blockSizeSamples: Int = 1024,
            sampleRateHz: Float = 48000.0f
        ): Float = ((blockSizeSamples - 0.5f) * 1000.0f) / sampleRateHz.coerceAtLeast(8000.0f)

        fun computePreferredFrameDurationMs(
            blockSizeSamples: Int = 1024,
            sampleRateHz: Int = 48000
        ): Float = ((blockSizeSamples - 0.5f) * 1000.0f) / sampleRateHz.coerceAtLeast(8000).toFloat()
    }

    fun computePreferredFrameDurationMs(
        blockSize: Int = blockSizeSamples,
        sampleRate: Int = sampleRateHz
    ): Float = Companion.computePreferredFrameDurationMs(blockSizeSamples = blockSize, sampleRateHz = sampleRate)

    override fun attachSession(sessionId: Int): Boolean {
        if (sessionId < 0) return false
        if (activeSessions.containsKey(sessionId)) return true

        return runCatching {
            val bandCount = ISO_10_BAND_FREQUENCIES_HZ.size
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, bandCount,
                true, bandCount,
                true, bandCount,
                true
            ).setPreferredFrameDuration(computePreferredFrameDurationMs()).build()

            val dp = DynamicsProcessing(0, sessionId, config).apply {
                enabled = true
            }
            activeSessions[sessionId] = dp
            true
        }.getOrDefault(false)
    }

    override fun detachSession(sessionId: Int) {
        activeSessions.remove(sessionId)?.let { dp ->
            runCatching {
                dp.enabled = false
                dp.release()
            }
        }
    }

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        val frameMs = computePreferredFrameDurationMs()
        activeSessions.forEach { (_, dp) ->
            runCatching {
                dp.enabled = state.masterEnabled
                dp.setInputGainAllChannelsTo(state.preampDb)

                state.bands.forEachIndexed { idx, band ->
                    val halfGain = if (band.enabled) band.gainDb * 0.5f else 0.0f
                    val preBand = DynamicsProcessing.EqBand(band.enabled, band.frequencyHz, halfGain)
                    val postBand = DynamicsProcessing.EqBand(band.enabled, band.frequencyHz, halfGain)
                    dp.setPreEqBandAllChannelsTo(idx, preBand)
                    dp.setPostEqBandAllChannelsTo(idx, postBand)
                }

                state.mbcConfig.bands.forEachIndexed { idx, mbc ->
                    val effectiveRatio = if (state.mbcConfig.unityBypass) 1.0f else mbc.ratio
                    val mbcBand = DynamicsProcessing.MbcBand(
                        state.mbcConfig.enabled && mbc.enabled,
                        mbc.cutoffFrequencyHz,
                        mbc.attackTimeMs,
                        mbc.releaseTimeMs,
                        effectiveRatio,
                        mbc.thresholdDb,
                        mbc.kneeWidthDb,
                        mbc.noiseGateThresholdDb,
                        mbc.expanderRatio,
                        mbc.preGainDb,
                        mbc.postGainDb
                    )
                    dp.setMbcBandAllChannelsTo(idx, mbcBand)
                }

                val lim = state.limiter
                val dpLimiter = DynamicsProcessing.Limiter(
                    lim.enabled,
                    true,
                    0,
                    lim.attackTimeMs,
                    lim.releaseTimeMs,
                    lim.ratio,
                    lim.thresholdDb,
                    lim.postGainDb
                )
                dp.setLimiterAllChannelsTo(dpLimiter)
            }
        }

        return EngineTelemetryResult(
            activeTier = tier,
            fallbackTriggered = false,
            preferredFrameDurationMs = frameMs,
            attachedSessionCount = activeSessions.size,
            statusMessage = "Tier 1 DynamicsProcessing active (${activeSessions.size} sessions, ${"%.2f".format(frameMs)} ms frame)"
        )
    }

    override fun releaseAll() {
        val keys = activeSessions.keys.toList()
        keys.forEach { detachSession(it) }
    }
}
