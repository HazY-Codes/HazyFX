// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 JNI Bridge & Pure-Kotlin 6-Topology RBJ, BS2B, Convolver, Dynamic Bass, Clarity & SoundFX HAL [v1.3.0-r19]
package dsp.hazy.fx.dsp

import dsp.hazy.fx.model.BiquadFilterType
import dsp.hazy.fx.model.Bs2bCrossfeedProfile
import dsp.hazy.fx.model.ClarityExciterMode
import dsp.hazy.fx.model.DynamicBassMode
import dsp.hazy.fx.model.EqBand
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

object NativeBiquadBridge {
    const val HAZYFX_SOUNDFX_HAL_UUID = "e7a13140-5b82-4c2b-9f33-163874900314"
    private var nativeLoaded: Boolean = false

    init {
        nativeLoaded = try {
            System.loadLibrary("hazyfx_dsp")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    @JvmStatic
    private external fun nativeGetEngineVersion(): String?

    @JvmStatic
    private external fun nativeGetSoundFxHalUuid(): String?

    @JvmStatic
    private external fun nativeComputeFrequencyResponseDb(
        centerFreqsHz: FloatArray,
        gainsDb: FloatArray,
        qFactors: FloatArray,
        filterTypes: IntArray,
        preampDb: Float,
        sampleRate: Float,
        numPoints: Int
    ): FloatArray?

    @JvmStatic
    private external fun nativeDecimateFftLogBins(
        rawFftBytes: ByteArray,
        sampleRate: Int,
        outBinCount: Int
    ): FloatArray?

    @JvmStatic
    private external fun nativeProcessBs2bCrossfeedStereo(
        interleavedStereoPcm: FloatArray,
        profileId: Int,
        sampleRate: Float
    ): FloatArray?

    @JvmStatic
    private external fun nativeConvolvePartitionedBlock(
        monoPcmBlock: FloatArray,
        impulseResponse: FloatArray,
        wetMix: Float
    ): FloatArray?

    @JvmStatic
    private external fun nativeProcessDynamicBassStereo(
        interleavedStereoPcm: FloatArray,
        modeId: Int,
        cutoffHz: Float,
        gainDb: Float,
        sampleRate: Float
    ): FloatArray?

    @JvmStatic
    private external fun nativeProcessClarityExciterStereo(
        interleavedStereoPcm: FloatArray,
        clarityModeId: Int,
        clarityGainDb: Float,
        sampleRate: Float
    ): FloatArray?

    fun getEngineVersion(): String {
        if (nativeLoaded) {
            runCatching { nativeGetEngineVersion() }.getOrNull()?.let { return it }
        }
        return "v1.3.0-r19"
    }

    fun getSoundFxHalUuid(): String {
        if (nativeLoaded) {
            runCatching { nativeGetSoundFxHalUuid() }.getOrNull()?.let { return it }
        }
        return HAZYFX_SOUNDFX_HAL_UUID
    }

    fun computeFrequencyResponseCurveDb(
        bands: List<EqBand>,
        preampDb: Float,
        sampleRate: Float = 48000.0f,
        numPoints: Int = 128
    ): List<Float> {
        val safePoints = numPoints.coerceIn(8, 512)
        val enabledBands = bands.filter { it.enabled }
        val freqs = enabledBands.map { it.frequencyHz }.toFloatArray()
        val gains = enabledBands.map { it.gainDb }.toFloatArray()
        val qs = enabledBands.map { it.qFactor }.toFloatArray()
        val types = enabledBands.map { it.filterType.id }.toIntArray()

        if (nativeLoaded) {
            runCatching {
                nativeComputeFrequencyResponseDb(freqs, gains, qs, types, preampDb, sampleRate, safePoints)
            }.getOrNull()?.let { return it.toList() }
        }

        val minLog = log10(20.0)
        val maxLog = log10(20000.0)
        val sr = sampleRate.toDouble().coerceIn(8000.0, 384000.0)

        return List(safePoints) { idx ->
            val ratio = idx.toDouble() / (safePoints - 1).toDouble()
            val probeHz = 10.0.pow(minLog + ratio * (maxLog - minLog))
            var totalDb = preampDb.toDouble()
            for (band in enabledBands) {
                totalDb += evaluateRbjBiquadDb(
                    filterType = band.filterType,
                    freqHz = band.frequencyHz.toDouble(),
                    gainDb = band.gainDb.toDouble(),
                    qFactor = band.qFactor.toDouble(),
                    probeFreqHz = probeHz,
                    sampleRate = sr
                )
            }
            totalDb.coerceIn(-24.0, 24.0).toFloat()
        }
    }

    fun evaluateRbjBiquadDb(
        filterType: BiquadFilterType,
        freqHz: Double,
        gainDb: Double,
        qFactor: Double,
        probeFreqHz: Double,
        sampleRate: Double = 48000.0
    ): Double {
        val safeSr = sampleRate.coerceIn(8000.0, 384000.0)
        val safeFreq = freqHz.coerceIn(10.0, 0.49 * safeSr)
        val safeQ = qFactor.coerceIn(0.1, 24.0)
        val safeGain = gainDb.coerceIn(-24.0, 24.0)

        val omega = 2.0 * PI * safeFreq / safeSr
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * safeQ)
        val aAmp = 10.0.pow(safeGain / 40.0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double

        when (filterType) {
            BiquadFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cs + twoSqrtAAlpha)
                b1 = 2.0 * aAmp * ((aAmp - 1.0) - (aAmp + 1.0) * cs)
                b2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cs - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) + (aAmp - 1.0) * cs + twoSqrtAAlpha
                a1 = -2.0 * ((aAmp - 1.0) + (aAmp + 1.0) * cs)
                a2 = (aAmp + 1.0) + (aAmp - 1.0) * cs - twoSqrtAAlpha
            }
            BiquadFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cs + twoSqrtAAlpha)
                b1 = -2.0 * aAmp * ((aAmp - 1.0) + (aAmp + 1.0) * cs)
                b2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cs - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) - (aAmp - 1.0) * cs + twoSqrtAAlpha
                a1 = 2.0 * ((aAmp - 1.0) - (aAmp + 1.0) * cs)
                a2 = (aAmp + 1.0) - (aAmp - 1.0) * cs - twoSqrtAAlpha
            }
            BiquadFilterType.BAND_PASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cs
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.ALL_PASS -> {
                b0 = 1.0 - alpha
                b1 = -2.0 * cs
                b2 = 1.0 + alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cs
                a2 = 1.0 - alpha
            }
            BiquadFilterType.PEAKING -> {
                b0 = 1.0 + alpha * aAmp
                b1 = -2.0 * cs
                b2 = 1.0 - alpha * aAmp
                a0 = 1.0 + alpha / aAmp
                a1 = -2.0 * cs
                a2 = 1.0 - alpha / aAmp
            }
        }

        val invA0 = if (abs(a0) > 1e-12) 1.0 / a0 else 1.0
        val nb0 = b0 * invA0
        val nb1 = b1 * invA0
        val nb2 = b2 * invA0
        val na1 = a1 * invA0
        val na2 = a2 * invA0

        val w = 2.0 * PI * probeFreqHz / safeSr
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        val numReal = nb0 + nb1 * cosW + nb2 * cos2W
        val numImag = -(nb1 * sinW + nb2 * sin2W)
        val denReal = 1.0 + na1 * cosW + na2 * cos2W
        val denImag = -(na1 * sinW + na2 * sin2W)

        val numMagSq = numReal * numReal + numImag * numImag
        val denMagSq = max(1e-18, denReal * denReal + denImag * denImag)
        return 10.0 * log10(max(1e-18, numMagSq / denMagSq))
    }

    fun decimateFftLogBins(
        rawFftBytes: ByteArray,
        sampleRate: Int = 48000,
        outBinCount: Int = 64
    ): List<Float> {
        val safeBins = outBinCount.coerceIn(8, 128)
        if (nativeLoaded && rawFftBytes.size >= 4) {
            runCatching {
                nativeDecimateFftLogBins(rawFftBytes, sampleRate, safeBins)
            }.getOrNull()?.let { return it.toList() }
        }
        if (rawFftBytes.size < 4) return List(safeBins) { -90.0f }

        val numComplexBins = rawFftBytes.size / 2
        val sr = sampleRate.toDouble().coerceIn(8000.0, 192000.0)
        val nyquist = sr * 0.5
        val minLog = log10(20.0)
        val maxLog = log10(min(20000.0, nyquist))

        return List(safeBins) { b ->
            val r0 = b.toDouble() / safeBins.toDouble()
            val r1 = (b + 1).toDouble() / safeBins.toDouble()
            val f0 = 10.0.pow(minLog + r0 * (maxLog - minLog))
            val f1 = 10.0.pow(minLog + r1 * (maxLog - minLog))
            val k0 = floor(f0 / nyquist * (numComplexBins - 1)).toInt().coerceIn(1, numComplexBins - 1)
            val k1 = ceil(f1 / nyquist * (numComplexBins - 1)).toInt().coerceIn(k0, numComplexBins - 1)

            var maxMag = 0.0
            for (k in k0..k1) {
                val re = rawFftBytes[2 * k].toDouble()
                val im = rawFftBytes[2 * k + 1].toDouble()
                val mag = sqrt(re * re + im * im) / 128.0
                if (mag > maxMag) maxMag = mag
            }
            val db = if (maxMag > 1e-6) 20.0 * log10(maxMag) else -90.0
            db.coerceIn(-90.0, 0.0).toFloat()
        }
    }

    fun processBs2bCrossfeedStereo(
        interleavedStereoPcm: FloatArray,
        profile: Bs2bCrossfeedProfile = Bs2bCrossfeedProfile.DEFAULT_700HZ_4_5DB,
        sampleRate: Float = 48000.0f
    ): FloatArray {
        if (interleavedStereoPcm.size < 2) return interleavedStereoPcm.copyOf()
        if (nativeLoaded) {
            runCatching {
                nativeProcessBs2bCrossfeedStereo(interleavedStereoPcm, profile.id, sampleRate)
            }.getOrNull()?.let { return it }
        }

        val safeSr = sampleRate.toDouble().coerceIn(8000.0, 384000.0)
        val cutFreqHz = profile.cutFreqHz.toDouble()
        val feedLevelDb = profile.feedLevelDb.toDouble()
        val g = 10.0.pow(-feedLevelDb / 20.0)
        val x = exp(-2.0 * PI * cutFreqHz / safeSr)
        val loB0 = g * (1.0 - x)
        val loA1 = x
        val gDirect = 1.0 - g * 0.35
        val hiB0 = 1.0
        val hiB1 = -x * gDirect
        val hiA1 = x

        val out = FloatArray(interleavedStereoPcm.size)
        val frameCount = interleavedStereoPcm.size / 2
        var loStateL = 0.0
        var loStateR = 0.0
        var hiPrevInL = 0.0
        var hiPrevInR = 0.0
        var hiStateL = 0.0
        var hiStateR = 0.0

        for (i in 0 until frameCount) {
            val inL = interleavedStereoPcm[2 * i].toDouble()
            val inR = interleavedStereoPcm[2 * i + 1].toDouble()

            loStateL = loB0 * inL + loA1 * loStateL
            loStateR = loB0 * inR + loA1 * loStateR

            hiStateL = hiB0 * inL + hiB1 * hiPrevInL + hiA1 * hiStateL * 0.15
            hiStateR = hiB0 * inR + hiB1 * hiPrevInR + hiA1 * hiStateR * 0.15
            hiPrevInL = inL
            hiPrevInR = inR

            out[2 * i] = (hiStateL + loStateR).coerceIn(-1.0, 1.0).toFloat()
            out[2 * i + 1] = (hiStateR + loStateL).coerceIn(-1.0, 1.0).toFloat()
        }
        return out
    }

    fun convolvePartitionedBlock(
        monoPcmBlock: FloatArray,
        impulseResponse: FloatArray,
        wetMix: Float = 0.35f
    ): FloatArray {
        if (monoPcmBlock.isEmpty() || impulseResponse.isEmpty()) return monoPcmBlock.copyOf()
        if (nativeLoaded) {
            runCatching {
                nativeConvolvePartitionedBlock(monoPcmBlock, impulseResponse, wetMix)
            }.getOrNull()?.let { return it }
        }

        val safeWet = wetMix.toDouble().coerceIn(0.0, 1.0)
        val dryMix = 1.0 - safeWet
        val sigLen = monoPcmBlock.size
        val irLen = min(impulseResponse.size, 1024)
        val out = FloatArray(sigLen)

        for (n in 0 until sigLen) {
            var wetAcc = 0.0
            val maxK = min(n, irLen - 1)
            for (k in 0..maxK) {
                wetAcc += monoPcmBlock[n - k].toDouble() * impulseResponse[k].toDouble()
            }
            val mixed = dryMix * monoPcmBlock[n].toDouble() + safeWet * wetAcc
            out[n] = mixed.coerceIn(-1.0, 1.0).toFloat()
        }
        return out
    }

    fun processDynamicBassStereo(
        interleavedStereoPcm: FloatArray,
        mode: DynamicBassMode = DynamicBassMode.NATURAL_BASS,
        cutoffHz: Float = 65.0f,
        gainDb: Float = 6.0f,
        sampleRate: Float = 48000.0f
    ): FloatArray {
        if (interleavedStereoPcm.size < 2) return interleavedStereoPcm.copyOf()
        if (nativeLoaded) {
            runCatching {
                nativeProcessDynamicBassStereo(interleavedStereoPcm, mode.id, cutoffHz, gainDb, sampleRate)
            }.getOrNull()?.let { return it }
        }

        val safeSr = sampleRate.toDouble().coerceIn(8000.0, 384000.0)
        val safeFc = cutoffHz.toDouble().coerceIn(35.0, 140.0)
        val safeGainDb = gainDb.toDouble().coerceIn(0.0, 18.0)
        val boostLinear = 10.0.pow(safeGainDb / 20.0) - 1.0

        val rc = 1.0 / (2.0 * PI * (safeFc * 1.35))
        val dt = 1.0 / safeSr
        val alpha = dt / (rc + dt)
        val tanHalf = tan(PI * min(safeFc * 1.5, 0.45 * safeSr) / safeSr)
        val apCoeff = (tanHalf - 1.0) / (tanHalf + 1.0)

        val out = FloatArray(interleavedStereoPcm.size)
        val frameCount = interleavedStereoPcm.size / 2
        var lp1L = 0.0; var lp2L = 0.0; var lp3L = 0.0; var lp4L = 0.0
        var lp1R = 0.0; var lp2R = 0.0; var lp3R = 0.0; var lp4R = 0.0
        var apInPrevL = 0.0; var apOutPrevL = 0.0
        var apInPrevR = 0.0; var apOutPrevR = 0.0
        var envL = 0.0; var envR = 0.0
        var prevLowL = 0.0; var prevLowR = 0.0
        var subSignL = 1.0; var subSignR = 1.0
        var subLpL = 0.0; var subLpR = 0.0

        for (i in 0 until frameCount) {
            val inL = interleavedStereoPcm[2 * i].toDouble()
            val inR = interleavedStereoPcm[2 * i + 1].toDouble()

            lp1L += alpha * (inL - lp1L)
            lp2L += alpha * (lp1L - lp2L)
            lp3L += alpha * (lp2L - lp3L)
            lp4L += alpha * (lp3L - lp4L)

            lp1R += alpha * (inR - lp1R)
            lp2R += alpha * (lp1R - lp2R)
            lp3R += alpha * (lp2R - lp3R)
            lp4R += alpha * (lp3R - lp4R)

            val inPhaseBassL = 0.75 * lp1L + 0.25 * lp2L
            val inPhaseBassR = 0.75 * lp1R + 0.25 * lp2R

            val bassAddL: Double
            val bassAddR: Double
            when (mode) {
                DynamicBassMode.PURE_BASS_PLUS -> {
                    val apL = apCoeff * lp2L + apInPrevL - apCoeff * apOutPrevL
                    val apR = apCoeff * lp2R + apInPrevR - apCoeff * apOutPrevR
                    apInPrevL = lp2L; apOutPrevL = apL
                    apInPrevR = lp2R; apOutPrevR = apR
                    bassAddL = (0.80 * inPhaseBassL - 0.20 * apL) * boostLinear * 0.95
                    bassAddR = (0.80 * inPhaseBassR - 0.20 * apR) * boostLinear * 0.95
                }
                DynamicBassMode.SUBWOOFER_SYNTH -> {
                    if (prevLowL < 0.0 && lp1L >= 0.0) subSignL = -subSignL
                    if (prevLowR < 0.0 && lp1R >= 0.0) subSignR = -subSignR
                    prevLowL = lp1L; prevLowR = lp1R
                    envL = 0.96 * envL + 0.04 * abs(lp1L)
                    envR = 0.96 * envR + 0.04 * abs(lp1R)
                    subLpL += alpha * (subSignL * envL - subLpL)
                    subLpR += alpha * (subSignR * envR - subLpR)
                    bassAddL = (0.75 * inPhaseBassL + 0.40 * subLpL + 0.10 * lp4L) * boostLinear
                    bassAddR = (0.75 * inPhaseBassR + 0.40 * subLpR + 0.10 * lp4R) * boostLinear
                }
                DynamicBassMode.NATURAL_BASS -> {
                    envL = 0.985 * envL + 0.015 * abs(inPhaseBassL)
                    envR = 0.985 * envR + 0.015 * abs(inPhaseBassR)
                    val dynScaleL = 1.0 / (1.0 + 0.85 * envL)
                    val dynScaleR = 1.0 / (1.0 + 0.85 * envR)
                    bassAddL = (inPhaseBassL + 0.10 * lp4L) * boostLinear * dynScaleL
                    bassAddR = (inPhaseBassR + 0.10 * lp4R) * boostLinear * dynScaleR
                }
            }

            out[2 * i] = (inL + bassAddL).coerceIn(-1.0, 1.0).toFloat()
            out[2 * i + 1] = (inR + bassAddR).coerceIn(-1.0, 1.0).toFloat()
        }
        return out
    }

    fun processDynamicBass(
        samples: FloatArray,
        sampleRate: Int = 48000,
        mode: Int = 0,
        gainDb: Float = 6.0f,
        cutoffHz: Float = 65.0f
    ): FloatArray = processDynamicBassStereo(
        interleavedStereoPcm = samples,
        mode = DynamicBassMode.fromId(mode),
        cutoffHz = cutoffHz,
        gainDb = gainDb,
        sampleRate = sampleRate.toFloat()
    )

    fun processClarityExciterStereo(
        interleavedStereoPcm: FloatArray,
        mode: ClarityExciterMode = ClarityExciterMode.NATURAL_CLARITY,
        gainDb: Float = 4.5f,
        sampleRate: Float = 48000.0f
    ): FloatArray {
        if (interleavedStereoPcm.size < 2) return interleavedStereoPcm.copyOf()
        if (nativeLoaded) {
            runCatching {
                nativeProcessClarityExciterStereo(interleavedStereoPcm, mode.id, gainDb, sampleRate)
            }.getOrNull()?.let { return it }
        }

        val safeSr = sampleRate.toDouble().coerceIn(8000.0, 384000.0)
        val safeGainDb = gainDb.toDouble().coerceIn(0.0, 15.0)
        val drive = 10.0.pow(safeGainDb / 20.0)
        val mixGain = (drive - 1.0) * 0.48

        val (hpCutoffHz, asymmetryBias) = when (mode) {
            ClarityExciterMode.OZONE_PLUS -> 2800.0 to 0.14
            ClarityExciterMode.XHIFI_TRANSIENT -> 3600.0 to 0.05
            ClarityExciterMode.NATURAL_CLARITY -> 3200.0 to 0.08
        }

        val rc = 1.0 / (2.0 * PI * hpCutoffHz)
        val dt = 1.0 / safeSr
        val alphaHp = rc / (rc + dt)
        val biasNorm = tanh(asymmetryBias)

        val out = FloatArray(interleavedStereoPcm.size)
        val frameCount = interleavedStereoPcm.size / 2
        var prevInL = 0.0; var prevInR = 0.0
        var hpL = 0.0; var hpR = 0.0

        for (i in 0 until frameCount) {
            val inL = interleavedStereoPcm[2 * i].toDouble()
            val inR = interleavedStereoPcm[2 * i + 1].toDouble()

            hpL = alphaHp * (hpL + inL - prevInL)
            hpR = alphaHp * (hpR + inR - prevInR)
            prevInL = inL; prevInR = inR

            val excitedL = tanh(drive * hpL + asymmetryBias) - biasNorm
            val excitedR = tanh(drive * hpR + asymmetryBias) - biasNorm

            out[2 * i] = (inL + mixGain * excitedL).coerceIn(-1.0, 1.0).toFloat()
            out[2 * i + 1] = (inR + mixGain * excitedR).coerceIn(-1.0, 1.0).toFloat()
        }
        return out
    }

    fun processClarityExciter(
        samples: FloatArray,
        sampleRate: Int = 48000,
        blend: Float = 0.8f,
        mode: Int = 0
    ): FloatArray = processClarityExciterStereo(
        interleavedStereoPcm = samples,
        mode = ClarityExciterMode.fromId(mode),
        gainDb = (blend.coerceIn(0.0f, 1.0f) * 7.5f),
        sampleRate = sampleRate.toFloat()
    )
}
