// [v1.0.0-r3] feat(dsp): scaffold Tier 3 Root UID 0 AudioFlinger SoundFX engine with Tier 1 fallback
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by ViPER4Android FX Redesign / ViperFX-RE (https://github.com/WSTxda/ViperFX-RE-Releases)

package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import java.io.File

class Tier3RootSoundFxEngine(
    private val fallbackTier1Engine: Tier1DynamicsProcessingEngine
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX

    companion object {
        private const val VENDOR_SOUNDFX_PATH = "/vendor/lib64/soundfx/libhazyfx_dsp.so"
    }

    fun isRootSoundFxDriverInstalled(): Boolean = File(VENDOR_SOUNDFX_PATH).exists()

    override fun attachSession(
        sessionId: Int,
        packageName: String,
        currentState: EqualizerState
    ): EngineTelemetryResult {
        if (!isRootSoundFxDriverInstalled()) {
            fallbackTier1Engine.attachSession(sessionId, packageName, currentState)
            return EngineTelemetryResult.FallbackTriggered(
                fromTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX,
                toTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                reason = "Root SoundFX driver ($VENDOR_SOUNDFX_PATH) not mounted; routed to Tier 1 DynamicsProcessing"
            )
        }
        return fallbackTier1Engine.attachSession(sessionId, packageName, currentState)
    }

    override fun detachSession(sessionId: Int) {
        fallbackTier1Engine.detachSession(sessionId)
    }

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        if (!isRootSoundFxDriverInstalled()) {
            fallbackTier1Engine.applyState(state)
            return EngineTelemetryResult.FallbackTriggered(
                fromTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX,
                toTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                reason = "Root SoundFX driver not mounted; applied EQ via Tier 1 DynamicsProcessing"
            )
        }
        return fallbackTier1Engine.applyState(state)
    }

    override fun releaseAll() {
        fallbackTier1Engine.releaseAll()
    }
}
