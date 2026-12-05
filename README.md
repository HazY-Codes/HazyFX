# HazyFX (`dsp.hazy.fx`) — Progressive 3-Tier Android Equalizer, 10-Band MBC, AutoEQ & BS2B/Convolver Suite (`[v1.3.0-r19]`)

- **License:** [GNU GPL v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)
- **Active Version:** `v1.3.0-r19` (`versionCode = 19`)
- **Toolchain:** Gradle `9.8.2`, AGP `9.5.0` (`builtInKotlin=false`, `newDsl=false`, `disableCompileSdkChecks=true`), Kotlin `2.4.21`, JDK `21 LTS` (Temurin `21`) + `JvmTarget.JVM_21` target, SDK `36` (`minSdk 31`), NDK `r30 LTS` (`30.0.16248370`), CMake `4.4.5` (`C++23`, 16 KB page alignment), Compose BOM `2025.12.00`.

## Architecture Tiers
- **Tier 1 (`UID 10xxx` Direct):** AOSP `DynamicsProcessing` 10-band ISO Equalizer, 10-band soft-knee Multiband Compressor (`MBC`), and `-0.2 dBFS` Brickwall Limiter.
- **Tier 2 (`UID 2000` Shizuku):** `AudioPlaybackCapture` with C++23 BS2B Binaural Crossfeed (`hazyfx_crossfeed.cpp`), C++23 Partitioned Overlap-Save FFT Convolver (`hazyfx_convolver.cpp`), 3-Mode Dynamic Bass (`hazyfx_dynamic_bass.cpp`), Clarity Exciter (`hazyfx_clarity_exciter.cpp`), and zero-sleep Tier 1 fallback.
- **Tier 3 (`UID 0` Root SoundFX):** `/vendor/lib64/soundfx/libhazyfx_dsp.so` HAL attachment (`UUID e7a13140-5b82-4c2b-9f33-163874900314`) with zero-sleep Tier 3 -> Tier 2 -> Tier 1 fallback cascade.
