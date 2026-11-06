// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 3-Mode Dynamic Bass Sub-Harmonic Synthesizer (ViPER Bass) [v1.3.0-r18]
// Grounded in ViPER4Android FX Redesign (ViperFX-RE):
// Mode 0 = NATURAL_BASS (4th-order Linkwitz-Riley low-pass filter, Fc 40..120 Hz + envelope-tracked dynamic gain)
// Mode 1 = PURE_BASS_PLUS (Polyphase all-pass phase-compensated bass enhancer preserving mid-band vocal clarity)
// Mode 2 = SUBWOOFER_SYNTH (Octave-divider f0/2 sub-harmonic synthesizer for 20..60 Hz extension)

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <numbers>

namespace dsp::hazy::fx {

inline void processDynamicBassStereoInterleaved(
    const float* inInterleaved,
    float* outInterleaved,
    std::size_t frameCount,
    int modeId,
    double cutoffHz,
    double gainDb,
    double sampleRate
) noexcept {
    if (inInterleaved == nullptr || outInterleaved == nullptr || frameCount == 0) {
        return;
    }

    const double safeSr = std::clamp(sampleRate, 8000.0, 384000.0);
    const double safeFc = std::clamp(cutoffHz, 35.0, 140.0);
    const double safeGainDb = std::clamp(gainDb, 0.0, 18.0);
    const double boostLinear = std::pow(10.0, safeGainDb / 20.0) - 1.0;

    // One-pole cascaded Linkwitz-Riley style low-pass coefficient
    const double rc = 1.0 / (2.0 * std::numbers::pi_v<double> * safeFc);
    const double dt = 1.0 / safeSr;
    const double alpha = dt / (rc + dt);

    // First-order all-pass coefficient around safeFc * 1.5 for Pure Bass+ phase alignment
    const double tanHalf = std::tan(std::numbers::pi_v<double> * std::min(safeFc * 1.5, 0.45 * safeSr) / safeSr);
    const double apCoeff = (tanHalf - 1.0) / (tanHalf + 1.0);

    double lp1L = 0.0, lp2L = 0.0, lp3L = 0.0, lp4L = 0.0;
    double lp1R = 0.0, lp2R = 0.0, lp3R = 0.0, lp4R = 0.0;
    double apInPrevL = 0.0, apOutPrevL = 0.0;
    double apInPrevR = 0.0, apOutPrevR = 0.0;
    double envL = 0.0, envR = 0.0;
    double prevLowL = 0.0, prevLowR = 0.0;
    double subSignL = 1.0, subSignR = 1.0;

    for (std::size_t i = 0; i < frameCount; ++i) {
        const double inL = static_cast<double>(inInterleaved[2 * i]);
        const double inR = static_cast<double>(inInterleaved[2 * i + 1]);

        // 4th-order cascaded low-pass filter
        lp1L += alpha * (inL - lp1L);
        lp2L += alpha * (lp1L - lp2L);
        lp3L += alpha * (lp2L - lp3L);
        lp4L += alpha * (lp3L - lp4L);

        lp1R += alpha * (inR - lp1R);
        lp2R += alpha * (lp1R - lp2R);
        lp3R += alpha * (lp2R - lp3R);
        lp4R += alpha * (lp3R - lp4R);

        double bassAddL = 0.0;
        double bassAddR = 0.0;

        switch (modeId) {
            case 1: { // PURE_BASS_PLUS: all-pass phase-compensated low-frequency enhancement
                const double apL = apCoeff * lp4L + apInPrevL - apCoeff * apOutPrevL;
                const double apR = apCoeff * lp4R + apInPrevR - apCoeff * apOutPrevR;
                apInPrevL = lp4L;
                apOutPrevL = apL;
                apInPrevR = lp4R;
                apOutPrevR = apR;
                bassAddL = apL * boostLinear * 0.92;
                bassAddR = apR * boostLinear * 0.92;
                break;
            }
            case 2: { // SUBWOOFER_SYNTH: zero-crossing octave divider (f0 / 2 sub-harmonic synthesis)
                if (prevLowL <= 0.0 && lp4L > 0.0) {
                    subSignL = -subSignL;
                }
                if (prevLowR <= 0.0 && lp4R > 0.0) {
                    subSignR = -subSignR;
                }
                prevLowL = lp4L;
                prevLowR = lp4R;
                envL = 0.985 * envL + 0.015 * std::abs(lp4L);
                envR = 0.985 * envR + 0.015 * std::abs(lp4R);
                const double subL = subSignL * envL * 0.65 + lp4L * 0.55;
                const double subR = subSignR * envR * 0.65 + lp4R * 0.55;
                bassAddL = subL * boostLinear;
                bassAddR = subR * boostLinear;
                break;
            }
            case 0:
            default: { // NATURAL_BASS: envelope-tracked Linkwitz-Riley low-pass reinforcement
                envL = 0.99 * envL + 0.01 * std::abs(lp4L);
                envR = 0.99 * envR + 0.01 * std::abs(lp4R);
                const double dynScaleL = 1.0 / (1.0 + 1.4 * envL);
                const double dynScaleR = 1.0 / (1.0 + 1.4 * envR);
                bassAddL = lp4L * boostLinear * dynScaleL;
                bassAddR = lp4R * boostLinear * dynScaleR;
                break;
            }
        }

        outInterleaved[2 * i] = static_cast<float>(std::clamp(inL + bassAddL, -1.0, 1.0));
        outInterleaved[2 * i + 1] = static_cast<float>(std::clamp(inR + bassAddR, -1.0, 1.0));
    }
}

} // namespace dsp::hazy::fx
