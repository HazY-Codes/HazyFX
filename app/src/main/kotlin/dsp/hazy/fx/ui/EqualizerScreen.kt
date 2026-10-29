// [v1.0.0-r6] feat(ui): implement Material 3 Expressive EqualizerScreen with DAW response curve and 10-band sliders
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerState
import java.util.Locale

@Composable
fun EqualizerScreen(
    state: EqualizerState,
    magnitudeCurveDb: List<Float>,
    onToggleMaster: (Boolean) -> Unit,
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
        // Header Bar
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
                Column {
                    Text(
                        text = "HazyFX Audio DSP (${state.semanticVersion})",
                        color = HazyFxTokens.TextPrimaryHighEmphasis,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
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

        // DAW-Style Frequency Response & Limiter Threshold Curve
        Card(
            colors = CardDefaults.cardColors(containerColor = HazyFxTokens.ElevatedCardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Real-Time Biquad Magnitude Response (-18 dB to +18 dB)",
                    color = HazyFxTokens.TextPrimaryHighEmphasis,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                FrequencyResponseCanvas(
                    curvePointsDb = magnitudeCurveDb,
                    limiterEnabled = state.limiter.enabled,
                    limiterThresholdDb = state.limiter.thresholdDb,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )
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
                    EqBandRow(
                        band = band,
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
    limiterEnabled: Boolean,
    limiterThresholdDb: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val zeroDbY = height * 0.5f
        val maxAbsDb = 18.0f

        // 0 dB reference grid line
        drawLine(
            color = HazyFxTokens.TextSecondaryMediumEmphasis.copy(alpha = 0.35f),
            start = Offset(0f, zeroDbY),
            end = Offset(width, zeroDbY),
            strokeWidth = 1.5f
        )

        if (limiterEnabled) {
            val limiterY = (zeroDbY - (limiterThresholdDb / maxAbsDb) * (height * 0.45f))
                .coerceIn(0f, height)
            drawLine(
                color = HazyFxTokens.TertiaryAmberLimiter.copy(alpha = 0.75f),
                start = Offset(0f, limiterY),
                end = Offset(width, limiterY),
                strokeWidth = 2.0f
            )
        }

        if (curvePointsDb.size >= 2) {
            val path = Path()
            curvePointsDb.forEachIndexed { idx, db ->
                val x = (idx.toFloat() / (curvePointsDb.size - 1).toFloat()) * width
                val y = (zeroDbY - (db / maxAbsDb) * (height * 0.45f)).coerceIn(2f, height - 2f)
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

@Composable
private fun EqBandRow(
    band: EqBand,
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
            Text(
                text = String.format(Locale.US, "%+.1f dB", band.gainDb),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = band.gainDb,
            onValueChange = onGainChange,
            valueRange = -15.0f..15.0f
        )
    }
}
