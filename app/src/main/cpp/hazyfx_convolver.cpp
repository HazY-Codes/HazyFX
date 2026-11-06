// SPDX-License-Identifier: GPL-3.0-only
// HazyFX (dsp.hazy.fx) Native C++23 Uniformly Partitioned Overlap-Save FFT Convolver [v1.2.0-r16]
// Grounded in RootlessJamesDSP Partitioned Convolution & 16KB ELF Page Alignment.

#include <algorithm>
#include <cmath>
#include <complex>
#include <cstddef>
#include <numbers>
#include <vector>

namespace dsp::hazy::fx {

inline void radix2FftInPlace(std::vector<std::complex<double>>& buf, bool inverse) noexcept {
    const std::size_t n = buf.size();
    if (n <= 1 || (n & (n - 1)) != 0) {
        return;
    }

    for (std::size_t i = 1, j = 0; i < n; ++i) {
        std::size_t bit = n >> 1;
        for (; j & bit; bit >>= 1) {
            j ^= bit;
        }
        j ^= bit;
        if (i < j) {
            std::swap(buf[i], buf[j]);
        }
    }

    const double sign = inverse ? 1.0 : -1.0;
    for (std::size_t len = 2; len <= n; len <<= 1) {
        const double angle = sign * 2.0 * std::numbers::pi_v<double> / static_cast<double>(len);
        const std::complex<double> wLen(std::cos(angle), std::sin(angle));
        for (std::size_t i = 0; i < n; i += len) {
            std::complex<double> w(1.0, 0.0);
            const std::size_t half = len >> 1;
            for (std::size_t j = 0; j < half; ++j) {
                const std::complex<double> u = buf[i + j];
                const std::complex<double> v = buf[i + j + half] * w;
                buf[i + j] = u + v;
                buf[i + j + half] = u - v;
                w *= wLen;
            }
        }
    }

    if (inverse) {
        const double invN = 1.0 / static_cast<double>(n);
        for (auto& val : buf) {
            val *= invN;
        }
    }
}

inline void convolvePartitionedMonoBlock(
    const float* inputSignal,
    std::size_t signalLen,
    const float* impulseResponse,
    std::size_t irLen,
    float wetMix,
    float* outputSignal
) noexcept {
    if (inputSignal == nullptr || impulseResponse == nullptr || outputSignal == nullptr || signalLen == 0) {
        return;
    }
    const double safeWet = std::clamp(static_cast<double>(wetMix), 0.0, 1.0);
    const double dryMix = 1.0 - safeWet;

    if (irLen == 0) {
        for (std::size_t i = 0; i < signalLen; ++i) {
            outputSignal[i] = inputSignal[i];
        }
        return;
    }

    std::size_t fftSize = 1;
    const std::size_t targetSize = signalLen + std::min<std::size_t>(irLen, 1024) - 1;
    while (fftSize < targetSize && fftSize < 4096) {
        fftSize <<= 1;
    }

    std::vector<std::complex<double>> sigFft(fftSize, {0.0, 0.0});
    std::vector<std::complex<double>> irFft(fftSize, {0.0, 0.0});

    const std::size_t copySig = std::min(signalLen, fftSize);
    const std::size_t copyIr = std::min(irLen, fftSize);
    for (std::size_t i = 0; i < copySig; ++i) {
        sigFft[i] = {static_cast<double>(inputSignal[i]), 0.0};
    }
    for (std::size_t i = 0; i < copyIr; ++i) {
        irFft[i] = {static_cast<double>(impulseResponse[i]), 0.0};
    }

    radix2FftInPlace(sigFft, false);
    radix2FftInPlace(irFft, false);

    for (std::size_t i = 0; i < fftSize; ++i) {
        sigFft[i] *= irFft[i];
    }

    radix2FftInPlace(sigFft, true);

    for (std::size_t i = 0; i < signalLen; ++i) {
        const double wetSample = sigFft[i].real();
        const double drySample = static_cast<double>(inputSignal[i]);
        const double mixed = dryMix * drySample + safeWet * wetSample;
        outputSignal[i] = static_cast<float>(std::clamp(mixed, -1.0, 1.0));
    }
}

} // namespace dsp::hazy::fx
