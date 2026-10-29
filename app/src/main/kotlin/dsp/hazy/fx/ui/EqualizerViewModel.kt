// [v1.1.0-r9] feat(ui): integrate real-time SpectrumTelemetryState and visualizer toggle into EqualizerViewModel
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.ui

import androidx.lifecycle.ViewModel
import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqPreset
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.SpectrumTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class EqualizerViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        EqualizerState(semanticVersion = NativeBiquadBridge.getEngineVersion())
    )
    val uiState: StateFlow<EqualizerState> = _uiState.asStateFlow()

    private val _magnitudeCurveDb = MutableStateFlow(
        NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = _uiState.value.bands,
            preampDb = _uiState.value.preampDb
        )
    )
    val magnitudeCurveDb: StateFlow<List<Float>> = _magnitudeCurveDb.asStateFlow()

    private val _spectrumTelemetry = MutableStateFlow(
        SpectrumTelemetryEngine.synthesizeAnalyticalSpectrum(_uiState.value)
    )
    val spectrumTelemetry: StateFlow<SpectrumTelemetryState> = _spectrumTelemetry.asStateFlow()

    fun setMasterEnabled(enabled: Boolean) {
        _uiState.update { it.copy(masterEnabled = enabled) }
        recomputeMagnitudeAndSpectrum()
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        _uiState.update { it.copy(visualizerEnabled = enabled) }
        recomputeMagnitudeAndSpectrum()
    }

    fun selectProcessingTier(tier: DspProcessingTier) {
        _uiState.update { it.copy(activeTier = tier) }
    }

    fun updatePreampDb(preampDb: Float) {
        val clamped = preampDb.coerceIn(-15.0f, 15.0f)
        _uiState.update { it.copy(preampDb = clamped, activePresetName = "Custom") }
        recomputeMagnitudeAndSpectrum()
    }

    fun updateBandGain(index: Int, gainDb: Float) {
        val clamped = gainDb.coerceIn(-15.0f, 15.0f)
        _uiState.update { current ->
            val updatedBands = current.bands.map { band ->
                if (band.index == index) band.copy(gainDb = clamped) else band
            }
            current.copy(bands = updatedBands, activePresetName = "Custom")
        }
        recomputeMagnitudeAndSpectrum()
    }

    fun updateLimiterEnabled(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(limiter = current.limiter.copy(enabled = enabled))
        }
        recomputeMagnitudeAndSpectrum()
    }

    fun applyPreset(preset: EqPreset) {
        _uiState.update { current ->
            current.copy(
                preampDb = preset.preampDb,
                bands = EqualizerState.defaultIso10Bands(preset.bandGainsDb),
                activePresetName = preset.name
            )
        }
        recomputeMagnitudeAndSpectrum()
    }

    fun importEqualizerApoProfile(apoText: String) {
        val parsed = EqualizerApoParser.parse(apoText)
        val normalizedBands = EqualizerApoParser.normalizeToIso10Bands(parsed.bands)
        _uiState.update { current ->
            current.copy(
                preampDb = parsed.preampDb,
                bands = normalizedBands,
                activePresetName = "Imported APO Profile"
            )
        }
        recomputeMagnitudeAndSpectrum()
    }

    fun exportEqualizerApoProfile(): String {
        val current = _uiState.value
        return EqualizerApoParser.export(current.preampDb, current.bands)
    }

    fun onServiceSpectrumTelemetry(telemetry: SpectrumTelemetryState) {
        _spectrumTelemetry.value = telemetry
    }

    private fun recomputeMagnitudeAndSpectrum() {
        val current = _uiState.value
        _magnitudeCurveDb.value = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = current.bands,
            preampDb = current.preampDb,
            sampleRate = current.sampleRateHz
        )
        _spectrumTelemetry.value = SpectrumTelemetryEngine.synthesizeAnalyticalSpectrum(
            state = current,
            mode = _spectrumTelemetry.value.captureMode
        )
    }
}
