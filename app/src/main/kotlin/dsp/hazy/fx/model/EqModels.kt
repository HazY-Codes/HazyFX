// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Domain Models: 6-Topology RBJ Biquad, 10-Band MBC & Per-Device Routing [v1.1.0-r12]
package dsp.hazy.fx.model

enum class DspProcessingTier(val title: String, val badge: String) {
    TIER_1_DYNAMICS_PROCESSING("Tier 1: AOSP DynamicsProcessing", "UID 10xxx Direct"),
    TIER_2_SHIZUKU_CAPTURE("Tier 2: Shizuku AudioPlaybackCapture", "UID 2000 Shell"),
    TIER_3_ROOT_SOUNDFX("Tier 3: Root AudioFlinger SoundFX", "UID 0 HAL")
}

enum class BiquadFilterType(val id: Int, val apoCode: String, val displayName: String) {
    PEAKING(0, "PK", "Peaking (PK)"),
    LOW_SHELF(1, "LSC", "Low Shelf (LSC)"),
    HIGH_SHELF(2, "HSC", "High Shelf (HSC)"),
    BAND_PASS(3, "BP", "Band Pass (BP)"),
    NOTCH(4, "NO", "Notch (NO)"),
    ALL_PASS(5, "AP", "All Pass (AP)");

    companion object {
        fun fromId(id: Int): BiquadFilterType = entries.firstOrNull { it.id == id } ?: PEAKING
        fun fromApoCode(code: String): BiquadFilterType =
            entries.firstOrNull { it.apoCode.equals(code.trim(), ignoreCase = true) } ?: PEAKING
    }
}

enum class AudioOutputRouteType(val displayName: String, val priority: Int) {
    USB_DAC("USB-C DAC / Interface", 5),
    WIRED_HEADSET("Wired IEM / Headphones", 4),
    BLE_AUDIO("Bluetooth LE Audio", 3),
    BLUETOOTH_A2DP("Bluetooth A2DP Sink", 2),
    BUILTIN_SPEAKER("Built-In Speaker", 1)
}

enum class AutoEqCategory(val label: String) {
    ALL("All"),
    OVER_EAR("Over-Ear"),
    IN_EAR_TWS("In-Ear / TWS"),
    SPEAKER("Portable Speaker")
}

data class EqBand(
    val index: Int,
    val frequencyHz: Float,
    val gainDb: Float = 0.0f,
    val qFactor: Float = 1.41f,
    val enabled: Boolean = true,
    val filterType: BiquadFilterType = BiquadFilterType.PEAKING
)

data class MbcBandConfig(
    val index: Int,
    val cutoffFrequencyHz: Float,
    val enabled: Boolean = true,
    val thresholdDb: Float = -18.0f,
    val ratio: Float = 1.0f,
    val attackTimeMs: Float = 3.0f,
    val releaseTimeMs: Float = 80.0f,
    val kneeWidthDb: Float = 6.0f,
    val noiseGateThresholdDb: Float = -75.0f,
    val expanderRatio: Float = 1.0f,
    val preGainDb: Float = 0.0f,
    val postGainDb: Float = 0.0f
)

data class MbcConfig(
    val enabled: Boolean = true,
    val unityBypass: Boolean = true,
    val presetName: String = "Unity Direct Bypass",
    val bands: List<MbcBandConfig> = defaultMbcBands()
) {
    companion object {
        fun defaultMbcBands(unity: Boolean = true): List<MbcBandConfig> =
            ISO_10_BAND_FREQUENCIES_HZ.mapIndexed { idx, freq ->
                MbcBandConfig(
                    index = idx,
                    cutoffFrequencyHz = freq,
                    thresholdDb = if (unity) -12.0f else -20.0f,
                    ratio = if (unity) 1.0f else 2.5f,
                    attackTimeMs = 3.0f,
                    releaseTimeMs = 80.0f,
                    kneeWidthDb = 6.0f,
                    noiseGateThresholdDb = -75.0f,
                    expanderRatio = 1.0f,
                    preGainDb = 0.0f,
                    postGainDb = 0.0f
                )
            }
    }
}

data class LimiterConfig(
    val enabled: Boolean = true,
    val attackTimeMs: Float = 1.0f,
    val releaseTimeMs: Float = 60.0f,
    val ratio: Float = 10.0f,
    val thresholdDb: Float = -0.2f,
    val postGainDb: Float = 0.0f
)

data class EqPreset(
    val name: String,
    val preampDb: Float,
    val bands: List<EqBand>,
    val category: AutoEqCategory = AutoEqCategory.OVER_EAR,
    val recommendedRoute: AudioOutputRouteType = AudioOutputRouteType.WIRED_HEADSET,
    val sourceCitation: String = "HazyFX Built-In"
)

data class EqualizerState(
    val semanticVersion: String = "v1.1.0-r12",
    val activeTier: DspProcessingTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
    val masterEnabled: Boolean = true,
    val preampDb: Float = 0.0f,
    val bands: List<EqBand> = defaultIso10Bands(),
    val mbcConfig: MbcConfig = MbcConfig(),
    val limiter: LimiterConfig = LimiterConfig(),
    val activePresetName: String = "Flat Studio Reference",
    val activeOutputRoute: AudioOutputRouteType = AudioOutputRouteType.BUILTIN_SPEAKER,
    val activeOutputDeviceName: String = "Built-In Stereo Speaker",
    val autoRouteEnabled: Boolean = true,
    val routePresetBindings: Map<AudioOutputRouteType, String> = defaultRouteBindings(),
    val autoEqSearchQuery: String = "",
    val selectedAutoEqCategory: AutoEqCategory = AutoEqCategory.ALL,
    val frequencyResponseCurveDb: List<Float> = List(128) { 0.0f },
    val fftSpectrumBinsDb: List<Float> = List(64) { -90.0f },
    val fftPeakHoldBinsDb: List<Float> = List(64) { -90.0f },
    val bandGainReductionDb: List<Float> = List(10) { 0.0f },
    val masterLimiterReductionDb: Float = 0.0f,
    val activeSessionIds: Set<Int> = emptySet()
)

val ISO_10_BAND_FREQUENCIES_HZ: List<Float> = listOf(
    31.25f, 62.5f, 125.0f, 250.0f, 500.0f,
    1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
)

fun defaultIso10Bands(): List<EqBand> =
    ISO_10_BAND_FREQUENCIES_HZ.mapIndexed { idx, freq ->
        val defaultTopology = when (idx) {
            0 -> BiquadFilterType.LOW_SHELF
            9 -> BiquadFilterType.HIGH_SHELF
            else -> BiquadFilterType.PEAKING
        }
        EqBand(
            index = idx,
            frequencyHz = freq,
            gainDb = 0.0f,
            qFactor = if (defaultTopology == BiquadFilterType.PEAKING) 1.41f else 0.70f,
            enabled = true,
            filterType = defaultTopology
        )
    }

fun defaultRouteBindings(): Map<AudioOutputRouteType, String> = mapOf(
    AudioOutputRouteType.USB_DAC to "Sony MDR-R10 (AutoEQ Drive)",
    AudioOutputRouteType.WIRED_HEADSET to "HIFIMAN HE-R9 (AutoEQ Drive)",
    AudioOutputRouteType.BLE_AUDIO to "Samsung Galaxy Buds3 Pro",
    AudioOutputRouteType.BLUETOOTH_A2DP to "Anker Soundcore Liberty 5 Pro",
    AudioOutputRouteType.BUILTIN_SPEAKER to "Sony SRS-XE300 Dynamic Bass Pro"
)
