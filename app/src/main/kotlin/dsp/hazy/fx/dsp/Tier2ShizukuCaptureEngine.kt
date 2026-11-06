// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Tier 2 Shizuku UID 2000 AudioPlaybackCapture, BS2B Crossfeed & FFT Convolver Engine [v1.2.0-r13]
package dsp.hazy.fx.dsp

import android.content.pm.PackageManager
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.Tier2DspConfig
import rikka.shizuku.Shizuku

class Tier2ShizukuCaptureEngine(
    private val tier1Fallback: Tier1DynamicsProcessingEngine,
    private val shizukuBinderProbe: (() -> Boolean)? = null
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE

    companion object {
        const val SHIZUKU_PROJECT_MEDIA_CMD = "appops set dsp.hazy.fx PROJECT_MEDIA allow"
        const val SHIZUKU_GRANT_DUMP_CMD = "pm grant dsp.hazy.fx android.permission.DUMP"
    }

    fun isShizukuReady(): Boolean {
        shizukuBinderProbe?.let { return runCatching { it() }.getOrDefault(false) }
        return runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun buildShizukuProvisioningCommands(): List<String> = listOf(
        SHIZUKU_PROJECT_MEDIA_CMD,
        SHIZUKU_GRANT_DUMP_CMD
    )

    fun processCapturedStereoPcmBlock(
        interleavedStereoPcm: FloatArray,
        config: Tier2DspConfig,
        sampleRateHz: Float = 48000.0f
    ): FloatArray {
        if (interleavedStereoPcm.size < 2) return interleavedStereoPcm.copyOf()
        val afterCrossfeed = if (config.bs2bEnabled) {
            NativeBiquadBridge.processBs2bCrossfeedStereo(
                interleavedStereoPcm = interleavedStereoPcm,
                profile = config.bs2bProfile,
                sampleRate = sampleRateHz
            )
        } else {
            interleavedStereoPcm.copyOf()
        }

        if (!config.convolverEnabled) {
            return afterCrossfeed
        }

        val frameCount = afterCrossfeed.size / 2
        val leftIn = FloatArray(frameCount) { idx -> afterCrossfeed[2 * idx] }
        val rightIn = FloatArray(frameCount) { idx -> afterCrossfeed[2 * idx + 1] }
        val irTaps = config.convolverIrPreset.taps.toFloatArray()

        val leftConvolved = NativeBiquadBridge.convolvePartitionedBlock(
            monoPcmBlock = leftIn,
            impulseResponse = irTaps,
            wetMix = config.convolverWetMix
        )
        val rightConvolved = NativeBiquadBridge.convolvePartitionedBlock(
            monoPcmBlock = rightIn,
            impulseResponse = irTaps,
            wetMix = config.convolverWetMix
        )

        val interleavedOut = FloatArray(frameCount * 2)
        for (i in 0 until frameCount) {
            interleavedOut[2 * i] = leftConvolved[i]
            interleavedOut[2 * i + 1] = rightConvolved[i]
        }
        return interleavedOut
    }

    override fun attachSession(sessionId: Int): Boolean = tier1Fallback.attachSession(sessionId)

    override fun detachSession(sessionId: Int) = tier1Fallback.detachSession(sessionId)

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        val fallbackResult = tier1Fallback.applyState(state)
        return if (isShizukuReady()) {
            val t2 = state.tier2Config
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE,
                fallbackTriggered = false,
                statusMessage = "Tier 2 Shizuku UID 2000 Active (BS2B=${t2.bs2bProfile.label}, Convolver=${t2.convolverIrPreset.label})"
            )
        } else {
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                fallbackTriggered = true,
                statusMessage = "Shizuku binder unavailable or ALLOW_CAPTURE_BY_NONE; automatic zero-sleep fallback to Tier 1 DynamicsProcessing"
            )
        }
    }

    override fun releaseAll() = tier1Fallback.releaseAll()
}
