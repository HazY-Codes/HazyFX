# HazyFX (`dsp.hazy.fx`) — Progressive 3-Tier Android Equalizer, 10-Band MBC, AutoEQ & BS2B/Convolver Suite (`[v1.2.0-r16]`)

- **License:** [GNU GPL v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)
- **Active Version:** `v1.2.0-r16` (`versionCode = 16`)
- **Toolchain:** Gradle `9.8.2`, AGP `9.5.0`, Kotlin `2.4.21`, JDK `27` (`27.0.1`) + `JVM_26` target, SDK `36` (`minSdk 31`), NDK `r30 LTS` (`30.0.16248370`), CMake `4.4.5` (`C++23`, 16 KB page alignment), Compose BOM `2026.09.00`.

## Architecture Tiers
- **Tier 1 (`UID 10xxx` Direct):** AOSP `DynamicsProcessing` 10-band ISO Equalizer, 10-band soft-knee Multiband Compressor (`MBC`), and `-0.2 dBFS` Brickwall Limiter.
- **Tier 2 (`UID 2000` Shizuku):** `AudioPlaybackCapture` with C++23 BS2B Binaural Crossfeed (`hazyfx_crossfeed.cpp`), C++23 Partitioned Overlap-Save FFT Convolver (`hazyfx_convolver.cpp`), and zero-sleep Tier 1 fallback.
- **Tier 3 (`UID 0` Root SoundFX):** `/vendor/lib64/soundfx/libhazyfx_dsp.so` HAL attachment with zero-sleep Tier 1 fallback.
