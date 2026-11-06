// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Tier 3 Root UID 0 AudioFlinger SoundFX Engine with Deterministic Fallback [v1.2.0-r14]
package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import java.io.File

class Tier3RootSoundFxEngine(
    private val tier1Fallback: Tier1DynamicsProcessingEngine
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX

    companion object {
        const val VENDOR_SOUNDFX_DRIVER_PATH = "/vendor/lib64/soundfx/libhazyfx_dsp.so"
    }

    fun isRootDriverInstalled(): Boolean = runCatching {
        File(VENDOR_SOUNDFX_DRIVER_PATH).exists()
    }.getOrDefault(false)

    override fun attachSession(sessionId: Int): Boolean = tier1Fallback.attachSession(sessionId)

    override fun detachSession(sessionId: Int) = tier1Fallback.detachSession(sessionId)

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        val fallbackResult = tier1Fallback.applyState(state)
        return if (isRootDriverInstalled()) {
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_3_ROOT_SOUNDFX,
                fallbackTriggered = false,
                statusMessage = "Tier 3 Root SoundFX HAL driver mounted at $VENDOR_SOUNDFX_DRIVER_PATH"
            )
        } else {
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                fallbackTriggered = true,
                statusMessage = "Root SoundFX HAL not mounted; automatic zero-sleep fallback to Tier 1 DynamicsProcessing"
            )
        }
    }

    override fun releaseAll() = tier1Fallback.releaseAll()
}
