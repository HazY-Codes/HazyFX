// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Domain Models: 6-Topology RBJ Biquad, 10-Band MBC, Routing, BS2B/Convolver, Dynamic Bass, Clarity & SoundFX HAL [v1.3.0-r19]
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

typealias EqualizerFilterType = BiquadFilterType

enum class Bs2bCrossfeedProfile(val id: Int, val label: String, val cutFreqHz: Float, val feedLevelDb: Float) {
    DEFAULT_700HZ_4_5DB(0, "Default (700 Hz / 4.5 dB)", 700.0f, 4.5f),
    CHU_MOY_700HZ_6_0DB(1, "Chu Moy (700 Hz / 6.0 dB)", 700.0f, 6.0f),
    JAN_MEIER_650HZ_9_5DB(2, "Jan Meier (650 Hz / 9.5 dB)", 650.0f, 9.5f);

    companion object {
        fun fromId(id: Int): Bs2bCrossfeedProfile = entries.firstOrNull { it.id == id } ?: DEFAULT_700HZ_4_5DB
    }
}

enum class ConvolverIrPreset(val label: String, val taps: List<Float>) {
    STUDIO_NEARFIELD_FLAT("Studio Nearfield Reference (.irs)", listOf(1.0f, 0.08f, -0.03f, 0.015f, 0.0f, 0.0f, 0.0f, 0.0f)),
    BINAURAL_CONCERT_HALL("Binaural Concert Hall (.wav)", listOf(0.82f, 0.24f, 0.14f, -0.08f, 0.06f, 0.04f, -0.02f, 0.01f)),
    WARM_TUBE_STAGE("Warm Harmonic Tube Stage (.irs)", listOf(0.92f, 0.18f, -0.06f, 0.03f, -0.01f, 0.0f, 0.0f, 0.0f)),
    CUSTOM_WAV_IRS("User Loaded Impulse (.wav / .irs)", listOf(1.0f, 0.12f, 0.05f, -0.02f, 0.01f, 0.0f, 0.0f, 0.0f))
}

enum class DynamicBassMode(val id: Int, val label: String) {
    NATURAL_BASS(0, "Natural Bass (Linkwitz-Riley 4th-Order)"),
    PURE_BASS_PLUS(1, "Pure Bass+ (All-Pass Phase Aligned)"),
    SUBWOOFER_SYNTH(2, "Subwoofer Synth (f0/2 Sub-Harmonic)");

    companion object {
        fun fromId(id: Int): DynamicBassMode = entries.firstOrNull { it.id == id } ?: NATURAL_BASS
    }
}

enum class ClarityExciterMode(val id: Int, val label: String) {
    NATURAL_CLARITY(0, "Natural Clarity (>3.2 kHz Air)"),
    OZONE_PLUS(1, "Ozone+ (Warm Tube Harmonics)"),
    XHIFI_TRANSIENT(2, "XHiFi (Transient Micro-Detail)");

    companion object {
        fun fromId(id: Int): ClarityExciterMode = entries.firstOrNull { it.id == id } ?: NATURAL_CLARITY
    }
}

data class ViperPsychoacousticConfig(
    val dynamicBassEnabled: Boolean = true,
    val dynamicBassMode: DynamicBassMode = DynamicBassMode.NATURAL_BASS,
    val dynamicBassCutoffHz: Float = 65.0f,
    val dynamicBassGainDb: Float = 6.0f,
    val clarityEnabled: Boolean = true,
    val clarityMode: ClarityExciterMode = ClarityExciterMode.NATURAL_CLARITY,
    val clarityGainDb: Float = 4.5f
)

data class Tier2DspConfig(
    val bs2bEnabled: Boolean = true,
    val bs2bProfile: Bs2bCrossfeedProfile = Bs2bCrossfeedProfile.DEFAULT_700HZ_4_5DB,
    val convolverEnabled: Boolean = true,
    val convolverIrPreset: ConvolverIrPreset = ConvolverIrPreset.STUDIO_NEARFIELD_FLAT,
    val convolverWetMix: Float = 0.35f,
    val shizukuProjectMediaGranted: Boolean = false,
    val blockSizeFrames: Int = 1024
)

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

typealias EqualizerBand = EqBand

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
    val semanticVersion: String = "v1.3.0-r19",
    val activeTier: DspProcessingTier = DspProcessingTier.TIER_1_DYNAMICS_PROCESSING,
    val masterEnabled: Boolean = true,
    val preampDb: Float = 0.0f,
    val bands: List<EqBand> = defaultIso10Bands(),
    val mbcConfig: MbcConfig = MbcConfig(),
    val tier2Config: Tier2DspConfig = Tier2DspConfig(),
    val psychoacousticConfig: ViperPsychoacousticConfig = ViperPsychoacousticConfig(),
    val soundFxHalUuid: String = "e7a13140-5b82-4c2b-9f33-163874900314",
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
) {
    companion object {
        val ISO_10_BAND_FREQUENCIES_HZ: List<Float>
            get() = dsp.hazy.fx.model.ISO_10_BAND_FREQUENCIES_HZ

        fun defaultIso10Bands(): List<EqBand> =
            dsp.hazy.fx.model.defaultIso10Bands()
    }
}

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
