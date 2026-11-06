// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Interactive 10-Band Multiband Compressor (MBC) DAW Control Card [v1.2.0-r13]
package dsp.hazy.fx.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.MbcConfig

@Composable
fun MbcEditorCard(
    mbcConfig: MbcConfig,
    bandGainReductionDb: List<Float>,
    onToggleMbcEnabled: (Boolean) -> Unit,
    onToggleUnityBypass: (Boolean) -> Unit,
    onSelectMbcPreset: (String) -> Unit,
    onUpdateMbcBand: (Int, MbcBandConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedBandIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeIdx = selectedBandIndex.coerceIn(0, (mbcConfig.bands.size - 1).coerceAtLeast(0))
    val activeBand = mbcConfig.bands.getOrNull(safeIdx)

    Surface(
        modifier = modifier.fillMaxWidth(),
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
                        text = "10-Band Multiband Compressor (MBC)",
                        style = MaterialTheme.typography.titleSmall,
                        color = HazyFxTokens.PrimaryCyanElectric
                    )
                    Text(
                        text = if (mbcConfig.unityBypass) {
                            "Unity Direct Bypass (1.0:1, 3 ms / 80 ms)"
                        } else {
                            "Active Preset: ${mbcConfig.presetName}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = HazyFxTokens.TextSecondaryMuted
                    )
                }
                Switch(
                    checked = mbcConfig.enabled,
                    onCheckedChange = onToggleMbcEnabled
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onToggleUnityBypass(!mbcConfig.unityBypass) },
                    border = BorderStroke(
                        1.dp,
                        if (mbcConfig.unityBypass) HazyFxTokens.SpectrumPeakMint else HazyFxTokens.SecondaryVioletPulse
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (mbcConfig.unityBypass) HazyFxTokens.SpectrumPeakMint else HazyFxTokens.TextPrimaryHighContrast
                    )
                ) {
                    Text(if (mbcConfig.unityBypass) "Unity MBC Bypass: ON" else "Unity MBC Bypass: OFF")
                }

                listOf("Transparent Mastering", "Warm Broadcast Bus", "Sub-Bass Tightener").forEach { preset ->
                    FilterChip(
                        selected = !mbcConfig.unityBypass && mbcConfig.presetName == preset,
                        onClick = { onSelectMbcPreset(preset) },
                        label = { Text(preset) }
                    )
                }
            }

            if (activeBand != null) {
                val grDb = bandGainReductionDb.getOrElse(safeIdx) { 0.0f }
                Text(
                    text = "Band ${safeIdx + 1} (${activeBand.cutoffFrequencyHz.toInt()} Hz) | GR: -${"%.1f".format(grDb)} dB | Thresh: ${"%.1f".format(activeBand.thresholdDb)} dBFS | Ratio: ${"%.1f".format(activeBand.ratio)}:1",
                    style = MaterialTheme.typography.bodySmall,
                    color = HazyFxTokens.TertiaryAmberLimiter
                )

                Slider(
                    value = activeBand.thresholdDb,
                    onValueChange = { newThresh ->
                        onUpdateMbcBand(safeIdx, activeBand.copy(thresholdDb = newThresh.coerceIn(-60.0f, 0.0f)))
                    },
                    valueRange = -60.0f..0.0f
                )

                Slider(
                    value = activeBand.ratio,
                    onValueChange = { newRatio ->
                        onUpdateMbcBand(safeIdx, activeBand.copy(ratio = newRatio.coerceIn(1.0f, 20.0f)))
                    },
                    valueRange = 1.0f..20.0f
                )
            }
        }
    }
}
