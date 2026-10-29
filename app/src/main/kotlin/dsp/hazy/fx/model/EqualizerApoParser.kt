// [v1.1.0-r9] feat(model): implement EqualizerAPO / AutoEQ parser, exporter, and 10-band ISO normalization
// SPDX-License-Identifier: GPL-3.0-only
// Inspired by Equalizer314 (https://github.com/bearinmindcat/Equalizer314) & AutoEQ

package dsp.hazy.fx.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

object EqualizerApoParser {

    private val preampRegex = Regex(
        pattern = """^\s*Preamp:\s*([+-]?\d+(?:\.\d+)?)\s*dB""",
        option = RegexOption.IGNORE_CASE
    )

    private val filterRegex = Regex(
        pattern = """^\s*Filter\s+\d+:\s*(ON|OFF)\s+(?:PK|PEQ|LS|HS|LSC|HSC)\s+Fc\s+([+-]?\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([+-]?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+([+-]?\d+(?:\.\d+)?))?""",
        option = RegexOption.IGNORE_CASE
    )

    data class ParsedApoProfile(
        val preampDb: Float,
        val bands: List<EqBand>
    )

    fun parse(apoText: String): ParsedApoProfile {
        var preampDb = 0.0f
        val parsedBands = mutableListOf<EqBand>()

        apoText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach

            preampRegex.find(line)?.let { match ->
                preampDb = match.groupValues[1].toFloatOrNull()?.coerceIn(-24.0f, 12.0f) ?: 0.0f
                return@forEach
            }

            filterRegex.find(line)?.let { match ->
                val enabled = match.groupValues[1].equals("ON", ignoreCase = true)
                val fc = match.groupValues[2].toFloatOrNull()?.coerceIn(20.0f, 20000.0f) ?: return@forEach
                val gain = match.groupValues[3].toFloatOrNull()?.coerceIn(-15.0f, 15.0f) ?: 0.0f
                val q = match.groupValues.getOrNull(4)?.toFloatOrNull()?.coerceIn(0.1f, 12.0f) ?: 1.41f

                parsedBands.add(
                    EqBand(
                        index = parsedBands.size,
                        centerFreqHz = fc,
                        gainDb = gain,
                        qFactor = q,
                        enabled = enabled
                    )
                )
            }
        }

        val finalBands = if (parsedBands.isNotEmpty()) {
            parsedBands
        } else {
            EqualizerState.defaultIso10Bands()
        }

        return ParsedApoProfile(
            preampDb = preampDb,
            bands = finalBands
        )
    }

    /**
     * Maps an arbitrary-length AutoEQ / EqualizerAPO filter list onto HazyFX's 10-band ISO octave bank
     * using inverse octave-distance weighting when the input does not already match 10 bands.
     */
    fun normalizeToIso10Bands(sourceBands: List<EqBand>): List<EqBand> {
        if (sourceBands.isEmpty()) return EqualizerState.defaultIso10Bands()
        if (sourceBands.size == EqualizerState.ISO_10_BAND_FREQUENCIES_HZ.size) {
            return sourceBands.mapIndexed { idx, band -> band.copy(index = idx) }
        }

        return EqualizerState.ISO_10_BAND_FREQUENCIES_HZ.mapIndexed { idx, isoFreq ->
            val activeSource = sourceBands.filter { it.enabled }
            if (activeSource.isEmpty()) {
                EqBand(index = idx, centerFreqHz = isoFreq, gainDb = 0.0f, qFactor = 1.41f, enabled = true)
            } else {
                val nearest = activeSource.minByOrNull { candidate ->
                    abs(ln(candidate.centerFreqHz.toDouble() / isoFreq.toDouble()))
                }!!
                val octaveDist = abs(ln(nearest.centerFreqHz.toDouble() / isoFreq.toDouble()) / ln(2.0)).toFloat()
                val weight = (1.0f - (octaveDist * 0.65f)).coerceIn(0.0f, 1.0f)
                EqBand(
                    index = idx,
                    centerFreqHz = isoFreq,
                    gainDb = (nearest.gainDb * weight).coerceIn(-15.0f, 15.0f),
                    qFactor = nearest.qFactor.coerceIn(0.1f, 12.0f),
                    enabled = true
                )
            }
        }
    }

    fun export(preampDb: Float, bands: List<EqBand>): String = buildString {
        appendLine("# HazyFX (dsp.hazy.fx) EqualizerAPO Export")
        appendLine(String.format(Locale.US, "Preamp: %.2f dB", preampDb))
        bands.forEachIndexed { idx, band ->
            val stateToken = if (band.enabled) "ON" else "OFF"
            appendLine(
                String.format(
                    Locale.US,
                    "Filter %d: %s PK Fc %.1f Hz Gain %.2f dB Q %.2f",
                    idx + 1,
                    stateToken,
                    band.centerFreqHz,
                    band.gainDb,
                    band.qFactor
                )
            )
        }
    }
}
