// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Progressive 3-Tier DSP Engine Contract [v1.2.0-r13]
package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerState

data class EngineTelemetryResult(
    val activeTier: DspProcessingTier,
    val fallbackTriggered: Boolean,
    val preferredFrameDurationMs: Float,
    val attachedSessionCount: Int,
    val statusMessage: String
)

interface HazyFxDspEngine {
    val tier: DspProcessingTier
    fun attachSession(sessionId: Int): Boolean
    fun detachSession(sessionId: Int)
    fun applyState(state: EqualizerState): EngineTelemetryResult
    fun releaseAll()
}
