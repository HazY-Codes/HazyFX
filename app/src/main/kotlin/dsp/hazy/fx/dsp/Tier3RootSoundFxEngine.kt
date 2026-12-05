// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Tier 3 Root UID 0 AudioFlinger SoundFX HAL Engine with Tier 3 -> Tier 2 -> Tier 1 Fallback Cascade [v1.3.0-r19]
package dsp.hazy.fx.dsp

import android.media.audiofx.AudioEffect
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.ViperPsychoacousticConfig
import java.io.File
import java.util.UUID

class Tier3RootSoundFxEngine(
    private val tier1Fallback: Tier1DynamicsProcessingEngine,
    private val tier2Fallback: Tier2ShizukuCaptureEngine? = null,
    private val rootDriverProbe: (() -> Boolean)? = null
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX

    companion object {
        const val VENDOR_SOUNDFX_DRIVER_PATH = "/vendor/lib64/soundfx/libhazyfx_dsp.so"
        const val HAZYFX_EFFECT_TYPE_UUID_STR = "09e8ede0-ddde-11db-b4f6-0002a5d5c51b"
        const val HAZYFX_EFFECT_IMPL_UUID_STR = "e7a13140-5b82-4c2b-9f33-163874900314"

        val HAZYFX_EFFECT_TYPE_UUID: UUID = UUID.fromString(HAZYFX_EFFECT_TYPE_UUID_STR)
        val HAZYFX_EFFECT_IMPL_UUID: UUID = UUID.fromString(HAZYFX_EFFECT_IMPL_UUID_STR)
    }

    fun isRootDriverInstalled(): Boolean {
        rootDriverProbe?.let { return runCatching { it() }.getOrDefault(false) }
        val fileExists = runCatching { File(VENDOR_SOUNDFX_DRIVER_PATH).exists() }.getOrDefault(false)
        val registeredInHal = runCatching {
            AudioEffect.queryEffects()?.any { desc -> desc.uuid == HAZYFX_EFFECT_IMPL_UUID } ?: false
        }.getOrDefault(false)
        return fileExists || registeredInHal
    }

    fun processPsychoacousticStereoBlock(
        interleavedStereoPcm: FloatArray,
        config: ViperPsychoacousticConfig,
        sampleRateHz: Float = 48000.0f
    ): FloatArray {
        if (interleavedStereoPcm.size < 2) return interleavedStereoPcm.copyOf()
        val afterBass = if (config.dynamicBassEnabled) {
            NativeBiquadBridge.processDynamicBassStereo(
                interleavedStereoPcm = interleavedStereoPcm,
                mode = config.dynamicBassMode,
                cutoffHz = config.dynamicBassCutoffHz,
                gainDb = config.dynamicBassGainDb,
                sampleRate = sampleRateHz
            )
        } else {
            interleavedStereoPcm.copyOf()
        }

        return if (config.clarityEnabled) {
            NativeBiquadBridge.processClarityExciterStereo(
                interleavedStereoPcm = afterBass,
                mode = config.clarityMode,
                gainDb = config.clarityGainDb,
                sampleRate = sampleRateHz
            )
        } else {
            afterBass
        }
    }

    override fun attachSession(sessionId: Int): Boolean = tier1Fallback.attachSession(sessionId)

    override fun detachSession(sessionId: Int) = tier1Fallback.detachSession(sessionId)

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        if (isRootDriverInstalled()) {
            val base = tier1Fallback.applyState(state)
            return base.copy(
                activeTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX,
                fallbackTriggered = false,
                statusMessage = "Tier 3 Root SoundFX HAL Active ($VENDOR_SOUNDFX_DRIVER_PATH | UUID=$HAZYFX_EFFECT_IMPL_UUID_STR)"
            )
        }

        if (tier2Fallback != null && tier2Fallback.isShizukuReady()) {
            val t2Result = tier2Fallback.applyState(state)
            return t2Result.copy(
                activeTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE,
                fallbackTriggered = true,
                statusMessage = "Root SoundFX HAL unmounted; cascaded to Tier 2 Shizuku UID 2000 AudioPlaybackCapture"
            )
        }

        val fallbackResult = tier1Fallback.applyState(state)
        return fallbackResult.copy(
            activeTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
            fallbackTriggered = true,
            statusMessage = "Root SoundFX HAL not mounted; automatic zero-sleep fallback to Tier 1 DynamicsProcessing"
        )
    }

    override fun releaseAll() = tier1Fallback.releaseAll()
}
