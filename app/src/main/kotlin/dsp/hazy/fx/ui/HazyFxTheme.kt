// [v1.1.0-r9] feat(ui): add SpectrumPeakMint token to WCAG 2.2 AA OLED Material 3 Expressive theme
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HazyFxTokens {
    val OledCanvasBlack = Color(0xFF000000)
    val ElevatedCardSurface = Color(0xFF10131A)
    val PrimaryCyanElectric = Color(0xFF00E5FF)
    val SecondaryVioletPulse = Color(0xFFB388FF)
    val TertiaryAmberLimiter = Color(0xFFFFCA28)
    val SpectrumPeakMint = Color(0xFF69F0AE)
    val ErrorClipAlert = Color(0xFFFF5252)
    val TextPrimaryHighEmphasis = Color(0xFFF5F7FA)
    val TextSecondaryMediumEmphasis = Color(0xFF9AA5B1)
}

private val HazyFxOledColorScheme = darkColorScheme(
    primary = HazyFxTokens.PrimaryCyanElectric,
    secondary = HazyFxTokens.SecondaryVioletPulse,
    tertiary = HazyFxTokens.TertiaryAmberLimiter,
    background = HazyFxTokens.OledCanvasBlack,
    surface = HazyFxTokens.ElevatedCardSurface,
    error = HazyFxTokens.ErrorClipAlert,
    onPrimary = Color(0xFF001F24),
    onSecondary = Color(0xFF1F0047),
    onTertiary = Color(0xFF261900),
    onBackground = HazyFxTokens.TextPrimaryHighEmphasis,
    onSurface = HazyFxTokens.TextPrimaryHighEmphasis,
    onSurfaceVariant = HazyFxTokens.TextSecondaryMediumEmphasis
)

@Composable
fun HazyFxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HazyFxOledColorScheme,
        content = content
    )
}
