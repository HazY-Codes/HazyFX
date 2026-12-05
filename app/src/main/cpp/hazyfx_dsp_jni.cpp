// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 6-Topology RBJ Biquad, 64-Bin FFT, BS2B Crossfeed,
// Partitioned FFT Convolver, 3-Mode Dynamic Bass, Clarity Exciter & SoundFX HAL [v1.3.0-r19]

#if __has_include(<jni.h>)
#include <jni.h>
#else
using JNIEnv = void;
using jobject = void*;
using jfloat = float;
using jdouble = double;
using jint = int;
using jsize = int;
using jstring = void*;
using jfloatArray = void*;
using jintArray = void*;
using jbyteArray = void*;
using jbyte = signed char;
#define JNIEXPORT
#define JNICALL
#endif

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <numbers>
#include <vector>

#include "hazyfx_crossfeed.cpp"
#include "hazyfx_convolver.cpp"
#include "hazyfx_dynamic_bass.cpp"
#include "hazyfx_clarity_exciter.cpp"
#include "hazyfx_soundfx_hal.cpp"

#ifndef HAZYFX_VERSION_STRING
#define HAZYFX_VERSION_STRING "v1.3.0-r19"
#endif

namespace dsp::hazy::fx {

struct BiquadCoeffs {
    double b0{1.0};
    double b1{0.0};
    double b2{0.0};
    double a1{0.0};
    double a2{0.0};
};

// Filter Topology IDs:
// 0 = PEAKING (PK), 1 = LOW_SHELF (LSC), 2 = HIGH_SHELF (HSC),
// 3 = BAND_PASS (BP, constant 0 dB peak), 4 = NOTCH (NO), 5 = ALL_PASS (AP)
constexpr BiquadCoeffs makeRbjBiquad(
    int filterType,
    double freqHz,
    double gainDb,
    double qFactor,
    double sampleRate
) noexcept {
    const double safeSr = std::clamp(sampleRate, 8000.0, 384000.0);
    const double safeFreq = std::clamp(freqHz, 10.0, 0.49 * safeSr);
    const double safeQ = std::clamp(qFactor, 0.1, 24.0);
    const double safeGain = std::clamp(gainDb, -24.0, 24.0);

    const double omega = 2.0 * std::numbers::pi_v<double> * safeFreq / safeSr;
    const double sn = std::sin(omega);
    const double cs = std::cos(omega);
    const double alpha = sn / (2.0 * safeQ);
    const double A = std::pow(10.0, safeGain / 40.0);

    double b0 = 1.0, b1 = 0.0, b2 = 0.0, a0 = 1.0, a1 = 0.0, a2 = 0.0;

    switch (filterType) {
        case 1: { // LOW_SHELF (LSC)
            const double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0) - (A - 1.0) * cs + twoSqrtAAlpha);
            b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cs);
            b2 = A * ((A + 1.0) - (A - 1.0) * cs - twoSqrtAAlpha);
            a0 = (A + 1.0) + (A - 1.0) * cs + twoSqrtAAlpha;
            a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cs);
            a2 = (A + 1.0) + (A - 1.0) * cs - twoSqrtAAlpha;
            break;
        }
        case 2: { // HIGH_SHELF (HSC)
            const double twoSqrtAAlpha = 2.0 * std::sqrt(A) * alpha;
            b0 = A * ((A + 1.0) + (A - 1.0) * cs + twoSqrtAAlpha);
            b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cs);
            b2 = A * ((A + 1.0) - (A - 1.0) * cs - twoSqrtAAlpha);
            a0 = (A + 1.0) - (A - 1.0) * cs + twoSqrtAAlpha;
            a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cs);
            a2 = (A + 1.0) - (A - 1.0) * cs - twoSqrtAAlpha;
            break;
        }
        case 3: { // BAND_PASS (BP - constant 0 dB peak gain)
            b0 = alpha;
            b1 = 0.0;
            b2 = -alpha;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cs;
            a2 = 1.0 - alpha;
            break;
        }
        case 4: { // NOTCH (NO)
            b0 = 1.0;
            b1 = -2.0 * cs;
            b2 = 1.0;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cs;
            a2 = 1.0 - alpha;
            break;
        }
        case 5: { // ALL_PASS (AP)
            b0 = 1.0 - alpha;
            b1 = -2.0 * cs;
            b2 = 1.0 + alpha;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cs;
            a2 = 1.0 - alpha;
            break;
        }
        case 0:
        default: { // PEAKING (PK)
            b0 = 1.0 + alpha * A;
            b1 = -2.0 * cs;
            b2 = 1.0 - alpha * A;
            a0 = 1.0 + alpha / A;
            a1 = -2.0 * cs;
            a2 = 1.0 - alpha / A;
            break;
        }
    }

    const double invA0 = (std::abs(a0) > 1e-12) ? (1.0 / a0) : 1.0;
    return BiquadCoeffs{
        b0 * invA0,
        b1 * invA0,
        b2 * invA0,
        a1 * invA0,
        a2 * invA0
    };
}

