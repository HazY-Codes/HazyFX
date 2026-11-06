// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) JUnit 4 Host Test Suite: RBJ 6-Topology, MBC, AutoEQ, Routing & Tier 2 BS2B/Convolver [v1.2.0-r14]
package dsp.hazy.fx

import android.media.AudioDeviceInfo
import dsp.hazy.fx.dsp.NativeBiquadBridge
import dsp.hazy.fx.dsp.SpectrumTelemetryEngine
import dsp.hazy.fx.dsp.Tier1DynamicsProcessingEngine
import dsp.hazy.fx.dsp.Tier2ShizukuCaptureEngine
import dsp.hazy.fx.model.AudioOutputRouteType
import dsp.hazy.fx.model.AutoEqCategory
import dsp.hazy.fx.model.AutoEqPresetRepository
import dsp.hazy.fx.model.BiquadFilterType
import dsp.hazy.fx.model.Bs2bCrossfeedProfile
import dsp.hazy.fx.model.ConvolverIrPreset
import dsp.hazy.fx.model.DspProcessingTier
import dsp.hazy.fx.model.EqualizerApoParser
import dsp.hazy.fx.model.EqualizerState
import dsp.hazy.fx.model.MbcBandConfig
import dsp.hazy.fx.model.Tier2DspConfig
import dsp.hazy.fx.model.defaultIso10Bands
import dsp.hazy.fx.service.AudioOutputDeviceRouter
import dsp.hazy.fx.service.ResolvedOutputRoute
import dsp.hazy.fx.ui.AgslSpectrumShader
import dsp.hazy.fx.ui.HazyFxTokens
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HazyFxDspUnitTest {

    @Test
    fun preferredFrameDurationMatches1024SamplesAt48kHz() {
        val engine = Tier1DynamicsProcessingEngine(sampleRateHz = 48000, blockSizeSamples = 1024)
        val durationMs = engine.computePreferredFrameDurationMs()
        assertEquals(21.322916f, durationMs, 0.001f)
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
    fun relocatedAssetPathsPointTo02PromptsInsideAssets() {
        assertEquals("agents/02_Prompts/hazyfx_design_token_tree.json", HazyFxTokens.DESIGN_TOKEN_ASSET_PATH)
        assertEquals("agents/02_Prompts/agsl_visualizer_shader_uniforms.json", AgslSpectrumShader.SHADER_UNIFORMS_ASSET_PATH)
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
}
