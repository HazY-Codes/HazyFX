# AGENTS.md — HazyFX (`dsp.hazy.fx`) AndroidHarness Instructions (`[v1.2.0-r13]`)

## 1. Project Identity & Progressive 3-Tier Audio DSP Architecture
`HazyFX` (`dsp.hazy.fx`) is a system-wide Android audio DSP, 6-topology RBJ biquad equalizer, 10-band multiband compressor (`MBC`), and AutoEQ per-device output router licensed under `GPL-3.0-only` (grounded in Equalizer314, RootlessJamesDSP, ViPER4Android FX Redesign, and AutoEQ):
- **Tier 1 (`UID 10xxx` Direct):** AOSP `DynamicsProcessing` (`preferredFrameDuration = 21.3229 ms` at `1024` samples / `48 kHz`), 50/50 `PreEQ`/`PostEQ` gain split, 10-band soft-knee `MBC` (with single-tap Unity MBC Bypass), and `-0.2 dBFS` Brickwall Limiter.
- **Tier 2 (`UID 2000` Shizuku):** `rikka.shizuku:api:13.1.5` `AudioPlaybackCapture` with automatic zero-sleep fallback to Tier 1.
- **Tier 3 (`UID 0` Root SoundFX):** `/vendor/lib64/soundfx/libhazyfx_dsp.so` HAL attachment with automatic zero-sleep fallback to Tier 1.

## 2. Locked Toolchain & Build Commands (`benzaiten` & `shoden`)
- **Toolchain Locks:** `Gradle 9.8.2`, `AGP 9.5.0`, `Kotlin 2.4.21` (`compilerOptions` DSL), `JDK 27 (27.0.1)` toolchain (`gradle/gradle-daemon-jvm.properties` + Foojay `1.0.0`) with `JvmTarget.JVM_26` / `JavaVersion.VERSION_26` (`-Xjdk-release=26`), `SDK 36` (`minSdk = 31`, `targetSdk = 36`), `NDK r30 LTS (30.0.16248370)`, `CMake 4.4.5` (`C++23`, `CMP0212`/`CMP0157`/`CMP0195`/`CMP0215` `NEW`, `-Wl,-z,max-page-size=16384`), `Compose BOM 2026.09.00`, `aidl = false`.
- **Relocated Runtime & Controller Assets (`app/src/main/assets/`):**
  - `python3 app/src/main/assets/04_Functions_Tools/semver_manager.py --check`
  - `python3 app/src/main/assets/04_Functions_Tools/verify_hazyfx_project.py`
  - `python3 app/src/main/assets/04_Functions_Tools/debug_and_heal_github_actions.py --project-root . --mode audit`
  - `python3 app/src/main/assets/04_Functions_Tools/run_compose_preview_audit.py --project-root .`
  - `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`

## 3. Agent Stack (`00`–`21`) & HazyFX Sound Pantheon Enforcers
- **Layer A (Pre-Gate I):** `00-intake` + `yatagarasu` / `yamabiko`
- **Layer B (Gate I -> Gate II):** `01-director` + `benzaiten`, `03-brainstormer` + `koto`, `16-harness-configurator`, `20-migration-upgrader`
- **Layer C (Post-Gate II -> Gate III):** `04-themer` + `suzu`, `05-coder` + `biwa` / `taiko` / `suzu`, `06-runner` + `shoden`, `07-patcher`, `12-healer`, `13-restorer`, `14-notifier`, `17-adk-litert-architect`
- **Layer D (Gates II & III):** `02-investigator`, `08-validator` + `shishi`, `15-adb-verifier`, `18-ci-gh-debugger`, `19-compose-preview-runner`, `21-ipc-frro-bridge`
- **Layer E & F (Three-Key Ratification):** `09-auditor` & `10-arbiter` + `yamabiko`, `11-archivist` + `yatagarasu`
