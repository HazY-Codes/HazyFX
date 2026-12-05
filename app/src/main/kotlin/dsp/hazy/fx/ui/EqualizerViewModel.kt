// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) ViewModel StateFlow Controller for 6-Topology EQ, 10-Band MBC, AutoEQ, BS2B/Convolver & Dynamic Bass/Clarity [v1.3.0-r19]
package dsp.hazy.fx.ui

import androidx.lifecycle.ViewModel
import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.model.AudioOutputRouteType
import dsp.hazy.fx.model.AutoEqCategory
import dsp.hazy.fx.model.AutoEqPresetRepository
import dsp.hazy.fx.model.BiquadFilterType
import dsp.hazy.fx.model.Bs2bCrossfeedProfile
import dsp.hazy.fx.model.ClarityExciterMode
import dsp.hazy.fx.model.ConvolverIrPreset
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.DynamicBassMode
import dsp.hazy.fx.model.EqPreset
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.MbcConfig
import dsp.hazy.fx.service.ResolvedOutputRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class EqualizerViewModel : ViewModel() {

    private val telemetryEngine = SpectrumTelemetryEngine()
    private val _state = MutableStateFlow(recalculateTelemetry(EqualizerState(
        semanticVersion = NativeBiquadBridge.getEngineVersion(),
        soundFxHalUuid = NativeBiquadBridge.getSoundFxHalUuid()
    )))
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    val builtInPresets: List<EqPreset> = AutoEqPresetRepository.curatedPresets

    fun setMasterEnabled(enabled: Boolean) {
        _state.update { recalculateTelemetry(it.copy(masterEnabled = enabled)) }
    }

    fun selectProcessingTier(tier: DspProcessingTier) {
        _state.update { recalculateTelemetry(it.copy(activeTier = tier)) }
    }

    fun setBs2bEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(tier2Config = current.tier2Config.copy(bs2bEnabled = enabled))
        }
    }

    fun selectBs2bProfile(profile: Bs2bCrossfeedProfile) {
        _state.update { current ->
            current.copy(tier2Config = current.tier2Config.copy(bs2bEnabled = true, bs2bProfile = profile))
        }
    }

    fun setConvolverEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(tier2Config = current.tier2Config.copy(convolverEnabled = enabled))
        }
    }

    fun selectConvolverIrPreset(preset: ConvolverIrPreset) {
        _state.update { current ->
            current.copy(tier2Config = current.tier2Config.copy(convolverEnabled = true, convolverIrPreset = preset))
        }
    }

    fun setConvolverWetMix(wetMix: Float) {
        _state.update { current ->
            current.copy(tier2Config = current.tier2Config.copy(convolverWetMix = wetMix.coerceIn(0.0f, 1.0f)))
        }
    }

    fun setDynamicBassEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(dynamicBassEnabled = enabled))
        }
    }

    fun selectDynamicBassMode(mode: DynamicBassMode) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(dynamicBassEnabled = true, dynamicBassMode = mode))
        }
    }

    fun setDynamicBassGainDb(gainDb: Float) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(dynamicBassGainDb = gainDb.coerceIn(0.0f, 18.0f)))
        }
    }

    fun setClarityEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(clarityEnabled = enabled))
        }
    }

    fun selectClarityMode(mode: ClarityExciterMode) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(clarityEnabled = true, clarityMode = mode))
        }
    }

    fun setClarityGainDb(gainDb: Float) {
        _state.update { current ->
            current.copy(psychoacousticConfig = current.psychoacousticConfig.copy(clarityGainDb = gainDb.coerceIn(0.0f, 15.0f)))
        }
    }

    fun setPreampDb(preampDb: Float) {
        _state.update { recalculateTelemetry(it.copy(preampDb = preampDb.coerceIn(-24.0f, 24.0f))) }
    }

    fun updateBandGain(index: Int, gainDb: Float) {
        _state.update { current ->
            val updated = current.bands.map { band ->
                if (band.index == index) band.copy(gainDb = gainDb.coerceIn(-18.0f, 18.0f)) else band
            }
            recalculateTelemetry(current.copy(bands = updated, activePresetName = "Custom User Curve"))
        }
    }

    fun updateBandTopology(index: Int, filterType: BiquadFilterType) {
        _state.update { current ->
            val updated = current.bands.map { band ->
                if (band.index == index) band.copy(filterType = filterType) else band
            }
            recalculateTelemetry(current.copy(bands = updated, activePresetName = "Custom User Curve"))
        }
    }

    fun setMbcEnabled(enabled: Boolean) {
        _state.update { current ->
            recalculateTelemetry(current.copy(mbcConfig = current.mbcConfig.copy(enabled = enabled)))
        }
    }

    fun setMbcUnityBypass(unityBypass: Boolean) {
        _state.update { current ->
            val updatedMbc = current.mbcConfig.copy(
                unityBypass = unityBypass,
                presetName = if (unityBypass) "Unity Direct Bypass" else "Custom MBC",
                bands = MbcConfig.defaultMbcBands(unity = unityBypass)
            )
            recalculateTelemetry(current.copy(mbcConfig = updatedMbc))
        }
    }

    fun selectMbcPreset(presetName: String) {
        _state.update { current ->
            val bands = MbcConfig.defaultMbcBands(unity = false).map { band ->
                when (presetName) {
                    "Transparent Mastering" -> band.copy(thresholdDb = -18.0f, ratio = 1.8f, kneeWidthDb = 8.0f)
                    "Warm Broadcast Bus" -> band.copy(thresholdDb = -22.0f, ratio = 3.2f, kneeWidthDb = 6.0f, postGainDb = 1.5f)
                    "Sub-Bass Tightener" -> if (band.index <= 2) {
                        band.copy(thresholdDb = -24.0f, ratio = 4.0f, attackTimeMs = 2.0f, postGainDb = 2.0f)
                    } else {
                        band.copy(thresholdDb = -16.0f, ratio = 1.4f)
                    }
                    else -> band
                }
            }
            recalculateTelemetry(
                current.copy(
                    mbcConfig = current.mbcConfig.copy(
                        enabled = true,
                        unityBypass = false,
                        presetName = presetName,
                        bands = bands
                    )
                )
            )
        }
    }

    fun updateMbcBand(index: Int, updatedBand: MbcBandConfig) {
        _state.update { current ->
            val newBands = current.mbcConfig.bands.mapIndexed { idx, b ->
                if (idx == index) updatedBand else b
            }
            recalculateTelemetry(
                current.copy(
                    mbcConfig = current.mbcConfig.copy(
                        unityBypass = false,
                        presetName = "Custom MBC",
                        bands = newBands
                    )
                )
            )
        }
    }

    fun applyPreset(preset: EqPreset, bindToCurrentRoute: Boolean = false) {
        _state.update { current ->
            val updatedBindings = if (bindToCurrentRoute) {
                current.routePresetBindings + (current.activeOutputRoute to preset.name)
            } else {
                current.routePresetBindings
            }
            recalculateTelemetry(
                current.copy(
                    preampDb = preset.preampDb,
                    bands = EqualizerApoParser.normalizeToIso10Bands(preset.bands),
                    activePresetName = preset.name,
                    routePresetBindings = updatedBindings
                )
            )
        }
    }

    fun setAutoRouteEnabled(enabled: Boolean) {
        _state.update { it.copy(autoRouteEnabled = enabled) }
    }

    fun onHardwareOutputRouteChanged(resolved: ResolvedOutputRoute) {
        _state.update { current ->
            val boundPresetName = current.routePresetBindings[resolved.routeType]
            val autoPreset = if (current.autoRouteEnabled && boundPresetName != null) {
                AutoEqPresetRepository.findByName(boundPresetName)
            } else {
                null
            }
            val nextState = if (autoPreset != null) {
                current.copy(
                    activeOutputRoute = resolved.routeType,
                    activeOutputDeviceName = resolved.deviceName,
                    activePresetName = autoPreset.name,
                    preampDb = autoPreset.preampDb,
                    bands = EqualizerApoParser.normalizeToIso10Bands(autoPreset.bands)
                )
            } else {
                current.copy(
                    activeOutputRoute = resolved.routeType,
                    activeOutputDeviceName = resolved.deviceName
                )
            }
            recalculateTelemetry(nextState)
        }
    }

    fun updateAutoEqSearch(query: String, category: AutoEqCategory = _state.value.selectedAutoEqCategory) {
        _state.update { it.copy(autoEqSearchQuery = query, selectedAutoEqCategory = category) }
    }

    fun importEqualizerApoProfile(apoText: String, profileName: String = "Imported APO") {
        val parsed = EqualizerApoParser.parse(apoText, profileName)
        applyPreset(parsed)
    }

    fun exportCurrentEqualizerApoProfile(): String {
        val current = _state.value
        return EqualizerApoParser.export(
            EqPreset(
                name = current.activePresetName,
                preampDb = current.preampDb,
                bands = current.bands
            )
        )
    }

    private fun recalculateTelemetry(input: EqualizerState): EqualizerState {
        val curve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = input.bands,
            preampDb = input.preampDb
        )
        val pinkBins = telemetryEngine.generatePinkNoiseReferenceBins(
            bands = input.bands,
            preampDb = input.preampDb
        )
        val (smoothedBins, peakBins) = telemetryEngine.smoothFrame(pinkBins)
        val bandGr = telemetryEngine.computePerBandGainReductionDb(
            fftBinsDb = smoothedBins,
            bands = input.bands,
            mbcConfig = input.mbcConfig,
            preampDb = input.preampDb
        )
        val masterGr = telemetryEngine.computeMasterLimiterReductionDb(
            fftBinsDb = smoothedBins,
            bands = input.bands,
            preampDb = input.preampDb,
            limiter = input.limiter
        )
        return input.copy(
            frequencyResponseCurveDb = curve,
            fftSpectrumBinsDb = smoothedBins,
            fftPeakHoldBinsDb = peakBins,
            bandGainReductionDb = bandGr,
            masterLimiterReductionDb = masterGr
        )
    }

    override fun onCleared() {
        telemetryEngine.release()
        super.onCleared()
    }
}
