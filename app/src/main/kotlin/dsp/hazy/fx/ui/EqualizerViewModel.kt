// [v1.0.0-r7] feat(ui): implement EqualizerViewModel managing EQ bands, presets, APO import/export, and DSP tiers
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.ui

import androidx.lifecycle.ViewModel
import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqPreset
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class EqualizerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(EqualizerState())
    val uiState: StateFlow<EqualizerState> = _uiState.asStateFlow()

    private val _magnitudeCurveDb = MutableStateFlow(
        NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = _uiState.value.bands,
            preampDb = _uiState.value.preampDb
        )
    )
    val magnitudeCurveDb: StateFlow<List<Float>> = _magnitudeCurveDb.asStateFlow()

    fun setMasterEnabled(enabled: Boolean) {
        _uiState.update { it.copy(masterEnabled = enabled) }
    }

    fun selectProcessingTier(tier: DspProcessingTier) {
        _uiState.update { it.copy(activeTier = tier) }
    }

    fun updatePreampDb(preampDb: Float) {
        val clamped = preampDb.coerceIn(-15.0f, 15.0f)
        _uiState.update { it.copy(preampDb = clamped, activePresetName = "Custom") }
        recomputeMagnitudeCurve()
    }

    fun updateBandGain(index: Int, gainDb: Float) {
        val clamped = gainDb.coerceIn(-15.0f, 15.0f)
        _uiState.update { current ->
            val updatedBands = current.bands.map { band ->
                if (band.index == index) band.copy(gainDb = clamped) else band
            }
            current.copy(bands = updatedBands, activePresetName = "Custom")
        }
        recomputeMagnitudeCurve()
    }

    fun updateLimiterEnabled(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(limiter = current.limiter.copy(enabled = enabled))
        }
    }

    fun applyPreset(preset: EqPreset) {
        _uiState.update { current ->
            current.copy(
                preampDb = preset.preampDb,
                bands = EqualizerState.defaultIso10Bands(preset.bandGainsDb),
                activePresetName = preset.name
            )
        }
        recomputeMagnitudeCurve()
    }

    fun importEqualizerApoProfile(apoText: String) {
        val parsed = EqualizerApoParser.parse(apoText)
        _uiState.update { current ->
            current.copy(
                preampDb = parsed.preampDb,
                bands = parsed.bands,
                activePresetName = "Imported APO Profile"
            )
        }
        recomputeMagnitudeCurve()
    }

    fun exportEqualizerApoProfile(): String {
        val current = _uiState.value
        return EqualizerApoParser.export(current.preampDb, current.bands)
    }

    private fun recomputeMagnitudeCurve() {
        val current = _uiState.value
        _magnitudeCurveDb.value = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = current.bands,
            preampDb = current.preampDb,
            sampleRate = current.sampleRateHz
        )
    }
}
