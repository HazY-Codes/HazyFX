// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) EqualizerAPO & AutoEQ 6-Topology Parser and 10-Band Normalizer [v1.3.0-r19]
package dsp.hazy.fx.model

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

object EqualizerApoParser {
    private val preampRegex = Regex(
        pattern = "^\\s*Preamp:\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*dB",
        option = RegexOption.IGNORE_CASE
    )
    private val filterRegex = Regex(
        pattern = "^\\s*Filter\\s*(\\d+):\\s*(ON|OFF)\\s+([A-Za-z]+)\\s+Fc\\s+([+-]?\\d+(?:\\.\\d+)?)\\s*Hz(?:\\s+Gain\\s+([+-]?\\d+(?:\\.\\d+)?)\\s*dB)?(?:\\s+Q\\s+([+-]?\\d+(?:\\.\\d+)?))?",
        option = RegexOption.IGNORE_CASE
    )

    fun parse(apoText: String, presetName: String = "Imported APO Profile"): EqPreset {
        var preampDb = 0.0f
        val parsedBands = mutableListOf<EqBand>()

        apoText.lineSequence().forEach { line ->
            val preMatch = preampRegex.find(line)
            if (preMatch != null) {
                preampDb = (preMatch.groupValues[1].toFloatOrNull() ?: 0.0f).coerceIn(-24.0f, 24.0f)
                return@forEach
            }
            val fMatch = filterRegex.find(line)
            if (fMatch != null) {
                val idx = (fMatch.groupValues[1].toIntOrNull() ?: (parsedBands.size + 1)) - 1
                val enabled = fMatch.groupValues[2].equals("ON", ignoreCase = true)
                val topology = BiquadFilterType.fromApoCode(fMatch.groupValues[3])
                val freq = (fMatch.groupValues[4].toFloatOrNull() ?: 1000.0f).coerceIn(10.0f, 24000.0f)
                val gain = (fMatch.groupValues[5].toFloatOrNull() ?: 0.0f).coerceIn(-24.0f, 24.0f)
                val q = (fMatch.groupValues[6].toFloatOrNull() ?: 1.41f).coerceIn(0.1f, 24.0f)
                parsedBands.add(
                    EqBand(
                        index = idx.coerceAtLeast(0),
                        frequencyHz = freq,
                        gainDb = gain,
                        qFactor = q,
                        enabled = enabled,
                        filterType = topology
                    )
                )
            }
        }

        val finalBands = if (parsedBands.isEmpty()) defaultIso10Bands() else parsedBands
        return EqPreset(name = presetName, preampDb = preampDb, bands = finalBands)
    }

    fun normalizeToIso10Bands(sourceBands: List<EqBand>): List<EqBand> {
        if (sourceBands.isEmpty()) return defaultIso10Bands()
        return ISO_10_BAND_FREQUENCIES_HZ.mapIndexed { isoIdx, isoFreq ->
            var weightedGain = 0.0f
            var weightSum = 0.0f
            var closestBand: EqBand? = null
            var minOctaveDist = Float.MAX_VALUE

            for (band in sourceBands) {
                if (!band.enabled) continue
                val octaveDist = abs(ln(max(10.0f, band.frequencyHz) / isoFreq) / ln(2.0f))
                if (octaveDist < minOctaveDist) {
                    minOctaveDist = octaveDist
                    closestBand = band
                }
                if (octaveDist <= 1.0f) {
                    val weight = 1.0f - octaveDist
                    weightedGain += band.gainDb * weight
                    weightSum += weight
                }
            }

            val resolvedGain = if (weightSum > 0.0f) {
                (weightedGain / weightSum).coerceIn(-18.0f, 18.0f)
            } else {
                0.0f
            }
            val pickedTopology = when {
                isoIdx == 0 && sourceBands.any { it.filterType == BiquadFilterType.LOW_SHELF } ->
                    BiquadFilterType.LOW_SHELF
                isoIdx == 9 && sourceBands.any { it.filterType == BiquadFilterType.HIGH_SHELF } ->
                    BiquadFilterType.HIGH_SHELF
                closestBand != null && minOctaveDist <= 0.65f -> closestBand.filterType
                else -> BiquadFilterType.PEAKING
            }
            val pickedQ = closestBand?.qFactor?.coerceIn(0.1f, 24.0f)
                ?: if (pickedTopology == BiquadFilterType.PEAKING) 1.41f else 0.70f

            EqBand(
                index = isoIdx,
                frequencyHz = isoFreq,
                gainDb = resolvedGain,
                qFactor = pickedQ,
                enabled = true,
                filterType = pickedTopology
            )
        }
    }

    fun export(preset: EqPreset): String = buildString {
        appendLine("Preamp: ${"%.1f".format(preset.preampDb)} dB")
        preset.bands.forEachIndexed { idx, band ->
            val state = if (band.enabled) "ON" else "OFF"
            appendLine(
                "Filter ${idx + 1}: $state ${band.filterType.apoCode} Fc ${"%.1f".format(band.frequencyHz)} Hz Gain ${"%.1f".format(band.gainDb)} dB Q ${"%.2f".format(band.qFactor)}"
            )
        }
    }

    fun export(preampDb: Float, bands: List<EqBand>): String =
        export(EqPreset(name = "Exported APO Profile", preampDb = preampDb, bands = bands))
}
