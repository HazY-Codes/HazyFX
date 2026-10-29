// [v1.1.0-r9] feat(ui): integrate real-time FFT spectrum analyzer, gain-reduction metering, and AGSL OLED shader into EqualizerScreen
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.SpectrumTelemetryState
import dsp.hazy.fx.ui.AgslSpectrumShader.drawSpectrumAndEqCanvas
import java.util.Locale

@Composable
fun EqualizerScreen(
    state: EqualizerState,
    magnitudeCurveDb: List<Float>,
    spectrumTelemetry: SpectrumTelemetryState,
    onToggleMaster: (Boolean) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onSelectTier: (DspProcessingTier) -> Unit,
    onPreampChanged: (Float) -> Unit,
    onBandGainChanged: (Int, Float) -> Unit,
    onLimiterToggled: (Boolean) -> Unit,
    onSelectPresetIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HazyFxTokens.OledCanvasBlack)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar with Live SemVer Telemetry Badge
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "HazyFX Audio DSP",
                            color = HazyFxTokens.TextPrimaryHighEmphasis,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.semanticVersion,
                            color = HazyFxTokens.PrimaryCyanElectric,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${state.activeTier.title} • ${state.lastActivePackage}",
                        color = HazyFxTokens.TextSecondaryMediumEmphasis,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.masterEnabled,
                    onCheckedChange = onToggleMaster
                )
            }
        }

        // Execution Tier Selector (Tier 1 DynamicsProcessing -> Tier 2 Shizuku -> Tier 3 Root)
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Execution Engine Tier",
                    color = HazyFxTokens.TextPrimaryHighEmphasis,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DspProcessingTier.entries.forEach { tier ->
                        FilterChip(
                            selected = state.activeTier == tier,
                            onClick = { onSelectTier(tier) },
                            label = {
                                Text(
                                    text = tier.title,
                                    fontSize = 12.sp
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.activeTier.subtitle,
                    color = HazyFxTokens.TextSecondaryMediumEmphasis,
                    fontSize = 11.sp
                )
            }
        }

        // DAW-Style AGSL Real-Time FFT Spectrum, Gain-Reduction Meter & RBJ Biquad Curve
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Real-Time 64-Bin FFT Spectrum & RBJ Biquad Curve",
                            color = HazyFxTokens.TextPrimaryHighEmphasis,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%s • Peak GR: -%.1f dB",
                                spectrumTelemetry.captureMode.label,
                                spectrumTelemetry.masterGainReductionDb
                            ),
                            color = if (spectrumTelemetry.masterGainReductionDb > 0.5f) {
                                HazyFxTokens.TertiaryAmberLimiter
                            } else {
                                HazyFxTokens.TextSecondaryMediumEmphasis
                            },
                            fontSize = 11.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "FFT",
                            color = HazyFxTokens.SecondaryVioletPulse,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = state.visualizerEnabled,
                            onCheckedChange = onToggleVisualizer
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FrequencyResponseCanvas(
                    curvePointsDb = magnitudeCurveDb,
                    spectrumTelemetry = spectrumTelemetry,
                    preampDb = state.preampDb,
                    limiterEnabled = state.limiter.enabled,
                    limiterThresholdDb = state.limiter.thresholdDb,
                    visualizerEnabled = state.visualizerEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "20 Hz", color = HazyFxTokens.TextSecondaryMediumEmphasis, fontSize = 10.sp)
                    Text(text = "100 Hz", color = HazyFxTokens.TextSecondaryMediumEmphasis, fontSize = 10.sp)
                    Text(text = "1 kHz", color = HazyFxTokens.TextSecondaryMediumEmphasis, fontSize = 10.sp)
                    Text(text = "10 kHz", color = HazyFxTokens.TextSecondaryMediumEmphasis, fontSize = 10.sp)
                    Text(text = "20 kHz", color = HazyFxTokens.TextSecondaryMediumEmphasis, fontSize = 10.sp)
                }
            }
        }

        // Built-In Presets Row
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EqualizerState.BUILTIN_PRESETS.forEachIndexed { idx, preset ->
                FilterChip(
                    selected = state.activePresetName == preset.name,
                    onClick = { onSelectPresetIndex(idx) },
                    label = { Text(text = preset.name, fontSize = 12.sp) }
                )
            }
        }

        // Preamp & Brickwall Limiter Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = String.format(Locale.US, "Input Preamp: %+.1f dB", state.preampDb),
                        color = HazyFxTokens.SecondaryVioletPulse,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Brickwall Limiter",
                            color = HazyFxTokens.TertiaryAmberLimiter,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.limiter.enabled,
                            onCheckedChange = onLimiterToggled
                        )
                    }
                }
                Slider(
                    value = state.preampDb,
                    onValueChange = onPreampChanged,
                    valueRange = -15.0f..15.0f
                )
            }
        }

        // 10-Band ISO Parametric/Graphic Equalizer Bank
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "10-Band ISO Parametric Equalizer (DynamicsProcessing PreEQ + PostEQ)",
                    color = HazyFxTokens.TextPrimaryHighEmphasis,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                state.bands.forEach { band ->
                    val bandGrDb = spectrumTelemetry.bandGainReductionDb.getOrElse(band.index) { 0.0f }
                    EqBandRow(
                        band = band,
                        gainReductionDb = bandGrDb,
                        onGainChange = { newGain -> onBandGainChanged(band.index, newGain) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyResponseCanvas(
    curvePointsDb: List<Float>,
    spectrumTelemetry: SpectrumTelemetryState,
    preampDb: Float,
    limiterEnabled: Boolean,
    limiterThresholdDb: Float,
    visualizerEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawSpectrumAndEqCanvas(
            curvePointsDb = curvePointsDb,
            spectrumTelemetry = spectrumTelemetry,
            preampDb = preampDb,
            limiterEnabled = limiterEnabled,
            limiterThresholdDb = limiterThresholdDb,
            visualizerEnabled = visualizerEnabled
        )
    }
}

@Composable
private fun EqBandRow(
    band: EqBand,
    gainReductionDb: Float,
    onGainChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val freqLabel = if (band.centerFreqHz >= 1000f) {
                String.format(Locale.US, "%.1f kHz", band.centerFreqHz / 1000f)
            } else {
                String.format(Locale.US, "%.1f Hz", band.centerFreqHz)
            }
            Text(
                text = "$freqLabel  (Q=${String.format(Locale.US, "%.2f", band.qFactor)})",
                color = HazyFxTokens.TextPrimaryHighEmphasis,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (gainReductionDb > 0.05f) {
                    Text(
                        text = String.format(Locale.US, "GR -%.1f dB", gainReductionDb),
                        color = HazyFxTokens.TertiaryAmberLimiter,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = String.format(Locale.US, "%+.1f dB", band.gainDb),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Slider(
            value = band.gainDb,
            onValueChange = onGainChange,
            valueRange = -15.0f..15.0f
        )
    }
}
