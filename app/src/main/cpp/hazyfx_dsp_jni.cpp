// [v1.1.0-r9] feat(cpp): harden C++23 JNI RBJ biquad cascade, add FFT log-bin decimator, and expose native version
// SPDX-License-Identifier: GPL-3.0-only

#include <jni.h>
#include <cmath>
#include <vector>
#include <algorithm>
#include <string>

#ifndef HAZYFX_VERSION_STRING
#define HAZYFX_VERSION_STRING "v1.1.0-r9"
#endif

#ifndef HAZYFX_REVISION
#define HAZYFX_REVISION 9
#endif

namespace {

constexpr double kPi = 3.14159265358979323846;

struct BiquadCoeffs {
    double b0 = 1.0;
    double b1 = 0.0;
    double b2 = 0.0;
    double a1 = 0.0;
    double a2 = 0.0;
};

BiquadCoeffs makePeakingEq(double freqHz, double gainDb, double qFactor, double sampleRate) {
    BiquadCoeffs c{};
    const double safeSampleRate = std::max(8000.0, sampleRate);
    if (std::abs(gainDb) < 1e-4 || freqHz <= 0.0 || freqHz >= safeSampleRate * 0.499) {
        return c;
    }
    const double A = std::pow(10.0, gainDb / 40.0);
    const double w0 = 2.0 * kPi * freqHz / safeSampleRate;
    const double cosW0 = std::cos(w0);
    const double sinW0 = std::sin(w0);
    const double safeQ = std::clamp(qFactor, 0.1, 24.0);
    const double alpha = sinW0 / (2.0 * safeQ);

    const double b0 = 1.0 + alpha * A;
    const double b1 = -2.0 * cosW0;
    const double b2 = 1.0 - alpha * A;
    const double a0 = 1.0 + alpha / A;
    const double a1 = -2.0 * cosW0;
    const double a2 = 1.0 - alpha / A;

    c.b0 = b0 / a0;
    c.b1 = b1 / a0;
    c.b2 = b2 / a0;
    c.a1 = a1 / a0;
    c.a2 = a2 / a0;
    return c;
}

double evaluateBiquadMagnitudeDb(const BiquadCoeffs& c, double evalFreqHz, double sampleRate) {
    const double safeSampleRate = std::max(8000.0, sampleRate);
    const double w = 2.0 * kPi * evalFreqHz / safeSampleRate;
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

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeGetEngineVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    return env->NewStringUTF(HAZYFX_VERSION_STRING);
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeComputeMagnitudeCurve(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray centerFreqsHz,
    jfloatArray gainsDb,
    jfloatArray qFactors,
    jfloat preampDb,
    jfloat sampleRate,
    jint numPoints
) {
    const int safePoints = std::clamp(static_cast<int>(numPoints), 16, 2048);
    if (centerFreqsHz == nullptr || gainsDb == nullptr || qFactors == nullptr) {
        std::vector<jfloat> fallback(static_cast<size_t>(safePoints), preampDb);
        jfloatArray emptyResult = env->NewFloatArray(safePoints);
        if (emptyResult != nullptr) {
            env->SetFloatArrayRegion(emptyResult, 0, safePoints, fallback.data());
        }
        return emptyResult;
    }

    const jsize lenF = env->GetArrayLength(centerFreqsHz);
    const jsize lenG = env->GetArrayLength(gainsDb);
    const jsize lenQ = env->GetArrayLength(qFactors);
    const jsize bandCount = std::max<jsize>(0, std::min({lenF, lenG, lenQ}));

    std::vector<jfloat> freqs(static_cast<size_t>(bandCount));
    std::vector<jfloat> gains(static_cast<size_t>(bandCount));
    std::vector<jfloat> qs(static_cast<size_t>(bandCount));

    if (bandCount > 0) {
        env->GetFloatArrayRegion(centerFreqsHz, 0, bandCount, freqs.data());
        env->GetFloatArrayRegion(gainsDb, 0, bandCount, gains.data());
        env->GetFloatArrayRegion(qFactors, 0, bandCount, qs.data());
    }

    std::vector<BiquadCoeffs> cascade;
    cascade.reserve(static_cast<size_t>(bandCount));
    for (jsize i = 0; i < bandCount; ++i) {
        cascade.push_back(makePeakingEq(freqs[static_cast<size_t>(i)], gains[static_cast<size_t>(i)], qs[static_cast<size_t>(i)], sampleRate));
    }

    std::vector<jfloat> curveOut(static_cast<size_t>(safePoints), preampDb);
    const double minLog = std::log10(20.0);
    const double maxLog = std::log10(20000.0);

    for (int p = 0; p < safePoints; ++p) {
        const double t = static_cast<double>(p) / static_cast<double>(safePoints - 1);
        const double evalHz = std::pow(10.0, minLog + t * (maxLog - minLog));
        double totalDb = static_cast<double>(preampDb);
        for (const auto& biquad : cascade) {
            totalDb += evaluateBiquadMagnitudeDb(biquad, evalHz, sampleRate);
        }
        curveOut[static_cast<size_t>(p)] = static_cast<jfloat>(totalDb);
    }

    jfloatArray result = env->NewFloatArray(safePoints);
    if (result != nullptr) {
        env->SetFloatArrayRegion(result, 0, safePoints, curveOut.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_dsp_hazy_fx_dsp_NativeBiquadBridge_nativeDecimateFftLogBins(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray fftBytes,
    jint numBins
) {
    const int safeBins = std::clamp(static_cast<int>(numBins), 16, 256);
    std::vector<jfloat> out(static_cast<size_t>(safeBins), -90.0f);

    if (fftBytes != nullptr) {
        const jsize byteLen = env->GetArrayLength(fftBytes);
        if (byteLen >= 4) {
            std::vector<jbyte> raw(static_cast<size_t>(byteLen));
            env->GetByteArrayRegion(fftBytes, 0, byteLen, raw.data());

            const int nyquistBins = static_cast<int>(byteLen) / 2;
            const double minLog = std::log(1.0);
            const double maxLog = std::log(std::max(2.0, static_cast<double>(nyquistBins - 1)));

            for (int binIdx = 0; binIdx < safeBins; ++binIdx) {
                const double t0 = static_cast<double>(binIdx) / static_cast<double>(safeBins);
                const double t1 = static_cast<double>(binIdx + 1) / static_cast<double>(safeBins);
                const int kStart = std::clamp(static_cast<int>(std::exp(minLog + t0 * (maxLog - minLog))), 1, nyquistBins - 1);
                const int kEnd = std::max(kStart, std::clamp(static_cast<int>(std::exp(minLog + t1 * (maxLog - minLog))), 1, nyquistBins - 1));

                double peakMag = 0.0;
                for (int k = kStart; k <= kEnd; ++k) {
                    const size_t rIdx = static_cast<size_t>(2 * k);
                    const size_t iIdx = rIdx + 1;
                    if (iIdx < raw.size()) {
                        const double re = static_cast<double>(raw[rIdx]);
                        const double im = static_cast<double>(raw[iIdx]);
                        const double mag = std::hypot(re, im) / 128.0;
                        if (mag > peakMag) peakMag = mag;
                    }
                }
                const double db = 20.0 * std::log10(std::max(1e-5, peakMag));
                out[static_cast<size_t>(binIdx)] = static_cast<jfloat>(std::clamp(db, -90.0, 0.0));
            }
        }
    }

    jfloatArray result = env->NewFloatArray(safeBins);
    if (result != nullptr) {
        env->SetFloatArrayRegion(result, 0, safeBins, out.data());
    }
    return result;
}
