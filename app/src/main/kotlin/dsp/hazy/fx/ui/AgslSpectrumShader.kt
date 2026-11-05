// [v1.1.0-r9] feat(ui): implement AGSL RuntimeShader OLED spectrum & gain-reduction visualizer with API 31+ fallback
// SPDX-License-Identifier: GPL-3.0-only
// Grounded in 02_Prompts/agsl_visualizer_shader_uniforms.json (04-themer + suzu)

package dsp.hazy.fx.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import dsp.hazy.fx.model.SpectrumTelemetryState
import kotlin.math.max

/**
 * Hardware-accelerated AGSL OLED Visualizer Shader (`Android 13+ / API 33+`) paired with a
 * deterministic Compose `Canvas` fallback (`Android 12 / API 31-32`).
 * Renders:
 * 1. Pure OLED black (`#000000`) backdrop with subtle AGSL harmonic glow proportional to FFT energy.
 * 2. 64-bin logarithmic FFT spectrum bars (`SecondaryVioletPulse 0xFFB388FF`) and peak-hold contour (`0xFF69F0AE`).
 * 3. Per-band and master compressor/limiter gain-reduction metering bars (`TertiaryAmberLimiter 0xFFFFCA28`) hanging from the top ceiling.
 * 4. Real-time 64-bit RBJ biquad magnitude response curve (`PrimaryCyanElectric 0xFF00E5FF`).
 */
object AgslSpectrumShader {

    const val SHADER_NAME = "HazyFxSpectrumGlowShader"
    const val MIN_TEXT_CONTRAST_GUARD = 4.5f
    const val MIN_UI_CONTRAST_GUARD = 3.0f

    /**
     * AGSL source string conforming to Android 13+ (API 33+) `android.graphics.RuntimeShader`.
     * Uniforms mirror `02_Prompts/agsl_visualizer_shader_uniforms.json`.
     */
    const val AGSL_SOURCE: String = """
        uniform float2 uResolution;
        uniform float uPreampGainDb;
        uniform float uMeanSpectrumEnergy;
        uniform float uPeakGainReductionDb;
        uniform float uLimiterThresholdNorm;
        uniform int uLimiterActive;
        uniform half4 uPrimaryCurveColor;
        uniform half4 uSpectrumFillColor;
        uniform half4 uLimiterLineColor;
        uniform half4 uPeakHoldMintColor;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            // Pure OLED black base (#000000)
            half3 oledBase = half3(0.0, 0.0, 0.0);

            // Vertical harmonic aura proportional to live FFT energy (SecondaryVioletPulse #B388FF)
            float energyNorm = clamp(uMeanSpectrumEnergy, 0.0, 1.0);
            float verticalGlow = (1.0 - uv.y) * energyNorm * 0.24;
            half3 violetPulse = uSpectrumFillColor.rgb * half(verticalGlow);

            // Subtle cyan horizon glow near 0 dB center axis (PrimaryCyanElectric #00E5FF)
            float centerDist = abs(uv.y - 0.5);
            float axisGlow = exp(-centerDist * 14.0) * (0.08 + 0.06 * energyNorm);
            half3 cyanAxis = uPrimaryCurveColor.rgb * half(axisGlow);

            // Top ceiling amber compression glow when gain reduction is active (TertiaryAmberLimiter #FFCA28)
            float grNorm = clamp(uPeakGainReductionDb / 18.0, 0.0, 1.0);
            float ceilingGlow = (uLimiterActive == 1)
                ? exp(-uv.y * 8.0) * grNorm * 0.30
                : 0.0;
            half3 amberCeiling = uLimiterLineColor.rgb * half(ceilingGlow);

            // Faint peak-hold mint tint at the floor under high FFT energy
            float mintGlow = uv.y * energyNorm * energyNorm * 0.06;
            half3 mintFloor = uPeakHoldMintColor.rgb * half(mintGlow);

            half3 finalRgb = clamp(oledBase + violetPulse + cyanAxis + amberCeiling + mintFloor, half3(0.0), half3(1.0));
            return half4(finalRgb, 1.0);
        }
    """

