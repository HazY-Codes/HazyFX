// [v1.0.0-r8] feat(dsp): implement Tier 1 Standard Rootless AOSP DynamicsProcessing engine
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by Equalizer314 (https://github.com/bearinmindcat/Equalizer314)
// and RootlessJamesDSP Direct Mode (https://github.com/timschneeb/RootlessJamesDSP)

package dsp.hazy.fx.dsp

import android.media.audiofx.DynamicsProcessing
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.LimiterConfig
import java.util.concurrent.ConcurrentHashMap

class Tier1DynamicsProcessingEngine : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING

    private val sessionInstances = ConcurrentHashMap<Int, DynamicsProcessing>()

    companion object {
        private const val CHANNEL_COUNT = 2
        private const val PRIORITY_MAX = Int.MAX_VALUE

        /**
         * Calculates preferred frame duration in milliseconds using the RootlessJamesDSP Direct Mode formula:
         * preferredFrameDuration = (blockSize - 0.5) * 1000 / sampleRate
         */
        fun computePreferredFrameDurationMs(blockSizeSamples: Int, sampleRateHz: Float): Float {
            val clampedBlockSize = blockSizeSamples.coerceIn(512, 8192)
            val safeSampleRate = sampleRateHz.coerceAtLeast(8000.0f)
            return ((clampedBlockSize - 0.5f) * 1000.0f) / safeSampleRate
        }
    }

    override fun attachSession(
        sessionId: Int,
        packageName: String,
        currentState: EqualizerState
    ): EngineTelemetryResult {
        if (sessionId <= 0) {
            return EngineTelemetryResult.Failure(
                tier = tier,
                reason = "Invalid audio session ID ($sessionId) for Tier 1 DynamicsProcessing"
            )
        }

        return try {
            val bandCount = currentState.bands.size.coerceAtLeast(1)
            val frameDurationMs = computePreferredFrameDurationMs(
                blockSizeSamples = currentState.blockSizeSamples,
                sampleRateHz = currentState.sampleRateHz
            )

            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                CHANNEL_COUNT,
                true, // preEqInUse
                bandCount,
                true, // mbcInUse (configured as static unity stage per RootlessJamesDSP Direct Mode)
                bandCount,
                true, // postEqInUse
                bandCount,
                true  // limiterInUse
            ).setPreferredFrameDuration(frameDurationMs).build()

            val dpInstance = sessionInstances.computeIfAbsent(sessionId) { id ->
                DynamicsProcessing(PRIORITY_MAX, id, config)
            }

            configureInstance(dpInstance, currentState)
            dpInstance.enabled = currentState.masterEnabled

            EngineTelemetryResult.Applied(
                tier = tier,
                activeSessionCount = sessionInstances.size,
                frameDurationMs = frameDurationMs
            )
        } catch (t: Throwable) {
            EngineTelemetryResult.Failure(
                tier = tier,
                reason = t.message ?: "Failed to attach DynamicsProcessing to session $sessionId"
            )
        }
    }

    override fun detachSession(sessionId: Int) {
        sessionInstances.remove(sessionId)?.let { instance ->
            try {
                instance.enabled = false
                instance.release()
            } catch (_: Throwable) {
            }
        }
    }

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        val frameDurationMs = computePreferredFrameDurationMs(
            blockSizeSamples = state.blockSizeSamples,
            sampleRateHz = state.sampleRateHz
        )
        sessionInstances.forEach { (_, instance) ->
            try {
                configureInstance(instance, state)
                instance.enabled = state.masterEnabled
            } catch (_: Throwable) {
            }
        }
        return EngineTelemetryResult.Applied(
            tier = tier,
            activeSessionCount = sessionInstances.size,
            frameDurationMs = frameDurationMs
        )
    }

    override fun releaseAll() {
        val keys = sessionInstances.keys.toList()
        keys.forEach { detachSession(it) }
    }

    private fun configureInstance(dp: DynamicsProcessing, state: EqualizerState) {
        dp.setInputGainAllChannelsTo(state.preampDb)
        val preEq = buildEqStage(state.bands, splitRatio = 0.5f)
        val postEq = buildEqStage(state.bands, splitRatio = 0.5f)
        val mbc = buildStaticUnityMbcStage(state.bands)
        val limiter = buildLimiterStage(state.limiter)

        dp.setPreEqAllChannelsTo(preEq)
        dp.setMbcAllChannelsTo(mbc)
        dp.setPostEqAllChannelsTo(postEq)
        dp.setLimiterAllChannelsTo(limiter)
    }

    /**
     * Distributes gain evenly across PreEQ and PostEQ stages to avoid single-stage headroom saturation.
     */
    private fun buildEqStage(bands: List<EqBand>, splitRatio: Float): DynamicsProcessing.Eq {
        val eq = DynamicsProcessing.Eq(true, true, bands.size)
        bands.forEachIndexed { index, band ->
            val cutoffFrequencyHz = resolveBandCutoffFrequency(bands, index)
            val stageGainDb = if (band.enabled) band.gainDb * splitRatio else 0.0f
            val eqBand = DynamicsProcessing.EqBand(band.enabled, cutoffFrequencyHz, stageGainDb)
            eq.setBand(index, eqBand)
        }
        return eq
    }

    /**
     * Static unity Multiband Compressor stage (ratio=1.0, attack=3ms, release=80ms) matching
     * RootlessJamesDSP Direct Mode stage distribution.
     */
    private fun buildStaticUnityMbcStage(bands: List<EqBand>): DynamicsProcessing.Mbc {
        val mbc = DynamicsProcessing.Mbc(true, true, bands.size)
        bands.forEachIndexed { index, band ->
            val cutoffFrequencyHz = resolveBandCutoffFrequency(bands, index)
            val mbcBand = DynamicsProcessing.MbcBand(
                band.enabled,
                cutoffFrequencyHz,
                3.0f,   // attackTimeMs
                80.0f,  // releaseTimeMs
                1.0f,   // ratio (static unity)
                -24.0f, // thresholdDb
                6.0f,   // kneeWidthDb
                -90.0f, // noiseGateThresholdDb
                1.0f,   // expanderRatio
                0.0f,   // preGainDb
                0.0f    // postGainDb
            )
            mbc.setBand(index, mbcBand)
        }
        return mbc
    }

    private fun buildLimiterStage(config: LimiterConfig): DynamicsProcessing.Limiter =
        DynamicsProcessing.Limiter(
            config.enabled,
            config.enabled,
            config.linkGroup,
            config.attackTimeMs,
            config.releaseTimeMs,
            config.ratio,
            config.thresholdDb,
            config.postGainDb
        )

    private fun resolveBandCutoffFrequency(bands: List<EqBand>, index: Int): Float {
        if (index == bands.lastIndex) {
            return 20000.0f
        }
        val currentFreq = bands[index].centerFreqHz
        val nextFreq = bands[index + 1].centerFreqHz
        return kotlin.math.sqrt(currentFreq * nextFreq)
    }
}
