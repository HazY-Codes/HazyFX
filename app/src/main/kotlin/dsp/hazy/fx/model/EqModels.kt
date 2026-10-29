// [v1.1.0-r9] feat(model): add SpectrumTelemetryState, VisualizerCaptureMode, and live semanticVersion to EqModels
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx.model

enum class DspProcessingTier(
    val id: String,
    val title: String,
    val subtitle: String,
    val requiresShizuku: Boolean,
    val requiresRoot: Boolean
) {
    TIER_1_DYNAMICS_PROCESSING(
        id = "tier_1_dynamics_processing",
        title = "Tier 1: Standard Rootless (DynamicsProcessing)",
        subtitle = "Zero-root AOSP session hook (<2ms latency, universal streaming support)",
        requiresShizuku = false,
        requiresRoot = false
    ),
    TIER_2_SHIZUKU_CAPTURE(
        id = "tier_2_shizuku_capture",
        title = "Tier 2: Shizuku Rootless (AudioPlaybackCapture)",
        subtitle = "UID 2000 internal playback capture for full C++ convolver & crossfeed",
        requiresShizuku = true,
        requiresRoot = false
    ),
    TIER_3_ROOT_SOUNDFX(
        id = "tier_3_root_soundfx",
        title = "Tier 3: Root AudioFlinger (Native SoundFX)",
        subtitle = "UID 0 global /vendor/lib64/soundfx HAL hook (ViPER4Android/JamesDSP style)",
        requiresShizuku = false,
        requiresRoot = true
    )
}

enum class VisualizerCaptureMode(val label: String) {
    LIVE_SESSION_VISUALIZER("Live Session FFT (1024-pt Visualizer)"),
    ANALYTICAL_ENVELOPE_FALLBACK("Analytical Reference Spectrum (Idle/Preview)"),
    PERMISSION_REQUIRED_FALLBACK("Analytical Spectrum (RECORD_AUDIO Optional)")
}

data class SpectrumTelemetryState(
    val captureMode: VisualizerCaptureMode = VisualizerCaptureMode.ANALYTICAL_ENVELOPE_FALLBACK,
    val attachedSessionId: Int = -1,
    val logBinsDb: List<Float> = List(64) { -90.0f },
    val peakHoldBinsDb: List<Float> = List(64) { -90.0f },
    val bandGainReductionDb: List<Float> = List(10) { 0.0f },
    val masterGainReductionDb: Float = 0.0f
)

data class EqBand(
    val index: Int,
    val centerFreqHz: Float,
    val gainDb: Float = 0.0f,
    val qFactor: Float = 1.41f,
    val enabled: Boolean = true
)

data class LimiterConfig(
    val enabled: Boolean = true,
    val linkGroup: Int = 0,
    val attackTimeMs: Float = 1.0f,
    val releaseTimeMs: Float = 60.0f,
    val ratio: Float = 10.0f,
    val thresholdDb: Float = -0.2f,
    val postGainDb: Float = 0.0f
)

data class EqPreset(
    val id: String,
    val name: String,
    val preampDb: Float,
    val bandGainsDb: List<Float>
)

data class EqualizerState(
    val semanticVersion: String = "v1.1.0-r9",
    val masterEnabled: Boolean = true,
    val visualizerEnabled: Boolean = true,
    val activeTier: DspProcessingTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
    val preampDb: Float = 0.0f,
    val bands: List<EqBand> = defaultIso10Bands(),
    val limiter: LimiterConfig = LimiterConfig(),
    val activePresetName: String = "Flat Studio Reference",
    val activeSessions: Set<Int> = emptySet(),
    val lastActivePackage: String = "System Media Output",
    val blockSizeSamples: Int = 1024,
    val sampleRateHz: Float = 48000.0f
) {
    companion object {
        val ISO_10_BAND_FREQUENCIES_HZ: List<Float> = listOf(
            31.5f, 63.0f, 125.0f, 250.0f, 500.0f,
            1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
        )

        fun defaultIso10Bands(gains: List<Float> = List(10) { 0.0f }): List<EqBand> =
            ISO_10_BAND_FREQUENCIES_HZ.mapIndexed { idx, freq ->
                EqBand(
                    index = idx,
                    centerFreqHz = freq,
                    gainDb = gains.getOrElse(idx) { 0.0f },
                    qFactor = 1.41f,
                    enabled = true
                )
            }

        val BUILTIN_PRESETS: List<EqPreset> = listOf(
            EqPreset(
                id = "flat",
                name = "Flat Studio Reference",
                preampDb = 0.0f,
                bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            ),
            EqPreset(
                id = "harman_in_ear",
                name = "Harman Target Contour",
                preampDb = -4.2f,
                bandGainsDb = listOf(4.0f, 3.5f, 1.5f, -0.5f, -1.0f, 0.5f, 2.8f, 3.8f, 2.0f, 0.5f)
            ),
            EqPreset(
                id = "viper_bass_clarity",
                name = "ViPER Bass & Clarity",
                preampDb = -5.0f,
                bandGainsDb = listOf(5.0f, 4.5f, 2.0f, 0.0f, -0.5f, 0.5f, 2.0f, 3.5f, 4.5f, 4.0f)
            ),
            EqPreset(
                id = "warm_vinyl",
                name = "Warm Tube & Sub",
                preampDb = -3.0f,
                bandGainsDb = listOf(2.5f, 3.0f, 2.0f, 1.0f, 0.5f, 0.0f, -1.0f, -1.5f, -2.0f, -2.5f)
            ),
            EqPreset(
                id = "vocal_presence",
                name = "Vocal & Dialogue Focus",
                preampDb = -3.2f,
                bandGainsDb = listOf(-3.0f, -2.0f, -1.0f, 1.5f, 3.0f, 3.5f, 2.5f, 1.0f, -1.0f, -2.0f)
            )
        )
    }
}
