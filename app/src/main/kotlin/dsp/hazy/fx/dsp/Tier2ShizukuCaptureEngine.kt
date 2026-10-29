// [v1.0.0-r7] feat(dsp): scaffold Tier 2 Shizuku UID 2000 AudioPlaybackCapture engine with Tier 1 fallback
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by RootlessJamesDSP (https://github.com/timschneeb/RootlessJamesDSP)

package dsp.hazy.fx.dsp

import android.content.pm.PackageManager
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState
import rikka.shizuku.Shizuku

class Tier2ShizukuCaptureEngine(
    private val fallbackTier1Engine: Tier1DynamicsProcessingEngine
) : HazyFxDspEngine {

    override val tier: DspProcessingTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE

    fun isShizukuAvailableAndGranted(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    override fun attachSession(
        sessionId: Int,
        packageName: String,
        currentState: EqualizerState
    ): EngineTelemetryResult {
        if (!isShizukuAvailableAndGranted()) {
            fallbackTier1Engine.attachSession(sessionId, packageName, currentState)
            return EngineTelemetryResult.FallbackTriggered(
                fromTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE,
                toTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                reason = "Shizuku UID 2000 binder inactive or permission not yet granted; routed to Tier 1 DynamicsProcessing"
            )
        }
        return fallbackTier1Engine.attachSession(sessionId, packageName, currentState)
    }

    override fun detachSession(sessionId: Int) {
        fallbackTier1Engine.detachSession(sessionId)
    }

    override fun applyState(state: EqualizerState): EngineTelemetryResult {
        if (!isShizukuAvailableAndGranted()) {
            fallbackTier1Engine.applyState(state)
            return EngineTelemetryResult.FallbackTriggered(
                fromTier = DspProcessingTier.TIER_2_SHIZUKU_CAPTURE,
                toTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
                reason = "Shizuku UID 2000 binder unavailable; applied EQ via Tier 1 DynamicsProcessing"
            )
        }
        return fallbackTier1Engine.applyState(state)
    }

    override fun releaseAll() {
        fallbackTier1Engine.releaseAll()
    }
}
