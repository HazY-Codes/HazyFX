// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) WCAG 2.2 AA Pure OLED Black Material 3 Theme [v1.3.0-r19]
package dsp.hazy.fx.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HazyFxTokens {
    val OledCanvasBlack = Color(0xFF000000)
    val SurfaceElevated = Color(0xFF0D1117)
    val SurfaceCardBorder = Color(0xFF1F2937)
    val PrimaryCyanElectric = Color(0xFF00E5FF)
    val SecondaryVioletPulse = Color(0xFFB388FF)
    val TertiaryAmberLimiter = Color(0xFFFFCA28)
    val SpectrumPeakMint = Color(0xFF69F0AE)
    val TextPrimaryHighContrast = Color(0xFFF9FAFB)
    val TextSecondaryMuted = Color(0xFF9CA3AF)
}

private val HazyFxOledColorScheme = darkColorScheme(
    primary = HazyFxTokens.PrimaryCyanElectric,
    secondary = HazyFxTokens.SecondaryVioletPulse,
    tertiary = HazyFxTokens.TertiaryAmberLimiter,
    background = HazyFxTokens.OledCanvasBlack,
    surface = HazyFxTokens.SurfaceElevated,
    onPrimary = HazyFxTokens.OledCanvasBlack,
    onSecondary = HazyFxTokens.OledCanvasBlack,
    onTertiary = HazyFxTokens.OledCanvasBlack,
    onBackground = HazyFxTokens.TextPrimaryHighContrast,
    onSurface = HazyFxTokens.TextPrimaryHighContrast
)

@Composable
fun HazyFxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HazyFxOledColorScheme,
        content = content
    )
}
