// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Curated AutoEQ & User Google Drive Profile Repository [v1.2.0-r15]
package dsp.hazy.fx.model

object AutoEqPresetRepository {

    private const val SONY_MDR_R10_APO = """
        Preamp: -6.2 dB
        Filter 1: ON LSC Fc 105 Hz Gain 6.1 dB Q 0.70
        Filter 2: ON PK Fc 3306 Hz Gain 6.7 dB Q 1.89
        Filter 3: ON PK Fc 1492 Hz Gain -3.4 dB Q 0.99
        Filter 4: ON PK Fc 163 Hz Gain -1.7 dB Q 1.09
        Filter 5: ON PK Fc 73 Hz Gain 1.6 dB Q 2.85
        Filter 6: ON HSC Fc 10000 Hz Gain -2.9 dB Q 0.70
        Filter 7: ON PK Fc 5492 Hz Gain -2.2 dB Q 5.83
        Filter 8: ON PK Fc 498 Hz Gain 0.6 dB Q 1.58
        Filter 9: ON PK Fc 4511 Hz Gain 1.9 dB Q 6.00
        Filter 10: ON PK Fc 836 Hz Gain -0.5 dB Q 2.46
    """

    private const val HIFIMAN_HE_R9_APO = """
        Preamp: -6.1 dB
        Filter 1: ON LSC Fc 105 Hz Gain 5.9 dB Q 0.70
        Filter 2: ON PK Fc 127 Hz Gain -7.4 dB Q 0.18
        Filter 3: ON PK Fc 1761 Hz Gain 6.8 dB Q 0.80
        Filter 4: ON PK Fc 448 Hz Gain 6.6 dB Q 1.69
        Filter 5: ON PK Fc 57 Hz Gain -3.1 dB Q 0.69
        Filter 6: ON HSC Fc 10000 Hz Gain -3.5 dB Q 0.70
        Filter 7: ON PK Fc 4215 Hz Gain 3.4 dB Q 1.24
        Filter 8: ON PK Fc 3235 Hz Gain -5.0 dB Q 3.16
        Filter 9: ON PK Fc 258 Hz Gain -1.6 dB Q 4.22
        Filter 10: ON PK Fc 205 Hz Gain 1.2 dB Q 3.57
    """

    private const val LIBERTY_5_PRO_APO = """
        Preamp: -4.8 dB
        Filter 1: ON LSC Fc 90 Hz Gain 4.5 dB Q 0.71
        Filter 2: ON PK Fc 160 Hz Gain 2.4 dB Q 1.35
        Filter 3: ON PK Fc 420 Hz Gain -1.8 dB Q 1.20
        Filter 4: ON PK Fc 2850 Hz Gain 3.6 dB Q 1.65
        Filter 5: ON PK Fc 5800 Hz Gain -2.5 dB Q 2.40
        Filter 6: ON HSC Fc 10500 Hz Gain 2.0 dB Q 0.70
    """

    private const val SONY_WH_1000XM5_APO = """
        Preamp: -5.4 dB
        Filter 1: ON LSC Fc 105 Hz Gain -3.2 dB Q 0.70
        Filter 2: ON PK Fc 210 Hz Gain -4.1 dB Q 1.15
        Filter 3: ON PK Fc 1350 Hz Gain 2.8 dB Q 1.40
        Filter 4: ON PK Fc 3400 Hz Gain 4.9 dB Q 1.80
        Filter 5: ON HSC Fc 10000 Hz Gain 1.8 dB Q 0.70
    """

    private const val SENNHEISER_HD650_APO = """
        Preamp: -5.8 dB
        Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
        Filter 2: ON PK Fc 145 Hz Gain -2.1 dB Q 1.10
        Filter 3: ON PK Fc 2150 Hz Gain 1.9 dB Q 1.50
        Filter 4: ON PK Fc 3300 Hz Gain -1.4 dB Q 2.20
        Filter 5: ON HSC Fc 10000 Hz Gain 2.4 dB Q 0.70
    """

    private const val GALAXY_BUDS3_PRO_APO = """
        Preamp: -3.9 dB
        Filter 1: ON LSC Fc 100 Hz Gain 2.2 dB Q 0.70
        Filter 2: ON PK Fc 240 Hz Gain -1.5 dB Q 1.30
        Filter 3: ON PK Fc 3100 Hz Gain 2.6 dB Q 1.70
        Filter 4: ON HSC Fc 9500 Hz Gain -1.8 dB Q 0.70
    """

