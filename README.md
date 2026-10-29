# HazyFX (`dsp.hazy.fx`) — Standalone Dual-Mode Android Equalizer & DSP Suite (`[v1.1.0-r9]`)

- **Active Version & Revision:** `[v1.1.0-r9]` (`versionCode = 9`, Dynamic Semantic Versioning via `version.properties` & `04_Functions_Tools/semver_manager.py`)
- **License:** [GNU General Public License v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)
- **Reference Provenance:** [Equalizer314](https://github.com/bearinmindcat/Equalizer314), [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) ([Processing Modes](https://github.com/evoeram/Loundess-PEQ-RootlessJamesDSP/blob/master/docs/PROCESSING_MODES.md)), [ViPER4Android FX Redesign (ViperFX-RE)](https://github.com/WSTxda/ViperFX-RE-Releases), and [AutoEQ](https://github.com/jaakkopasanen/AutoEq/wiki/How-Does-AutoEq-Work%3F).
- **Locked October 2026 Toolchain:** [Gradle 9.8.2](https://docs.gradle.org/current/release-notes.html), [AGP 9.5.0](https://developer.android.com/build/releases/agp-9-5-0-release-notes), [Kotlin 2.4.21](https://kotlinlang.org/docs/releases.html), [Android NDK r30 LTS (`30.0.16248370`)](https://developer.android.com/ndk/downloads), [CMake 4.4.0 (`C++23`)](https://cmake.org/cmake/help/latest/release/4.4.html), and [Compose BOM `2026.09.00`](https://developer.android.com/develop/ui/compose/bom/bom-mapping?hl=fr).

## 1. Progressive 3-Tier Audio DSP Architecture

1. **Tier 1 — Standard Rootless (`DynamicsProcessing`, Active):**
   - Zero-root session hook (`preferredFrameDuration = 21.3229 ms` at `1024` samples / `48 kHz`) with 50/50 gain splitting across `PreEQ` and `PostEQ`, static unity `MBC`, and `-0.2 dBFS` Brickwall `Limiter`.
   - **`[v1.1.0-r9]` Real-Time FFT Spectrum & Gain-Reduction Visualizer:** Attaches `android.media.audiofx.Visualizer` (`1024` samples, event-driven `OnDataCaptureListener` with zero sleep timers) to active sessions, decimating complex FFT bins into `64` logarithmic octave bins (`20 Hz` to `20 kHz`) with exponential attack/release ballistics (`alphaAttack = 0.65`, `alphaRelease = 0.18`), per-band/master compressor-limiter gain-reduction metering, and an Android 13+ (`API 33+`) AGSL `RuntimeShader` (`AgslSpectrumShader.kt`) with deterministic `Canvas` fallback on Android 12 (`API 31–32`).
2. **Tier 2 — Shizuku Rootless (`AudioPlaybackCapture`, `UID 2000`):**
   - Internal PCM capture via `rikka.shizuku:api:13.1.5` with automatic fallback to Tier 1.
3. **Tier 3 — Root `AudioFlinger` (`Native SoundFX`, `UID 0`):**
   - Global `/vendor/lib64/soundfx/libhazyfx_dsp.so` HAL hook with automatic fallback to Tier 1.
