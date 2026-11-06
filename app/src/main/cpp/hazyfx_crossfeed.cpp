// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 BS2B Binaural Crossfeed Engine [v1.2.0-r14]
// Grounded in Bauer Stereophonic-to-Binaural DSP & RootlessJamesDSP Tier 2 Architecture.

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <numbers>

namespace dsp::hazy::fx {

struct Bs2bCoeffs {
    double loB0{0.0};
    double loA1{0.0};
    double hiB0{1.0};
    double hiB1{0.0};
    double hiA1{0.0};
};

// Profile IDs:
// 0 = DEFAULT (700 Hz, 4.5 dB)
// 1 = CHU_MOY (700 Hz, 6.0 dB)
// 2 = JAN_MEIER (650 Hz, 9.5 dB)
inline Bs2bCoeffs computeBs2bCoeffs(int profileId, double sampleRate) noexcept {
    const double safeSr = std::clamp(sampleRate, 8000.0, 384000.0);
    double cutFreqHz = 700.0;
    double feedLevelDb = 4.5;

    switch (profileId) {
        case 1: // Chu Moy
            cutFreqHz = 700.0;
            feedLevelDb = 6.0;
            break;
        case 2: // Jan Meier
            cutFreqHz = 650.0;
            feedLevelDb = 9.5;
            break;
        case 0:
        default: // Default BS2B
            cutFreqHz = 700.0;
            feedLevelDb = 4.5;
            break;
    }

    // Crossfeed attenuation factor in linear amplitude (-feedLevelDb)
    const double g = std::pow(10.0, -feedLevelDb / 20.0);
    // Single-pole low-pass filter for opposite-ear delayed feed
    const double x = std::exp(-2.0 * std::numbers::pi_v<double> * cutFreqHz / safeSr);
    const double loB0 = g * (1.0 - x);
    const double loA1 = x;

    // Complementary high-boost direct path filter to maintain flat power response
    const double gDirect = 1.0 - g * 0.35;
    const double hiB0 = 1.0;
    const double hiB1 = -x * gDirect;
    const double hiA1 = x;

    return Bs2bCoeffs{loB0, loA1, hiB0, hiB1, hiA1};
}

inline void processBs2bStereoInterleaved(
    const float* inInterleaved,
    float* outInterleaved,
    std::size_t frameCount,
    int profileId,
    double sampleRate
) noexcept {
    if (inInterleaved == nullptr || outInterleaved == nullptr || frameCount == 0) {
        return;
    }
    const Bs2bCoeffs c = computeBs2bCoeffs(profileId, sampleRate);
    double loStateL = 0.0;
    double loStateR = 0.0;
    double hiPrevInL = 0.0;
    double hiPrevInR = 0.0;
    double hiStateL = 0.0;
    double hiStateR = 0.0;

    for (std::size_t i = 0; i < frameCount; ++i) {
        const double inL = static_cast<double>(inInterleaved[2 * i]);
        const double inR = static_cast<double>(inInterleaved[2 * i + 1]);

        // Low-pass crossfeed filter per channel
        loStateL = c.loB0 * inL + c.loA1 * loStateL;
        loStateR = c.loB0 * inR + c.loA1 * loStateR;

        // Direct path high-shelf compensation
        hiStateL = c.hiB0 * inL + c.hiB1 * hiPrevInL + c.hiA1 * hiStateL * 0.15;
        hiStateR = c.hiB0 * inR + c.hiB1 * hiPrevInR + c.hiA1 * hiStateR * 0.15;
        hiPrevInL = inL;
        hiPrevInR = inR;

        const double outL = std::clamp(hiStateL + loStateR, -1.0, 1.0);
        const double outR = std::clamp(hiStateR + loStateL, -1.0, 1.0);

        outInterleaved[2 * i] = static_cast<float>(outL);
        outInterleaved[2 * i + 1] = static_cast<float>(outR);
    }
}

} // namespace dsp::hazy::fx
