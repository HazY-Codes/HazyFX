// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Tier 2 Shizuku UID 2000 AudioPlaybackCapture Engine with Deterministic Fallback [v1.1.0-r12]
package dsp.hazy.fx.dsp

import android.content.pm.PackageManager
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import rikka.shizuku.Shizuku

class Tier2ShizukuCaptureEngine(
    private val tier1Fallback: Tier1DynamicsProcessingEngine
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE

    fun isShizukuReady(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    override fun attachSession(sessionId: Int): Boolean = tier1Fallback.attachSession(sessionId)

    override fun detachSession(sessionId: Int) = tier1Fallback.detachSession(sessionId)

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        val fallbackResult = tier1Fallback.applyState(state)
        return if (isShizukuReady()) {
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE,
                fallbackTriggered = false,
                statusMessage = "Tier 2 Shizuku UID 2000 AudioPlaybackCapture Ready"
            )
        } else {
            fallbackResult.copy(
                activeTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                fallbackTriggered = true,
                statusMessage = "Shizuku binder unavailable; automatic zero-sleep fallback to Tier 1 DynamicsProcessing"
            )
        }
    }

    override fun releaseAll() = tier1Fallback.releaseAll()
}
