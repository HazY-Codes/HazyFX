// [v1.3.0-r19] test(dsp): comprehensive JUnit 4 host unit tests for HazyFX 6-Topology RBJ, MBC, AutoEQ, Routing, BS2B, Convolver, Dynamic Bass, Clarity & Tier 3 SoundFX HAL
// SPDX-License-Identifier: GPL-3.0-only
package dsp.hazy.fx

import android.media.AudioDeviceInfo
import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.dsp.Tier1DynamicsProcessingEngine
import dsp.hazy.fx.dsp.Tier2ShizukuCaptureEngine
import dsp.hazy.fx.dsp.Tier3RootSoundFxEngine
import dsp.hazy.fx.model.AudioOutputRouteType
import dsp.hazy.fx.model.AutoEqCategory
import dsp.hazy.fx.model.AutoEqPresetRepository
import dsp.hazy.fx.model.BiquadFilterType
import dsp.hazy.fx.model.Bs2bCrossfeedProfile
import dsp.hazy.fx.model.ClarityExciterMode
import dsp.hazy.fx.model.ConvolverIrPreset
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.DynamicBassMode
import dsp.hazy.fx.model.EqBand
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerBand
import dsp.hazy.fx.model.EqualizerFilterType
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.ISO_10_BAND_FREQUENCIES_HZ
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.Tier2DspConfig
import dsp.hazy.fx.model.defaultIso10Bands
import dsp.hazy.fx.service.AudioOutputDeviceRouter
import dsp.hazy.fx.service.ResolvedOutputRoute
import dsp.hazy.fx.ui.AgslSpectrumShader
import dsp.hazy.fx.ui.HazyFxTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HazyFxDspUnitTest {

    @Test
    fun iso10BandCentersMatchStandardOctaves() {
        val freqs = ISO_10_BAND_FREQUENCIES_HZ
        assertEquals(10, freqs.size)
        assertEquals(31.25f, freqs.first(), 0.01f)
        assertEquals(16000.0f, freqs.last(), 0.01f)
        assertEquals(freqs, EqualizerState.ISO_10_BAND_FREQUENCIES_HZ)
    }

    @Test
    fun preferredFrameDurationMatches1024SamplesAt48kHz() {
        val engine = Tier1DynamicsProcessingEngine(sampleRateHz = 48000, blockSizeSamples = 1024)
        val durationMs = engine.computePreferredFrameDurationMs()
        assertEquals(21.322916f, durationMs, 0.001f)
        assertEquals(
            durationMs,
            Tier1DynamicsProcessingEngine.computePreferredFrameDurationMs(
                blockSizeSamples = 1024,
                sampleRateHz = 48000.0f
            ),
            0.001f
        )
    }

    @Test
    fun allSixRbjBiquadTopologiesProduceDeterministicMagnitudeResponses() {
        val pkDb = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.PEAKING, 1000.0, 6.0, 1.41, 1000.0, 48000.0
        )
        assertEquals(6.0, pkDb, 0.05)

        val lscLow = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.LOW_SHELF, 105.0, 6.0, 0.70, 25.0, 48000.0
        )
        assertTrue(lscLow > 5.0)

        val hscHigh = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.HIGH_SHELF, 10000.0, -3.5, 0.70, 18000.0, 48000.0
        )
        assertTrue(hscHigh < -2.5)

        val bpCenter = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.BAND_PASS, 1000.0, 0.0, 2.0, 1000.0, 48000.0
        )
        assertEquals(0.0, bpCenter, 0.05)

        val notchCenter = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.NOTCH, 1000.0, 0.0, 4.0, 1000.0, 48000.0
        )
        assertTrue(notchCenter < -40.0)

        val allPassMag = NativeBiquadBridge.evaluateRbjBiquadDb(
            BiquadFilterType.ALL_PASS, 1000.0, 6.0, 1.41, 450.0, 48000.0
        )
        assertEquals(0.0, allPassMag, 0.01)
    }

    @Test
    fun softKneeMbcGainReductionMatchesAnalyticalTransferCurve() {
        val telemetry = SpectrumTelemetryEngine()
        val band = MbcBandConfig(
            index = 0,
            cutoffFrequencyHz = 62.5f,
            enabled = true,
            thresholdDb = -20.0f,
            ratio = 3.2f,
            kneeWidthDb = 6.0f
        )
        val grDb = telemetry.computeSoftKneeGainReductionDb(-8.0f, band)
        assertEquals(8.25f, grDb, 0.05f)
    }

    @Test
    fun equalizerApoParserRoundTripAndIso10Normalization() {
        val sampleApo = """
            Preamp: -4.2 dB
            Filter 1: ON PK Fc 31.25 Hz Gain 4.0 dB Q 1.41
            Filter 2: ON PK Fc 1000.0 Hz Gain -2.5 dB Q 2.00
        """.trimIndent()

        val parsed = EqualizerApoParser.parse(sampleApo)
        assertEquals(-4.2f, parsed.preampDb, 0.01f)
        assertEquals(2, parsed.bands.size)

        val normalized = EqualizerApoParser.normalizeToIso10Bands(parsed.bands)
        assertEquals(10, normalized.size)
        assertEquals(4.0f, normalized[0].gainDb, 0.01f)

        val exported = EqualizerApoParser.export(parsed.preampDb, normalized)
        assertTrue(exported.contains("Preamp: -4.2 dB"))
        assertTrue(exported.contains("Filter 1: ON PK Fc 31.3 Hz Gain 4.0 dB Q 1.41"))
    }

    @Test
    fun autoEqRepositorySearchAndIso10NormalizationPreserveShelfTopologies() {
        val mdrResults = AutoEqPresetRepository.searchPresets("MDR-R10", AutoEqCategory.OVER_EAR)
        assertEquals(1, mdrResults.size)
        val mdr = mdrResults.first()
        assertEquals(-6.2f, mdr.preampDb, 0.01f)
        assertEquals(10, mdr.bands.size)
        assertEquals(BiquadFilterType.LOW_SHELF, mdr.bands.first().filterType)
        assertEquals(BiquadFilterType.HIGH_SHELF, mdr.bands.last().filterType)

        val exported = EqualizerApoParser.export(mdr)
        val reparsed = EqualizerApoParser.parse(exported, mdr.name)
        assertEquals(mdr.preampDb, reparsed.preampDb, 0.05f)
    }

    @Test
    fun pureKotlinBiquadResponseCurveMatchesExpectedGain() {
        val flatBands = defaultIso10Bands()
        val flatCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = flatBands,
            preampDb = -3.0f,
            sampleRate = 48000.0f,
            numPoints = 64
        )
        assertEquals(64, flatCurve.size)
        assertTrue(flatCurve.all { abs(it - (-3.0f)) < 0.01f })
        assertTrue(NativeBiquadBridge.getEngineVersion().startsWith("v1."))
    }

    @Test
    fun peakingBiquadAndShelfFiltersCalculateExpectedCurveGains() {
        val singlePeaking = listOf(
            EqualizerBand(
                index = 0,
                frequencyHz = 1000.0f,
                gainDb = 6.0f,
                qFactor = 1.414f,
                filterType = EqualizerFilterType.PEAKING,
                enabled = true
            )
        )
        val pkCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = singlePeaking,
            preampDb = 0.0f,
            sampleRate = 48000.0f,
            numPoints = 128
        )
        assertEquals(6.0f, pkCurve.maxOrNull() ?: 0f, 0.25f)

        val lowShelf = listOf(
            EqBand(
                index = 0,
                frequencyHz = 100.0f,
                gainDb = 5.0f,
                qFactor = 0.707f,
                filterType = BiquadFilterType.LOW_SHELF,
                enabled = true
            )
        )
        val lscCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = lowShelf,
            preampDb = 0.0f,
            sampleRate = 48000.0f,
            numPoints = 64
        )
        assertTrue(lscCurve.first() > 4.5f)
        assertTrue(lscCurve.last() < 0.5f)

        val highShelf = listOf(
            EqBand(
                index = 0,
                frequencyHz = 8000.0f,
                gainDb = -6.0f,
                qFactor = 0.707f,
                filterType = BiquadFilterType.HIGH_SHELF,
                enabled = true
            )
        )
        val hscCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = highShelf,
            preampDb = 0.0f,
            sampleRate = 48000.0f,
            numPoints = 64
        )
        assertTrue(hscCurve.first() > -0.5f)
        assertTrue(hscCurve.last() < -5.0f)
    }

    @Test
    fun disabledBandsAndMultiBandCascadingMaintainStability() {
        val disabledBands = listOf(
            EqBand(
                index = 0,
                frequencyHz = 500.0f,
                gainDb = 12.0f,
                qFactor = 2.0f,
                filterType = BiquadFilterType.PEAKING,
                enabled = false
            )
        )
        val flatCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = disabledBands,
            preampDb = 0.0f,
            sampleRate = 48000.0f,
            numPoints = 32
        )
        assertTrue(flatCurve.all { abs(it) < 0.01f })

        val cascadedBands = (0 until 10).map { i ->
            EqBand(
                index = i,
                frequencyHz = ISO_10_BAND_FREQUENCIES_HZ[i],
                gainDb = if (i % 2 == 0) 3.0f else -3.0f,
                qFactor = 1.414f,
                filterType = BiquadFilterType.PEAKING,
                enabled = true
            )
        }
        val cascadeCurve = NativeBiquadBridge.computeFrequencyResponseCurveDb(
            bands = cascadedBands,
            preampDb = -1.0f,
            sampleRate = 48000.0f,
            numPoints = 128
        )
        assertTrue(cascadeCurve.none { it.isNaN() || it.isInfinite() })
    }

    @Test
    fun audioOutputDeviceRouterPrioritizesExternalSinksAndRecallsRouteProfile() {
        assertEquals(
            AudioOutputRouteType.USB_DAC,
            AudioOutputDeviceRouter.classifyDeviceType(AudioDeviceInfo.TYPE_USB_HEADSET)
        )
        val candidates = listOf(
            ResolvedOutputRoute(AudioOutputRouteType.BUILTIN_SPEAKER, "Speaker"),
            ResolvedOutputRoute(AudioOutputRouteType.BLUETOOTH_A2DP, "Liberty 5 Pro"),
            ResolvedOutputRoute(AudioOutputRouteType.USB_DAC, "FiiO KA17")
        )
        val best = AudioOutputDeviceRouter.selectHighestPriorityRoute(candidates)
        assertEquals(AudioOutputRouteType.USB_DAC, best.routeType)
        assertEquals("FiiO KA17", best.deviceName)
    }

    @Test
    fun oledTokensAndAgslShaderAreSelfContainedWithoutExternalAgentFiles() {
        assertEquals(0xFF000000UL, HazyFxTokens.OledCanvasBlack.value shr 32)
        assertTrue(AgslSpectrumShader.AGSL_SOURCE.contains("half4 main(float2 fragCoord)"))
        assertEquals(10, defaultIso10Bands().size)
    }

    @Test
    fun bs2bStereoCrossfeedInjectsOppositeChannelLowFrequencyFeed() {
        val frames = 64
        val hardLeftStereo = FloatArray(frames * 2) { idx -> if (idx % 2 == 0) 0.5f else 0.0f }
        val processed = NativeBiquadBridge.processBs2bCrossfeedStereo(
            interleavedStereoPcm = hardLeftStereo,
            profile = Bs2bCrossfeedProfile.CHU_MOY_700HZ_6_0DB,
            sampleRate = 48000.0f
        )
        assertEquals(hardLeftStereo.size, processed.size)
        val rightTailEnergy = (frames / 2 until frames).sumOf { f -> abs(processed[2 * f + 1].toDouble()) }
        assertTrue("Expected non-zero right-channel crossfeed from hard-left input", rightTailEnergy > 0.05)
    }

    @Test
    fun partitionedConvolverAppliesImpulseResponseWithWetDryMix() {
        val impulse = FloatArray(16) { idx -> if (idx == 0) 1.0f else 0.0f }
        val ir = ConvolverIrPreset.BINAURAL_CONCERT_HALL.taps.toFloatArray()
        val convolved = NativeBiquadBridge.convolvePartitionedBlock(
            monoPcmBlock = impulse,
            impulseResponse = ir,
            wetMix = 0.5f
        )
        assertEquals(16, convolved.size)
        assertTrue(convolved[0] > 0.8f)
        assertTrue(abs(convolved[1]) > 0.05f)
    }

    @Test
    fun tier2ShizukuCaptureEngineFallsBackDeterministicallyAndProcessesStereoBlocks() {
        val tier1 = Tier1DynamicsProcessingEngine(sampleRateHz = 48000, blockSizeSamples = 1024)
        val tier2Unavailable = Tier2ShizukuCaptureEngine(tier1Fallback = tier1, shizukuBinderProbe = { false })
        val fallbackTelemetry = tier2Unavailable.applyState(EqualizerState())
        assertTrue(fallbackTelemetry.fallbackTriggered)
        assertEquals(DspProcessingTier.TIER_1_DYNAMICS_PROCESSING, fallbackTelemetry.activeTier)

        val tier2Ready = Tier2ShizukuCaptureEngine(tier1Fallback = tier1, shizukuBinderProbe = { true })
        val readyTelemetry = tier2Ready.applyState(EqualizerState())
        assertFalse(readyTelemetry.fallbackTriggered)
        assertEquals(DspProcessingTier.TIER_2_SHIZUKU_CAPTURE, readyTelemetry.activeTier)
        assertEquals(2, tier2Ready.buildShizukuProvisioningCommands().size)

        val testStereo = FloatArray(32) { idx -> if (idx % 2 == 0) 0.4f else -0.2f }
        val outStereo = tier2Ready.processCapturedStereoPcmBlock(testStereo, Tier2DspConfig())
        assertEquals(32, outStereo.size)
    }

    @Test
    fun dynamicBassDrySignalReturnsIdenticalEnergy() {
        val sampleRate = 48000
        val buffer = FloatArray(1024) { i ->
            sin(2.0 * PI * 80.0 * i / sampleRate).toFloat()
        }
        val processed = NativeBiquadBridge.processDynamicBass(
            samples = buffer,
            sampleRate = sampleRate,
            mode = 0,
            gainDb = 0.0f
        )
        var diff = 0f
        for (i in buffer.indices) {
            diff += abs(buffer[i] - processed[i])
        }
        assertEquals(0f, diff, 0.001f)
    }

    @Test
    fun threeModeDynamicBassReinforcesSubHarmonicEnergyAcrossAllModes() {
        val frames = 128
        val subSineStereo = FloatArray(frames * 2) { idx ->
            val frame = idx / 2
            (0.35 * sin(2.0 * PI * 55.0 * frame / 48000.0)).toFloat()
        }
        val inEnergy = subSineStereo.sumOf { abs(it.toDouble()) }
        for (mode in DynamicBassMode.entries) {
            val boosted = NativeBiquadBridge.processDynamicBassStereo(
                interleavedStereoPcm = subSineStereo,
                mode = mode,
                cutoffHz = 70.0f,
                gainDb = 8.0f,
                sampleRate = 48000.0f
            )
            val outEnergy = boosted.sumOf { abs(it.toDouble()) }
            assertTrue("Expected mode $mode to increase low-frequency energy", outEnergy > inEnergy)
        }

        val sampleRate = 48000
        val numSamples = 2048
        val fundamentalFreq = 90.0
        val steadyInput = FloatArray(numSamples) { i ->
            (0.35 * sin(2.0 * PI * fundamentalFreq * (i / 2) / sampleRate)).toFloat()
        }
        val dryLowRms = computeRms(steadyInput, skipWarmup = 256)
        for (mode in 0..2) {
            val output = NativeBiquadBridge.processDynamicBass(
                samples = steadyInput,
                sampleRate = sampleRate,
                mode = mode,
                gainDb = 6.0f
            )
            val procLowRms = computeRms(output, skipWarmup = 256)
            assertTrue(
                "Mode $mode failed to reinforce low-end sub energy (dry: $dryLowRms, proc: $procLowRms)",
                procLowRms > dryLowRms * 1.05f
            )
        }
    }

    @Test
    fun psychoacousticClarityExciterEnhancesHighFrequencyTransients() {
        val frames = 128
        val highSineStereo = FloatArray(frames * 2) { idx ->
            val frame = idx / 2
            (0.25 * sin(2.0 * PI * 6000.0 * frame / 48000.0)).toFloat()
        }
        val inEnergy = highSineStereo.sumOf { abs(it.toDouble()) }
        for (mode in ClarityExciterMode.entries) {
            val excited = NativeBiquadBridge.processClarityExciterStereo(
                interleavedStereoPcm = highSineStereo,
                mode = mode,
                gainDb = 6.0f,
                sampleRate = 48000.0f
            )
            val outEnergy = excited.sumOf { abs(it.toDouble()) }
            assertTrue("Expected Clarity mode $mode to reinforce >3.2 kHz harmonic energy", outEnergy > inEnergy)
        }
    }

    @Test
    fun tier3RootSoundFxEngineCascadesDeterministicallyTier3ToTier2ToTier1() {
        assertEquals("e7a13140-5b82-4c2b-9f33-163874900314", NativeBiquadBridge.getSoundFxHalUuid())
        val tier1 = Tier1DynamicsProcessingEngine(sampleRateHz = 48000, blockSizeSamples = 1024)
        val tier2Ready = Tier2ShizukuCaptureEngine(tier1Fallback = tier1, shizukuBinderProbe = { true })
        val tier2Offline = Tier2ShizukuCaptureEngine(tier1Fallback = tier1, shizukuBinderProbe = { false })

        val tier3Mounted = Tier3RootSoundFxEngine(tier1Fallback = tier1, tier2Fallback = tier2Ready, rootDriverProbe = { true })
        val mountedRes = tier3Mounted.applyState(EqualizerState())
        assertFalse(mountedRes.fallbackTriggered)
        assertEquals(DspProcessingTier.TIER_3_ROOT_SOUNDFX, mountedRes.activeTier)

        val tier3ToTier2 = Tier3RootSoundFxEngine(tier1Fallback = tier1, tier2Fallback = tier2Ready, rootDriverProbe = { false })
        val cascadeT2 = tier3ToTier2.applyState(EqualizerState())
        assertTrue(cascadeT2.fallbackTriggered)
        assertEquals(DspProcessingTier.TIER_2_SHIZUKU_CAPTURE, cascadeT2.activeTier)

        val tier3ToTier1 = Tier3RootSoundFxEngine(tier1Fallback = tier1, tier2Fallback = tier2Offline, rootDriverProbe = { false })
        val cascadeT1 = tier3ToTier1.applyState(EqualizerState())
        assertTrue(cascadeT1.fallbackTriggered)
        assertEquals(DspProcessingTier.TIER_1_DYNAMICS_PROCESSING, cascadeT1.activeTier)
    }

    private fun computeRms(buffer: FloatArray, skipWarmup: Int = 0): Float {
        val active = buffer.drop(skipWarmup)
        if (active.isEmpty()) return 0f
        var sumSquares = 0.0
        for (sample in active) {
            sumSquares += (sample * sample).toDouble()
        }
        return sqrt(sumSquares / active.size).toFloat()
    }
}
