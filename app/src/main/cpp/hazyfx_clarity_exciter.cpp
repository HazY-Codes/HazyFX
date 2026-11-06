// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 Psychoacoustic Harmonic Clarity Exciter (ViPER Clarity) [v1.3.0-r18]
// Grounded in ViPER4Android FX Redesign (ViperFX-RE):
// High-pass filters signal above 3.2 kHz, applies asymmetric soft-knee tanh harmonic excitation,
// and mixes the upper-harmonic air band back prior to brickwall limiting.

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <numbers>

namespace dsp::hazy::fx {

// Clarity Mode IDs:
// 0 = NATURAL_CLARITY (Gentle odd/even harmonic air above 3.2 kHz)
// 1 = OZONE_PLUS (Tube-style asymmetric warm upper-harmonic sheen above 2.8 kHz)
// 2 = XHIFI_TRANSIENT (Transient-weighted high-frequency micro-detail restoration above 3.6 kHz)
inline void processClarityExciterStereoInterleaved(
    const float* inInterleaved,
    float* outInterleaved,
    std::size_t frameCount,
    int clarityModeId,
    double clarityGainDb,
    double sampleRate
) noexcept {
    if (inInterleaved == nullptr || outInterleaved == nullptr || frameCount == 0) {
        return;
    }

    const double safeSr = std::clamp(sampleRate, 8000.0, 384000.0);
    const double safeGainDb = std::clamp(clarityGainDb, 0.0, 15.0);
    const double drive = std::pow(10.0, safeGainDb / 20.0);
    const double mixGain = (drive - 1.0) * 0.48;

    double hpCutoffHz = 3200.0;
    double asymmetryBias = 0.08;
    switch (clarityModeId) {
        case 1: // OZONE_PLUS
            hpCutoffHz = 2800.0;
            asymmetryBias = 0.14;
            break;
        case 2: // XHIFI_TRANSIENT
            hpCutoffHz = 3600.0;
            asymmetryBias = 0.05;
            break;
        case 0:
        default: // NATURAL_CLARITY
            hpCutoffHz = 3200.0;
            asymmetryBias = 0.08;
            break;
    }

    const double rc = 1.0 / (2.0 * std::numbers::pi_v<double> * hpCutoffHz);
    const double dt = 1.0 / safeSr;
    const double alphaHp = rc / (rc + dt);

    double prevInL = 0.0, prevInR = 0.0;
    double hpL = 0.0, hpR = 0.0;
    const double biasNorm = std::tanh(asymmetryBias);

    for (std::size_t i = 0; i < frameCount; ++i) {
        const double inL = static_cast<double>(inInterleaved[2 * i]);
        const double inR = static_cast<double>(inInterleaved[2 * i + 1]);

        hpL = alphaHp * (hpL + inL - prevInL);
        hpR = alphaHp * (hpR + inR - prevInR);
        prevInL = inL;
        prevInR = inR;

        // Asymmetric soft-knee hyperbolic tangent harmonic generator
        const double excitedL = std::tanh(drive * hpL + asymmetryBias) - biasNorm;
        const double excitedR = std::tanh(drive * hpR + asymmetryBias) - biasNorm;

        const double outL = std::clamp(inL + mixGain * excitedL, -1.0, 1.0);
        const double outR = std::clamp(inR + mixGain * excitedR, -1.0, 1.0);

        outInterleaved[2 * i] = static_cast<float>(outL);
        outInterleaved[2 * i + 1] = static_cast<float>(outR);
    }
}

} // namespace dsp::hazy::fx
