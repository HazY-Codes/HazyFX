// [v1.1.0-r11] feat(ui): add MbcEditorSheet with interactive 10-band Multiband Compressor & Unity MBC Bypass controls
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by Equalizer314 (https://github.com/bearinmindcat/Equalizer314)
// and RootlessJamesDSP Direct Mode (https://github.com/timschneeb/RootlessJamesDSP)

package dsp.hazy.fx.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.MbcConfig
import java.util.Locale

@Composable
fun MbcEditorCard(
    mbcConfig: MbcConfig,
    bandGainReductionDb: List<Float>,
    onToggleMbcEnabled: (Boolean) -> Unit,
    onToggleUnityBypass: (Boolean) -> Unit,
    onSelectMbcPresetIndex: (Int) -> Unit,
    onSelectMbcBandIndex: (Int) -> Unit,
    onUpdateMbcBand: (MbcBandConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = mbcConfig.selectedBandIndex.coerceIn(0, (mbcConfig.bands.size - 1).coerceAtLeast(0))
    val activeBand = mbcConfig.bands.getOrElse(selectedIndex) {
        MbcBandConfig(index = 0, centerFreqHz = 31.5f)
    }
    val selectedBandGrDb = bandGainReductionDb.getOrElse(selectedIndex) { 0.0f }

    Card(
        colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "10-Band Multiband Compressor (DynamicsProcessing MBC)",
                        color = HazyFxTokens.TextPrimaryHighEmphasis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (mbcConfig.unityBypass) {
                            "Mode: Unity Direct Bypass (1.0:1 Ratio • 3 ms / 80 ms)"
                        } else {
                            "Mode: Interactive 10-Band Dynamics • ${mbcConfig.activeMbcPresetName}"
                        },
                        color = if (mbcConfig.unityBypass) {
                            HazyFxTokens.SpectrumPeakMint
                        } else {
                            HazyFxTokens.SecondaryVioletPulse
                        },
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = mbcConfig.enabled,
                    onCheckedChange = onToggleMbcEnabled
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = mbcConfig.unityBypass,
                    onClick = { onToggleUnityBypass(!mbcConfig.unityBypass) },
                    label = {
                        Text(
                            text = if (mbcConfig.unityBypass) "Unity MBC Bypass: ON" else "Unity MBC Bypass: OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
                MbcConfig.BUILTIN_MBC_PRESETS.forEachIndexed { idx, preset ->
                    FilterChip(
                        selected = mbcConfig.activeMbcPresetName == preset.name,
                        onClick = { onSelectMbcPresetIndex(idx) },
                        label = { Text(text = preset.name, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                mbcConfig.bands.forEach { band ->
                    val freqText = if (band.centerFreqHz >= 1000f) {
                        String.format(Locale.US, "%.1fk", band.centerFreqHz / 1000f)
                    } else {
                        String.format(Locale.US, "%.0fHz", band.centerFreqHz)
                    }
                    val grDb = bandGainReductionDb.getOrElse(band.index) { 0.0f }
                    val chipText = if (grDb > 0.1f) {
                        String.format(Locale.US, "%s (-%.1fdB)", freqText, grDb)
                    } else {
                        freqText
                    }
                    FilterChip(
                        selected = band.index == selectedIndex,
                        onClick = { onSelectMbcBandIndex(band.index) },
                        label = { Text(text = chipText, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val bandFreqLabel = if (activeBand.centerFreqHz >= 1000f) {
                    String.format(Locale.US, "%.1f kHz", activeBand.centerFreqHz / 1000f)
                } else {
                    String.format(Locale.US, "%.1f Hz", activeBand.centerFreqHz)
                }
                Text(
                    text = "Band ${activeBand.index + 1} ($bandFreqLabel) • GR: -${String.format(Locale.US, "%.1f", selectedBandGrDb)} dB",
                    color = HazyFxTokens.PrimaryCyanElectric,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Band Active",
                        color = HazyFxTokens.TextSecondaryMediumEmphasis,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = activeBand.enabled,
                        onCheckedChange = { enabled ->
                            onUpdateMbcBand(activeBand.copy(enabled = enabled))
                        }
                    )
                }
            }

            MbcParameterSlider(
                label = "Threshold",
                valueText = String.format(Locale.US, "%.1f dBFS", activeBand.thresholdDb),
                value = activeBand.thresholdDb,
                valueRange = -60.0f..0.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(thresholdDb = it)) }
            )

            MbcParameterSlider(
                label = "Compression Ratio",
                valueText = String.format(
                    Locale.US,
                    "%.1f : 1%s",
                    if (mbcConfig.unityBypass) 1.0f else activeBand.ratio,
                    if (mbcConfig.unityBypass) " (Unity)" else ""
                ),
                value = activeBand.ratio,
                valueRange = 1.0f..20.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(ratio = it)) }
            )

            MbcParameterSlider(
                label = "Attack / Release",
                valueText = String.format(
                    Locale.US,
                    "%.1f ms / %.0f ms",
                    activeBand.attackTimeMs,
                    activeBand.releaseTimeMs
                ),
                value = activeBand.attackTimeMs,
                valueRange = 0.5f..200.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(attackTimeMs = it)) }
            )

            MbcParameterSlider(
                label = "Release Time",
                valueText = String.format(Locale.US, "%.0f ms", activeBand.releaseTimeMs),
                value = activeBand.releaseTimeMs,
                valueRange = 10.0f..1000.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(releaseTimeMs = it)) }
            )

            MbcParameterSlider(
                label = "Soft Knee Width & Noise Gate",
                valueText = String.format(
                    Locale.US,
                    "Knee %.1f dB • Gate %.0f dBFS",
                    activeBand.kneeWidthDb,
                    activeBand.noiseGateThresholdDb
                ),
                value = activeBand.kneeWidthDb,
                valueRange = 0.0f..24.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(kneeWidthDb = it)) }
            )

            MbcParameterSlider(
                label = "Make-Up Post-Gain",
                valueText = String.format(Locale.US, "%+.1f dB", activeBand.postGainDb),
                value = activeBand.postGainDb,
                valueRange = -12.0f..12.0f,
                onValueChange = { onUpdateMbcBand(activeBand.copy(postGainDb = it)) }
            )
        }
    }
}

@Composable
private fun MbcParameterSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = HazyFxTokens.TextSecondaryMediumEmphasis,
                fontSize = 11.sp
            )
            Text(
                text = valueText,
                color = HazyFxTokens.TextPrimaryHighEmphasis,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
