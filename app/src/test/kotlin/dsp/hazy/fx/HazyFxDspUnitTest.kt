// [v1.1.0-r9] test(dsp): add JUnit 4 host unit tests for FFT decimation, gain-reduction metering, AGSL energy, RBJ biquad, and EqualizerAPO
// SPDX-License-Identifier: GPL-3.0-only

package dsp.hazy.fx

import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.dsp.Tier1DynamicsProcessingEngine
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.LimiterConfig
import dsp.hazy.fx.ui.AgslSpectrumShader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HazyFxDspUnitTest {

    @Test
    fun preferredFrameDurationMatchesRootlessJamesDspFormula() {
        val durationMs = Tier1DynamicsProcessingEngine.computePreferredFrameDurationMs(
            blockSizeSamples = 1024,
            sampleRateHz = 48000.0f
        )
        assertEquals(21.322916f, durationMs, 1e-4f)
    }

    @Test
    fun flatEqProducesConstantPreampMagnitudeCurve() {
        val flatBands = EqualizerState.defaultIso10Bands()
        val curve = NativeBiquadBridge.computePureKotlinCurve(
            bands = flatBands,
            preampDb = -3.5f,
            sampleRate = 48000.0f,
            numPoints = 64
        )
        assertEquals(64, curve.size)
        curve.forEach { pointDb ->
            assertEquals(-3.5f, pointDb, 1e-3f)
        }
    }

    @Test
    fun peakingEqBoostRaisesCenterFrequencyMagnitude() {
        val bands = EqualizerState.defaultIso10Bands().map { band ->
            if (band.centerFreqHz == 1000.0f) band.copy(gainDb = 6.0f) else band
        }
        val curve = NativeBiquadBridge.computePureKotlinCurve(
            bands = bands,
            preampDb = 0.0f,
            sampleRate = 48000.0f,
            numPoints = 128
        )
        val maxGain = curve.maxOrNull() ?: 0.0f
        assertTrue("Expected peak near +6.0 dB, got $maxGain", maxGain > 5.5f)
    }

    @Test
    fun equalizerApoRoundTripAndNormalizationPreserveBands() {
        val state = EqualizerState(
            preampDb = -4.2f,
            bands = EqualizerState.defaultIso10Bands(
                listOf(4.0f, 3.5f, 1.5f, -0.5f, -1.0f, 0.5f, 2.8f, 3.8f, 2.0f, 0.5f)
            )
        )
        val exported = EqualizerApoParser.export(state.preampDb, state.bands)
        val parsed = EqualizerApoParser.parse(exported)
        assertEquals(-4.2f, parsed.preampDb, 1e-2f)
        assertEquals(10, parsed.bands.size)

        val fiveBandInput = listOf(
            EqBand(0, 60.0f, 5.0f, 1.41f, true),
            EqBand(1, 250.0f, -2.0f, 1.41f, true),
            EqBand(2, 1000.0f, 3.0f, 1.41f, true),
            EqBand(3, 4000.0f, 4.0f, 1.41f, true),
            EqBand(4, 12000.0f, 2.0f, 1.41f, true)
        )
        val normalized = EqualizerApoParser.normalizeToIso10Bands(fiveBandInput)
        assertEquals(10, normalized.size)
        assertEquals(31.5f, normalized.first().centerFreqHz, 1e-2f)
        assertEquals(16000.0f, normalized.last().centerFreqHz, 1e-2f)
    }

    @Test
    fun fftLogBinDecimationAndBallisticsRemainWithinValidBounds() {
        val fftBytes = ByteArray(1024) { idx ->
            if (idx % 2 == 0) 64.toByte() else 32.toByte()
        }
        val logBins = SpectrumTelemetryEngine.decimateFftToLogBins(fftBytes, numBins = 64)
        assertEquals(64, logBins.size)
        logBins.forEach { db ->
            assertTrue("Expected dB in [-90, 0], got $db", db in -90.0f..0.0f)
        }

        val silentBins = FloatArray(64) { -90.0f }
        val smoothedAttack = SpectrumTelemetryEngine.applyBallisticSmoothing(
            previousBinsDb = silentBins,
            currentBinsDb = logBins,
            alphaAttack = 0.65f,
            alphaRelease = 0.18f
        )
        assertTrue(smoothedAttack[32] > -90.0f)

        val peaks = SpectrumTelemetryEngine.updatePeakHoldBins(silentBins, smoothedAttack)
        assertEquals(smoothedAttack[32], peaks[32], 1e-3f)
    }

    @Test
    fun agslSourceDeclaresEveryUniformFromSpecJson() {
        val specFile = java.io.File("src/main/Assets/02_Prompts/agsl_visualizer_shader_uniforms.json")
        assertTrue("Spec JSON not found at ${specFile.absolutePath}", specFile.isFile)
        val block = specFile.readText().substringAfter("\"uniforms\"")
        val entry = Regex("\"(u[A-Za-z]+)\"\\s*:\\s*\"(float2|float|int|half4)(?:\\(|\")")
        val specs = entry.findAll(block).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(10, specs.size)
        specs.forEach { (name, type) ->
            assertTrue(
                "AGSL source missing 'uniform $type $name;'",
                AgslSpectrumShader.AGSL_SOURCE.contains("uniform $type $name;")
            )
        }
    }

    @Test
    fun agslSourceHasNoBannedSleepTokens() {
        assertTrue(!AgslSpectrumShader.AGSL_SOURCE.contains("delay("))
        assertTrue(!AgslSpectrumShader.AGSL_SOURCE.contains("Thread.sleep"))
    }

    @Test
    fun gainReductionAndAgslNormalizedEnergyComputeDeterministically() {
        val hotBins = FloatArray(64) { -2.0f }
        val boostedBands = EqualizerState.defaultIso10Bands(List(10) { 8.0f })
        val grList = SpectrumTelemetryEngine.computePerBandGainReductionDb(
            logBinsDb = hotBins,
            bands = boostedBands,
            preampDb = 3.0f,
            limiter = LimiterConfig(enabled = true, ratio = 10.0f, thresholdDb = -0.2f)
        )
        assertEquals(10, grList.size)
        assertTrue("Expected positive gain reduction when signal exceeds limiter threshold", grList.all { it > 4.0f })

        val energy = AgslSpectrumShader.computeNormalizedSpectrumEnergy(hotBins.toList())
        assertTrue("Expected normalized energy > 0.90 for -2 dBFS bins, got $energy", energy > 0.90f)
    }
}
