// [v1.0.0-r5] feat(dsp): define unified multi-tier DSP engine contract for Rootless, Shizuku, and Root modes
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState

sealed interface EngineTelemetryResult {
    data class Applied(
        val tier: DspProcessingTier,
        val activeSessionCount: Int,
        val frameDurationMs: Float
    ) : EngineTelemetryResult

    data class FallbackTriggered(
        val fromTier: DspProcessingTier,
        val toTier: DspProcessingTier,
        val reason: String
    ) : EngineTelemetryResult

    data class Failure(
        val tier: DspProcessingTier,
        val reason: String
    ) : EngineTelemetryResult
}

interface HazyFxDspEngine {
    val tier: DspProcessingTier
    fun attachSession(sessionId: Int, packageName: String, currentState: EqualizerState): EngineTelemetryResult
    fun detachSession(sessionId: Int)
    fun applyState(state: EqualizerState): EngineTelemetryResult
    fun releaseAll()
}