    /**
     * Computes normalized `[0.0, 1.0]` mean spectrum energy from 64-bin dBFS telemetry (`-90 dB` to `0 dB`).
     */
    fun computeNormalizedSpectrumEnergy(logBinsDb: List<Float>): Float {
        if (logBinsDb.isEmpty()) return 0.0f
        var sum = 0.0f
        for (db in logBinsDb) {
            val norm = ((db.coerceIn(-90.0f, 0.0f) + 90.0f) / 90.0f)
            sum += norm
        }
        return (sum / logBinsDb.size.toFloat()).coerceIn(0.0f, 1.0f)
    }

    /**
     * Renders the complete DAW spectrum, gain-reduction ceiling meters, limiter threshold, and RBJ biquad curve.
     */
    fun DrawScope.drawSpectrumAndEqCanvas(
        curvePointsDb: List<Float>,
        spectrumTelemetry: SpectrumTelemetryState,
        preampDb: Float,
        limiterEnabled: Boolean,
        limiterThresholdDb: Float,
        visualizerEnabled: Boolean
    ) {
        val width = size.width
        val height = size.height
        val zeroDbY = height * 0.5f
        val maxAbsDb = 18.0f

        val meanEnergy = if (visualizerEnabled) {
            computeNormalizedSpectrumEnergy(spectrumTelemetry.logBinsDb)
        } else {
            0.0f
        }
        val limiterNorm = ((maxAbsDb - limiterThresholdDb.coerceIn(-maxAbsDb, maxAbsDb)) / (2.0f * maxAbsDb))
            .coerceIn(0.0f, 1.0f)

        // 1. Backdrop: AGSL RuntimeShader on Android 13+ (API 33+) with deterministic Brush fallback on API 31-32
        var agslRendered = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val shader = RuntimeShader(AGSL_SOURCE).apply {
                    setFloatUniform("uResolution", max(1.0f, width), max(1.0f, height))
                    setFloatUniform("uPreampGainDb", preampDb)
                    setFloatUniform("uMeanSpectrumEnergy", meanEnergy)
                    setFloatUniform("uPeakGainReductionDb", spectrumTelemetry.masterGainReductionDb)
                    setFloatUniform("uLimiterThresholdNorm", limiterNorm)
                    setIntUniform("uLimiterActive", if (limiterEnabled) 1 else 0)
                    setFloatUniform("uPrimaryCurveColor", 0.0f, 0.898f, 1.0f, 1.0f)
                    setFloatUniform("uSpectrumFillColor", 0.702f, 0.533f, 1.0f, 0.52f)
                    setFloatUniform("uLimiterLineColor", 1.0f, 0.792f, 0.157f, 0.88f)
                    setFloatUniform("uPeakHoldMintColor", 0.412f, 0.941f, 0.682f, 0.90f)
                }
                drawRect(brush = ShaderBrush(shader), size = size)
                agslRendered = true
            } catch (_: Throwable) {
                agslRendered = false
            }
        }

        if (!agslRendered) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        HazyFxTokens.OledCanvasBlack,
                        HazyFxTokens.SecondaryVioletPulse.copy(alpha = 0.08f + 0.14f * meanEnergy),
                        HazyFxTokens.OledCanvasBlack
                    )
                ),
                size = size
            )
        }

        // 2. Reference dB Grid Lines (-12 dB, 0 dB, +12 dB)
        val gridLevelsDb = listOf(-12.0f, 0.0f, 12.0f)
        for (gridDb in gridLevelsDb) {
            val y = (zeroDbY - (gridDb / maxAbsDb) * (height * 0.45f)).coerceIn(0f, height)
            val alpha = if (gridDb == 0.0f) 0.38f else 0.16f
            drawLine(
                color = HazyFxTokens.TextSecondaryMediumEmphasis.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(width, y),
                strokeWidth = if (gridDb == 0.0f) 1.5f else 1.0f
            )
        }

        // 3. 64-Bin Logarithmic FFT Spectrum Analyzer Bars & Peak-Hold Contour
        if (visualizerEnabled && spectrumTelemetry.logBinsDb.isNotEmpty()) {
            val bins = spectrumTelemetry.logBinsDb
            val peaks = spectrumTelemetry.peakHoldBinsDb
            val binCount = bins.size
            val slotWidth = width / binCount.toFloat()
            val barWidth = (slotWidth * 0.68f).coerceAtLeast(1.5f)
            val peakPath = Path()

            for (i in 0 until binCount) {
                val db = bins[i].coerceIn(-90.0f, 0.0f)
                val normHeight = ((db + 90.0f) / 90.0f).coerceIn(0.0f, 1.0f)
                val barHeight = normHeight * (height * 0.88f)
                val xLeft = i * slotWidth + (slotWidth - barWidth) * 0.5f
                val yTop = (height - barHeight).coerceIn(2.0f, height)

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HazyFxTokens.SecondaryVioletPulse.copy(alpha = 0.52f),
                            HazyFxTokens.PrimaryCyanElectric.copy(alpha = 0.12f)
                        ),
                        startY = yTop,
                        endY = height
                    ),
                    topLeft = Offset(xLeft, yTop),
                    size = Size(barWidth, (height - yTop).coerceAtLeast(1.0f))
                )

                val peakDb = peaks.getOrElse(i) { db }.coerceIn(-90.0f, 0.0f)
                val peakNorm = ((peakDb + 90.0f) / 90.0f).coerceIn(0.0f, 1.0f)
                val peakY = (height - peakNorm * (height * 0.88f)).coerceIn(2.0f, height - 2.0f)
                val centerX = i * slotWidth + slotWidth * 0.5f
                if (i == 0) peakPath.moveTo(centerX, peakY) else peakPath.lineTo(centerX, peakY)
            }

            drawPath(
                path = peakPath,
                color = HazyFxTokens.SpectrumPeakMint.copy(alpha = 0.78f),
                style = Stroke(width = 1.75f)
            )
        }

        // 4. Per-Band Compressor/Limiter Gain-Reduction Ceiling Meters (Top Downward Amber Bars)
        if (visualizerEnabled && spectrumTelemetry.bandGainReductionDb.isNotEmpty()) {
            val grBands = spectrumTelemetry.bandGainReductionDb
            val bandSlotWidth = width / grBands.size.toFloat()
            val grBarWidth = (bandSlotWidth * 0.42f).coerceAtLeast(3.0f)

            grBands.forEachIndexed { idx, grDb ->
                if (grDb > 0.05f) {
                    val grHeight = ((grDb.coerceIn(0.0f, 18.0f) / 18.0f) * (height * 0.35f)).coerceAtLeast(2.0f)
                    val xLeft = idx * bandSlotWidth + (bandSlotWidth - grBarWidth) * 0.5f
                    drawRect(
                        color = HazyFxTokens.TertiaryAmberLimiter.copy(alpha = 0.82f),
                        topLeft = Offset(xLeft, 0.0f),
                        size = Size(grBarWidth, grHeight)
                    )
                }
            }
        }

        // 5. Brickwall Limiter Threshold Line (-0.2 dBFS default)
        if (limiterEnabled) {
            val limiterY = (zeroDbY - (limiterThresholdDb / maxAbsDb) * (height * 0.45f))
                .coerceIn(0f, height)
            drawLine(
                color = HazyFxTokens.TertiaryAmberLimiter.copy(alpha = 0.85f),
                start = Offset(0f, limiterY),
                end = Offset(width, limiterY),
                strokeWidth = 2.0f
            )
        }

        // 6. Real-Time 64-Bit RBJ Biquad Frequency Response Curve (#00E5FF)
        if (curvePointsDb.size >= 2) {
            val glowPath = Path()
            val strokePath = Path()
            curvePointsDb.forEachIndexed { idx, db ->
                val x = (idx.toFloat() / (curvePointsDb.size - 1).toFloat()) * width
                val y = (zeroDbY - (db / maxAbsDb) * (height * 0.45f)).coerceIn(2f, height - 2f)
                if (idx == 0) {
                    glowPath.moveTo(x, y)
                    strokePath.moveTo(x, y)
                } else {
                    glowPath.lineTo(x, y)
                    strokePath.lineTo(x, y)
                }
            }
            drawPath(
                path = glowPath,
                color = HazyFxTokens.PrimaryCyanElectric.copy(alpha = 0.26f),
                style = Stroke(width = 10.0f)
            )
            drawPath(
                path = strokePath,
                color = HazyFxTokens.PrimaryCyanElectric,
                style = Stroke(width = 3.8f)
            )
        }
    }
}