    private const val SONY_SRS_XE300_APO = """
        Preamp: -4.5 dB
        Filter 1: ON LSC Fc 110 Hz Gain 4.8 dB Q 0.72
        Filter 2: ON PK Fc 220 Hz Gain 2.6 dB Q 1.25
        Filter 3: ON PK Fc 850 Hz Gain -1.6 dB Q 1.40
        Filter 4: ON PK Fc 3200 Hz Gain 2.4 dB Q 1.55
        Filter 5: ON HSC Fc 9800 Hz Gain 3.1 dB Q 0.70
    """

    val curatedPresets: List<EqPreset> by lazy {
        listOf(
            EqPreset(
                name = "Flat Studio Reference",
                preampDb = 0.0f,
                bands = defaultIso10Bands(),
                category = AutoEqCategory.OVER_EAR,
                recommendedRoute = AudioOutputRouteType.USB_DAC,
                sourceCitation = "HazyFX Direct Reference"
            ),
            buildNormalizedPreset(
                name = "Sony MDR-R10 (AutoEQ Drive)",
                rawApo = SONY_MDR_R10_APO,
                category = AutoEqCategory.OVER_EAR,
                route = AudioOutputRouteType.USB_DAC,
                citation = "Google Drive: Sony MDR-R10.txt"
            ),
            buildNormalizedPreset(
                name = "HIFIMAN HE-R9 (AutoEQ Drive)",
                rawApo = HIFIMAN_HE_R9_APO,
                category = AutoEqCategory.OVER_EAR,
                route = AudioOutputRouteType.WIRED_HEADSET,
                citation = "Google Drive: HIFIMAN HE-R9.txt"
            ),
            buildNormalizedPreset(
                name = "Anker Soundcore Liberty 5 Pro",
                rawApo = LIBERTY_5_PRO_APO,
                category = AutoEqCategory.IN_EAR_TWS,
                route = AudioOutputRouteType.BLUETOOTH_A2DP,
                citation = "Google Drive: HazyFxDynamicBassPro.txt"
            ),
            buildNormalizedPreset(
                name = "Sony WH-1000XM5",
                rawApo = SONY_WH_1000XM5_APO,
                category = AutoEqCategory.OVER_EAR,
                route = AudioOutputRouteType.BLUETOOTH_A2DP,
                citation = "AutoEQ Harman Over-Ear 2018"
            ),
            buildNormalizedPreset(
                name = "Sennheiser HD 650 / HD 6XX",
                rawApo = SENNHEISER_HD650_APO,
                category = AutoEqCategory.OVER_EAR,
                route = AudioOutputRouteType.USB_DAC,
                citation = "AutoEQ Oratory1990 Reference"
            ),
            buildNormalizedPreset(
                name = "Samsung Galaxy Buds3 Pro",
                rawApo = GALAXY_BUDS3_PRO_APO,
                category = AutoEqCategory.IN_EAR_TWS,
                route = AudioOutputRouteType.BLE_AUDIO,
                citation = "AutoEQ Harman In-Ear"
            ),
            buildNormalizedPreset(
                name = "Sony SRS-XE300 Dynamic Bass Pro",
                rawApo = SONY_SRS_XE300_APO,
                category = AutoEqCategory.SPEAKER,
                route = AudioOutputRouteType.BUILTIN_SPEAKER,
                citation = "Google Drive: HazyFxDynamicBassPro.txt"
            )
        )
    }

    private fun buildNormalizedPreset(
        name: String,
        rawApo: String,
        category: AutoEqCategory,
        route: AudioOutputRouteType,
        citation: String
    ): EqPreset {
        val parsed = EqualizerApoParser.parse(rawApo.trimIndent(), name)
        return EqPreset(
            name = name,
            preampDb = parsed.preampDb,
            bands = EqualizerApoParser.normalizeToIso10Bands(parsed.bands),
            category = category,
            recommendedRoute = route,
            sourceCitation = citation
        )
    }

    fun searchPresets(
        query: String = "",
        category: AutoEqCategory = AutoEqCategory.ALL
    ): List<EqPreset> {
        val trimmed = query.trim().lowercase()
        return curatedPresets.filter { preset ->
            val categoryMatch = (category == AutoEqCategory.ALL || preset.category == category)
            val queryMatch = trimmed.isEmpty() ||
                preset.name.lowercase().contains(trimmed) ||
                preset.sourceCitation.lowercase().contains(trimmed) ||
                preset.recommendedRoute.displayName.lowercase().contains(trimmed)
            categoryMatch && queryMatch
        }
    }

    fun findByName(name: String): EqPreset? =
        curatedPresets.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
}