inline double evaluateBiquadMagnitudeDb(
    const BiquadCoeffs& c,
    double probeFreqHz,
    double sampleRate
) noexcept {
    const double w = 2.0 * std::numbers::pi_v<double> * probeFreqHz / sampleRate;
    const double cosW = std::cos(w);
    const double cos2W = std::cos(2.0 * w);
    const double sinW = std::sin(w);
    const double sin2W = std::sin(2.0 * w);

    const double numReal = c.b0 + c.b1 * cosW + c.b2 * cos2W;
    const double numImag = -(c.b1 * sinW + c.b2 * sin2W);
    const double denReal = 1.0 + c.a1 * cosW + c.a2 * cos2W;
    const double denImag = -(c.a1 * sinW + c.a2 * sin2W);

    const double numMagSq = numReal * numReal + numImag * numImag;
    const double denMagSq = std::max(1e-18, denReal * denReal + denImag * denImag);
    return 10.0 * std::log10(std::max(1e-18, numMagSq / denMagSq));
}

} // namespace dsp::hazy::fx

#if __has_include(<jni.h>)
extern "C" {

JNIEXPORT jstring JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeGetEngineVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    if (env == nullptr) return nullptr;
    return env->NewStringUTF(HAZYFX_VERSION_STRING);
}

JNIEXPORT jstring JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeGetSoundFxHalUuid(
    JNIEnv* env,
    jobject /* thiz */
) {
    if (env == nullptr) return nullptr;
    return env->NewStringUTF(dsp::hazy::fx::HAZYFX_SOUNDFX_UUID_STRING);
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeComputeFrequencyResponseDb(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray centerFreqsHz,
    jfloatArray gainsDb,
    jfloatArray qFactors,
    jintArray filterTypes,
    jfloat preampDb,
    jfloat sampleRate,
    jint numPoints
) {
    if (env == nullptr || centerFreqsHz == nullptr || gainsDb == nullptr || qFactors == nullptr) {
        return nullptr;
    }
    const jsize safePoints = std::clamp(numPoints, static_cast<jint>(8), static_cast<jint>(512));
    const jsize lenF = env->GetArrayLength(centerFreqsHz);
    const jsize lenG = env->GetArrayLength(gainsDb);
    const jsize lenQ = env->GetArrayLength(qFactors);
    const jsize lenT = (filterTypes != nullptr) ? env->GetArrayLength(filterTypes) : lenF;
    const jsize bandCount = std::min({lenF, lenG, lenQ, lenT});

    jfloatArray outArray = env->NewFloatArray(safePoints);
    if (outArray == nullptr) return nullptr;

    jfloat* fPtr = env->GetFloatArrayElements(centerFreqsHz, nullptr);
    jfloat* gPtr = env->GetFloatArrayElements(gainsDb, nullptr);
    jfloat* qPtr = env->GetFloatArrayElements(qFactors, nullptr);
    jint* tPtr = (filterTypes != nullptr) ? env->GetIntArrayElements(filterTypes, nullptr) : nullptr;

    std::vector<dsp::hazy::fx::BiquadCoeffs> stages;
    if (fPtr != nullptr && gPtr != nullptr && qPtr != nullptr && bandCount > 0) {
        stages.reserve(static_cast<std::size_t>(bandCount));
        for (jsize i = 0; i < bandCount; ++i) {
            const int fType = (tPtr != nullptr) ? static_cast<int>(tPtr[i]) : 0;
            stages.push_back(dsp::hazy::fx::makeRbjBiquad(
                fType,
                static_cast<double>(fPtr[i]),
                static_cast<double>(gPtr[i]),
                static_cast<double>(qPtr[i]),
                static_cast<double>(sampleRate)
            ));
        }
    }

    if (fPtr != nullptr) env->ReleaseFloatArrayElements(centerFreqsHz, fPtr, JNI_ABORT);
    if (gPtr != nullptr) env->ReleaseFloatArrayElements(gainsDb, gPtr, JNI_ABORT);
    if (qPtr != nullptr) env->ReleaseFloatArrayElements(qFactors, qPtr, JNI_ABORT);
    if (tPtr != nullptr) env->ReleaseIntArrayElements(filterTypes, tPtr, JNI_ABORT);

    std::vector<jfloat> response(static_cast<std::size_t>(safePoints), preampDb);
    const double minLog = std::log10(20.0);
    const double maxLog = std::log10(20000.0);
    const double sr = std::clamp(static_cast<double>(sampleRate), 8000.0, 384000.0);

    for (jsize idx = 0; idx < safePoints; ++idx) {
        const double ratio = static_cast<double>(idx) / static_cast<double>(safePoints - 1);
        const double probeHz = std::pow(10.0, minLog + ratio * (maxLog - minLog));
        double totalDb = static_cast<double>(preampDb);
        for (const auto& stage : stages) {
            totalDb += dsp::hazy::fx::evaluateBiquadMagnitudeDb(stage, probeHz, sr);
        }
        response[static_cast<std::size_t>(idx)] = static_cast<jfloat>(std::clamp(totalDb, -24.0, 24.0));
    }

    env->SetFloatArrayRegion(outArray, 0, safePoints, response.data());
    return outArray;
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeDecimateFftLogBins(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray rawFftBytes,
    jint sampleRate,
    jint outBinCount
) {
    if (env == nullptr || rawFftBytes == nullptr) return nullptr;
    const jsize safeBins = std::clamp(outBinCount, static_cast<jint>(8), static_cast<jint>(128));
    const jsize byteLen = env->GetArrayLength(rawFftBytes);
    jfloatArray outArray = env->NewFloatArray(safeBins);
    if (outArray == nullptr) return nullptr;

    std::vector<jfloat> bins(static_cast<std::size_t>(safeBins), -90.0f);
    if (byteLen >= 4) {
        jbyte* bytes = env->GetByteArrayElements(rawFftBytes, nullptr);
        if (bytes != nullptr) {
            const int numComplexBins = static_cast<int>(byteLen) / 2;
            const double sr = std::clamp(static_cast<double>(sampleRate), 8000.0, 192000.0);
            const double nyquist = sr * 0.5;
            const double minLog = std::log10(20.0);
            const double maxLog = std::log10(std::min(20000.0, nyquist));

            for (jsize b = 0; b < safeBins; ++b) {
                const double r0 = static_cast<double>(b) / static_cast<double>(safeBins);
                const double r1 = static_cast<double>(b + 1) / static_cast<double>(safeBins);
                const double f0 = std::pow(10.0, minLog + r0 * (maxLog - minLog));
                const double f1 = std::pow(10.0, minLog + r1 * (maxLog - minLog));
                const int k0 = std::clamp(static_cast<int>(std::floor(f0 / nyquist * (numComplexBins - 1))), 1, numComplexBins - 1);
                const int k1 = std::clamp(static_cast<int>(std::ceil(f1 / nyquist * (numComplexBins - 1))), k0, numComplexBins - 1);

                double accumMag = 0.0;
                int count = 0;
                for (int k = k0; k <= k1; ++k) {
                    const double re = static_cast<double>(bytes[2 * k]);
                    const double im = static_cast<double>(bytes[2 * k + 1]);
                    const double mag = std::sqrt(re * re + im * im) / 128.0;
                    accumMag = std::max(accumMag, mag);
                    ++count;
                }
                const double db = (count > 0 && accumMag > 1e-6) ? (20.0 * std::log10(accumMag)) : -90.0;
                bins[static_cast<std::size_t>(b)] = static_cast<jfloat>(std::clamp(db, -90.0, 0.0));
            }
            env->ReleaseByteArrayElements(rawFftBytes, bytes, JNI_ABORT);
        }
    }

    env->SetFloatArrayRegion(outArray, 0, safeBins, bins.data());
    return outArray;
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeProcessBs2bCrossfeedStereo(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray interleavedStereoPcm,
    jint profileId,
    jfloat sampleRate
) {
    if (env == nullptr || interleavedStereoPcm == nullptr) return nullptr;
    const jsize len = env->GetArrayLength(interleavedStereoPcm);
    if (len < 2) return nullptr;
    const jsize frameCount = len / 2;

    jfloatArray outArray = env->NewFloatArray(len);
    if (outArray == nullptr) return nullptr;

    jfloat* inPtr = env->GetFloatArrayElements(interleavedStereoPcm, nullptr);
    std::vector<jfloat> outBuf(static_cast<std::size_t>(len), 0.0f);
    if (inPtr != nullptr) {
        dsp::hazy::fx::processBs2bStereoInterleaved(
            inPtr,
            outBuf.data(),
            static_cast<std::size_t>(frameCount),
            static_cast<int>(profileId),
            static_cast<double>(sampleRate)
        );
        env->ReleaseFloatArrayElements(interleavedStereoPcm, inPtr, JNI_ABORT);
    }

    env->SetFloatArrayRegion(outArray, 0, len, outBuf.data());
    return outArray;
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeConvolvePartitionedBlock(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray monoPcmBlock,
    jfloatArray impulseResponse,
    jfloat wetMix
) {
    if (env == nullptr || monoPcmBlock == nullptr || impulseResponse == nullptr) return nullptr;
    const jsize sigLen = env->GetArrayLength(monoPcmBlock);
    const jsize irLen = env->GetArrayLength(impulseResponse);
    if (sigLen <= 0 || irLen <= 0) return nullptr;

    jfloatArray outArray = env->NewFloatArray(sigLen);
    if (outArray == nullptr) return nullptr;

    jfloat* sigPtr = env->GetFloatArrayElements(monoPcmBlock, nullptr);
    jfloat* irPtr = env->GetFloatArrayElements(impulseResponse, nullptr);
    std::vector<jfloat> outBuf(static_cast<std::size_t>(sigLen), 0.0f);

    if (sigPtr != nullptr && irPtr != nullptr) {
        dsp::hazy::fx::convolvePartitionedMonoBlock(
            sigPtr,
            static_cast<std::size_t>(sigLen),
            irPtr,
            static_cast<std::size_t>(irLen),
            wetMix,
            outBuf.data()
        );
    }

    if (sigPtr != nullptr) env->ReleaseFloatArrayElements(monoPcmBlock, sigPtr, JNI_ABORT);
    if (irPtr != nullptr) env->ReleaseFloatArrayElements(impulseResponse, irPtr, JNI_ABORT);

    env->SetFloatArrayRegion(outArray, 0, sigLen, outBuf.data());
    return outArray;
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeProcessDynamicBassStereo(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray interleavedStereoPcm,
    jint modeId,
    jfloat cutoffHz,
    jfloat gainDb,
    jfloat sampleRate
) {
    if (env == nullptr || interleavedStereoPcm == nullptr) return nullptr;
    const jsize len = env->GetArrayLength(interleavedStereoPcm);
    if (len < 2) return nullptr;
    const jsize frameCount = len / 2;

    jfloatArray outArray = env->NewFloatArray(len);
    if (outArray == nullptr) return nullptr;

    jfloat* inPtr = env->GetFloatArrayElements(interleavedStereoPcm, nullptr);
    std::vector<jfloat> outBuf(static_cast<std::size_t>(len), 0.0f);
    if (inPtr != nullptr) {
        dsp::hazy::fx::processDynamicBassStereoInterleaved(
            inPtr,
            outBuf.data(),
            static_cast<std::size_t>(frameCount),
            static_cast<int>(modeId),
            static_cast<double>(cutoffHz),
            static_cast<double>(gainDb),
            static_cast<double>(sampleRate)
        );
        env->ReleaseFloatArrayElements(interleavedStereoPcm, inPtr, JNI_ABORT);
    }

    env->SetFloatArrayRegion(outArray, 0, len, outBuf.data());
    return outArray;
}

JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeProcessClarityExciterStereo(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray interleavedStereoPcm,
    jint clarityModeId,
    jfloat clarityGainDb,
    jfloat sampleRate
) {
    if (env == nullptr || interleavedStereoPcm == nullptr) return nullptr;
    const jsize len = env->GetArrayLength(interleavedStereoPcm);
    if (len < 2) return nullptr;
    const jsize frameCount = len / 2;

    jfloatArray outArray = env->NewFloatArray(len);
    if (outArray == nullptr) return nullptr;

    jfloat* inPtr = env->GetFloatArrayElements(interleavedStereoPcm, nullptr);
    std::vector<jfloat> outBuf(static_cast<std::size_t>(len), 0.0f);
    if (inPtr != nullptr) {
        dsp::hazy::fx::processClarityExciterStereoInterleaved(
            inPtr,
            outBuf.data(),
            static_cast<std::size_t>(frameCount),
            static_cast<int>(clarityModeId),
            static_cast<double>(clarityGainDb),
            static_cast<double>(sampleRate)
        );
        env->ReleaseFloatArrayElements(interleavedStereoPcm, inPtr, JNI_ABORT);
    }

    env->SetFloatArrayRegion(outArray, 0, len, outBuf.data());
    return outArray;
}

} // extern "C"
#endif
