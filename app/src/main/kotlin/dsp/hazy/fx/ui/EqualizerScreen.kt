// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Pure OLED Material 3 DAW Equalizer, AGSL Visualizer, MBC, AutoEQ, BS2B/Convolver & Dynamic Bass/Clarity Screen [v1.3.0-r19]
package dsp.hazy.fx.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dsp.hazy.fx.model.AudioOutputRouteType
import dsp.hazy.fx.model.AutoEqCategory
import dsp.hazy.fx.model.AutoEqPresetRepository
import dsp.hazy.fx.model.Bs2bCrossfeedProfile
import dsp.hazy.fx.model.ClarityExciterMode
import dsp.hazy.fx.model.ConvolverIrPreset
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.DynamicBassMode
import dsp.hazy.fx.model.EqPreset
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.service.ResolvedOutputRoute

@Composable
fun EqualizerScreen(
    state: EqualizerState,
    onToggleMaster: (Boolean) -> Unit,
    onSelectTier: (DspProcessingTier) -> Unit,
    onPreampChanged: (Float) -> Unit,
    onBandGainChanged: (Int, Float) -> Unit,
    onToggleMbcEnabled: (Boolean) -> Unit,
    onToggleMbcUnityBypass: (Boolean) -> Unit,
    onSelectMbcPreset: (String) -> Unit,
    onUpdateMbcBand: (Int, MbcBandConfig) -> Unit,
    onToggleAutoRoute: (Boolean) -> Unit,
    onSelectOutputRoute: (ResolvedOutputRoute) -> Unit,
    onSearchAutoEq: (String, AutoEqCategory) -> Unit,
    onApplyPreset: (EqPreset, Boolean) -> Unit,
    onToggleBs2b: (Boolean) -> Unit = {},
    onSelectBs2bProfile: (Bs2bCrossfeedProfile) -> Unit = {},
    onToggleConvolver: (Boolean) -> Unit = {},
    onSelectConvolverIr: (ConvolverIrPreset) -> Unit = {},
    onConvolverWetMixChanged: (Float) -> Unit = {},
    onToggleDynamicBass: (Boolean) -> Unit = {},
    onSelectDynamicBassMode: (DynamicBassMode) -> Unit = {},
    onDynamicBassGainChanged: (Float) -> Unit = {},
    onToggleClarity: (Boolean) -> Unit = {},
    onSelectClarityMode: (ClarityExciterMode) -> Unit = {},
    onClarityGainChanged: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val filteredAutoEq = AutoEqPresetRepository.searchPresets(
        query = state.autoEqSearchQuery,
        category = state.selectedAutoEqCategory
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HazyFxTokens.OledCanvasBlack)
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "HazyFX Audio DSP Suite",
                    style = MaterialTheme.typography.titleLarge,
                    color = HazyFxTokens.TextPrimaryHighContrast
                )
                Text(
                    text = "${state.semanticVersion} | ${state.activeTier.badge} | ${state.activeOutputRoute.displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = HazyFxTokens.PrimaryCyanElectric
                )
            }
            Switch(
                checked = state.masterEnabled,
                onCheckedChange = onToggleMaster
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DspProcessingTier.entries.forEach { tier ->
                FilterChip(
                    selected = state.activeTier == tier,
                    onClick = { onSelectTier(tier) },
                    label = { Text(tier.badge) }
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            color = HazyFxTokens.OledCanvasBlack,
            border = BorderStroke(1.dp, HazyFxTokens.SurfaceCardBorder),
            shape = MaterialTheme.shapes.medium
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h * 0.5f

                drawLine(
                    color = HazyFxTokens.SurfaceCardBorder,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.5f
                )

                val bins = state.fftSpectrumBinsDb
                val peaks = state.fftPeakHoldBinsDb
                if (bins.isNotEmpty()) {
                    val binWidth = w / bins.size.toFloat()
                    bins.forEachIndexed { idx, db ->
                        val norm = ((db + 90.0f) / 90.0f).coerceIn(0.0f, 1.0f)
                        val barTop = h * (1.0f - norm)
                        val x = idx * binWidth + binWidth * 0.5f
                        drawLine(
                            color = HazyFxTokens.SecondaryVioletPulse.copy(alpha = 0.32f),
                            start = Offset(x, h),
                            end = Offset(x, barTop),
                            strokeWidth = binWidth * 0.65f
                        )
                        val peakDb = peaks.getOrElse(idx) { db }
                        val peakNorm = ((peakDb + 90.0f) / 90.0f).coerceIn(0.0f, 1.0f)
                        val peakY = h * (1.0f - peakNorm)
                        drawCircle(
                            color = HazyFxTokens.SpectrumPeakMint,
                            radius = 2.2f,
                            center = Offset(x, peakY)
                        )
                    }
                }

                val grList = state.bandGainReductionDb
                if (grList.isNotEmpty()) {
                    val grStep = w / grList.size.toFloat()
                    grList.forEachIndexed { idx, grDb ->
                        val grHeight = (grDb / 24.0f).coerceIn(0.0f, 1.0f) * (h * 0.45f)
                        val x = idx * grStep + grStep * 0.5f
                        drawLine(
                            color = HazyFxTokens.TertiaryAmberLimiter,
                            start = Offset(x, 0f),
                            end = Offset(x, grHeight),
                            strokeWidth = 6.0f
                        )
                    }
                }

                val curve = state.frequencyResponseCurveDb
                if (curve.size >= 2) {
                    val path = Path()
                    curve.forEachIndexed { idx, db ->
                        val x = (idx.toFloat() / (curve.size - 1).toFloat()) * w
                        val y = midY - (db.coerceIn(-18.0f, 18.0f) / 18.0f) * (h * 0.42f)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = HazyFxTokens.PrimaryCyanElectric,
                        style = Stroke(width = 4.0f)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = HazyFxTokens.SurfaceElevated,
            border = BorderStroke(1.dp, HazyFxTokens.SurfaceCardBorder),
            shape = MaterialTheme.shapes.medium
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tier 2 Shizuku DSP: BS2B Crossfeed & C++23 FFT Convolver",
                            style = MaterialTheme.typography.titleSmall,
                            color = HazyFxTokens.PrimaryCyanElectric
                        )
                        Text(
                            text = "${state.tier2Config.bs2bProfile.label} | ${state.tier2Config.convolverIrPreset.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = HazyFxTokens.TextSecondaryMuted
                        )
                    }
                    Switch(
                        checked = state.tier2Config.bs2bEnabled,
                        onCheckedChange = onToggleBs2b
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Bs2bCrossfeedProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = state.tier2Config.bs2bProfile == profile,
                            onClick = { onSelectBs2bProfile(profile) },
                            label = { Text(profile.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Partitioned FFT Convolver Wet Mix: ${(state.tier2Config.convolverWetMix * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = HazyFxTokens.SpectrumPeakMint
                    )
                    Switch(
                        checked = state.tier2Config.convolverEnabled,
                        onCheckedChange = onToggleConvolver
                    )
                }

                Slider(
                    value = state.tier2Config.convolverWetMix,
                    onValueChange = onConvolverWetMixChanged,
                    valueRange = 0.0f..1.0f
                )

                ConvolverIrPreset.entries.forEach { irPreset ->
                    FilterChip(
                        selected = state.tier2Config.convolverIrPreset == irPreset,
                        onClick = { onSelectConvolverIr(irPreset) },
                        label = { Text(irPreset.label) }
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = HazyFxTokens.SurfaceElevated,
            border = BorderStroke(1.dp, HazyFxTokens.SurfaceCardBorder),
            shape = MaterialTheme.shapes.medium
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tier 2 & 3 Psychoacoustic: C++23 Dynamic Bass & Clarity Exciter",
                            style = MaterialTheme.typography.titleSmall,
                            color = HazyFxTokens.SecondaryVioletPulse
                        )
                        Text(
                            text = "${state.psychoacousticConfig.dynamicBassMode.label} (+${"%.1f".format(state.psychoacousticConfig.dynamicBassGainDb)} dB) | ${state.psychoacousticConfig.clarityMode.label} (+${"%.1f".format(state.psychoacousticConfig.clarityGainDb)} dB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = HazyFxTokens.TextSecondaryMuted
                        )
                    }
                    Switch(
                        checked = state.psychoacousticConfig.dynamicBassEnabled,
                        onCheckedChange = onToggleDynamicBass
                    )
                }

                DynamicBassMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.psychoacousticConfig.dynamicBassMode == mode,
                        onClick = { onSelectDynamicBassMode(mode) },
                        label = { Text(mode.label) }
                    )
                }

                Slider(
                    value = state.psychoacousticConfig.dynamicBassGainDb,
                    onValueChange = onDynamicBassGainChanged,
                    valueRange = 0.0f..18.0f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Psychoacoustic Clarity Exciter (+${"%.1f".format(state.psychoacousticConfig.clarityGainDb)} dB) | SoundFX UUID: ${state.soundFxHalUuid.take(8)}...",
                        style = MaterialTheme.typography.bodySmall,
                        color = HazyFxTokens.SpectrumPeakMint
                    )
                    Switch(
                        checked = state.psychoacousticConfig.clarityEnabled,
                        onCheckedChange = onToggleClarity
                    )
                }

                ClarityExciterMode.entries.forEach { cMode ->
                    FilterChip(
                        selected = state.psychoacousticConfig.clarityMode == cMode,
                        onClick = { onSelectClarityMode(cMode) },
                        label = { Text(cMode.label) }
                    )
                }

                Slider(
                    value = state.psychoacousticConfig.clarityGainDb,
                    onValueChange = onClarityGainChanged,
                    valueRange = 0.0f..15.0f
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = HazyFxTokens.SurfaceElevated,
            border = BorderStroke(1.dp, HazyFxTokens.SurfaceCardBorder),
            shape = MaterialTheme.shapes.medium
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Per-Device Output Routing & AutoEQ Browser",
                            style = MaterialTheme.typography.titleSmall,
                            color = HazyFxTokens.SpectrumPeakMint
                        )
                        Text(
                            text = "Active Sink: ${state.activeOutputDeviceName} (${state.activePresetName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = HazyFxTokens.TextSecondaryMuted
                        )
                    }
                    Switch(
                        checked = state.autoRouteEnabled,
                        onCheckedChange = onToggleAutoRoute
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioOutputRouteType.entries.forEach { route ->
                        FilterChip(
                            selected = state.activeOutputRoute == route,
                            onClick = {
                                onSelectOutputRoute(ResolvedOutputRoute(route, route.displayName))
                            },
                            label = { Text(route.name) }
                        )
                    }
                }

                OutlinedTextField(
                    value = state.autoEqSearchQuery,
                    onValueChange = { onSearchAutoEq(it, state.selectedAutoEqCategory) },
                    label = { Text("Search AutoEQ / Drive Profiles (MDR-R10, HE-R9, Liberty 5 Pro...)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AutoEqCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = state.selectedAutoEqCategory == cat,
                            onClick = { onSearchAutoEq(state.autoEqSearchQuery, cat) },
                            label = { Text(cat.label) }
                        )
                    }
                }

                filteredAutoEq.forEach { preset ->
                    FilterChip(
                        selected = state.activePresetName == preset.name,
                        onClick = { onApplyPreset(preset, true) },
                        label = {
                            Text("${preset.name} (${"%.1f".format(preset.preampDb)} dB | ${preset.sourceCitation})")
                        }
                    )
                }
            }
        }

        MbcEditorCard(
            mbcConfig = state.mbcConfig,
            bandGainReductionDb = state.bandGainReductionDb,
            onToggleMbcEnabled = onToggleMbcEnabled,
            onToggleUnityBypass = onToggleMbcUnityBypass,
            onSelectMbcPreset = onSelectMbcPreset,
            onUpdateMbcBand = onUpdateMbcBand
        )

        Text(
            text = "Preamp: ${"%.1f".format(state.preampDb)} dB | Limiter GR: -${"%.1f".format(state.masterLimiterReductionDb)} dB",
            style = MaterialTheme.typography.titleSmall,
            color = HazyFxTokens.TertiaryAmberLimiter
        )
        Slider(
            value = state.preampDb,
            onValueChange = onPreampChanged,
            valueRange = -18.0f..18.0f
        )

        state.bands.forEach { band ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${band.frequencyHz} Hz [${band.filterType.apoCode}] : ${"%.1f".format(band.gainDb)} dB (Q=${"%.2f".format(band.qFactor)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = HazyFxTokens.TextPrimaryHighContrast
                )
                Slider(
                    value = band.gainDb,
                    onValueChange = { onBandGainChanged(band.index, it) },
                    valueRange = -18.0f..18.0f
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun EqualizerScreenPreview() {
    HazyFxTheme {
        EqualizerScreen(
            state = EqualizerState(),
            onToggleMaster = {},
            onSelectTier = {},
            onPreampChanged = {},
            onBandGainChanged = { _, _ -> },
            onToggleMbcEnabled = {},
            onToggleMbcUnityBypass = {},
            onSelectMbcPreset = {},
            onUpdateMbcBand = { _, _ -> },
            onToggleAutoRoute = {},
            onSelectOutputRoute = {},
            onSearchAutoEq = { _, _ -> },
            onApplyPreset = { _, _ -> }
        )
    }
}
