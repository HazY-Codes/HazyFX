# HazyFX (`dsp.hazy.fx`) — Episodic Failure & Self-Healing Patch Ledger (`v1.0.0-r1` to `v1.1.0-r9`)

- **Project ID & Namespace:** `HazyFX` (`dsp.hazy.fx`)
- **Maintainer Agents:** `11-archivist` (`yatagarasu`), `07-patcher` (`shoden`), `12-healer`, `13-restorer`
- **Active Ratified Version:** `[v1.1.0-r9]` (`versionCode = 9`, `48` verified repository files)
- **License:** [GNU General Public License v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)

## 1. Ratified Episodic Audit & Remediation Ledger (`r1` → `r9`)

| Revision Tag | Diagnostic Source | Root Cause Identified | Deterministic Patch / Remediation Applied | Verification Status |
| :--- | :--- | :--- | :--- | :--- |
| **`[v1.0.0-r2]`** | `08-validator` (`shishi`) & `12-healer` | Initial `[v1.0.0-r1]` baseline used pre-October 2026 toolchain versions (`Gradle 9.4.1`, `AGP 9.1.0`, `Kotlin 2.1.20`, `NDK r29`, `CMake 3.31.1`). | Upgraded `gradle/libs.versions.toml`, `app/build.gradle.kts`, and `CMakeLists.txt` to October 2026 locks (`Gradle 9.8.2`, `AGP 9.5.0`, `Kotlin 2.4.21`, `NDK 30.0.16248370`, `CMake 4.4.0 C++23`). | `PASS` (Exit `0`) |
| **`[v1.0.0-r4]`** | Audit Cycle 1 (`08-validator` + `shishi`, `07-patcher` + `shoden`) | Missing Gradle 9.8.2 wrapper distribution files and deprecated `kotlinOptions` DSL in `app/build.gradle.kts`. | Added `gradle-wrapper.properties`, `gradle-wrapper.jar`, `gradlew`, `gradlew.bat`, `.gitignore`, and migrated to Kotlin 2.4.21 `compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }`. | `PASS` (Exit `0`) |
| **`[v1.0.0-r5]`** | Audit Cycle 2 (`08-validator` + `shishi`, `07-patcher` + `shoden`) | Missing GitHub Actions CI/CD workflows and R8 keep rules for JNI / Shizuku classes. | Added `.github/workflows/build.yml`, `.github/workflows/release.yml`, and `app/proguard-rules.pro`. | `PASS` (Exit `0`) |
| **`[v1.0.0-r6]`** | Audit Cycle 3 (`08-validator` + `shishi`, `04-themer` + `suzu`) | Missing `app/src/main/res/` XML resources, adaptive OLED launcher icons, and live SemVer UI badge. | Added `strings.xml`, `themes.xml`, OLED vector adaptive icons (`ic_launcher` & `ic_launcher_round`), `backup_rules.xml`, `data_extraction_rules.xml`, and `semanticVersion` badge in `EqualizerScreen.kt`. | `PASS` (Exit `0`) |
| **`[v1.0.0-r7]`** | Audit Cycle 4 (`08-validator` + `shishi`, `07-patcher` + `taiko` + `biwa`) | Unchecked JNI array pointers/lengths in `hazyfx_dsp_jni.cpp` and variable-band EqualizerAPO import normalization gap. | Added `nullptr` guards, `std::min({lenF, lenG, lenQ})` clamping, `nativeGetEngineVersion` in `hazyfx_dsp_jni.cpp`, and `normalizeToIso10Bands()` in `EqualizerApoParser.kt`. | `PASS` (Exit `0`) |
| **`[v1.0.0-r8]`** | Audit Cycle 5 (`08-validator` + `shishi`, `09-auditor` + `yamabiko`) | Missing host JVM unit test suite and static version check in `verify_hazyfx_project.py`. | Added `HazyFxDspUnitTest.kt`, root `README.md`, and dynamic SemVer/C++23/XML verification in `04_Functions_Tools/verify_hazyfx_project.py`. | `PASS` (Exit `0`) |
| **`[v1.1.0-r9]`** | Feature Revision 9 (`04-themer` + `suzu`, `05-coder` + `biwa` + `taiko`, `06-runner` + `shoden`) | Bumped `version.properties` to `[v1.1.0-r9]` and implemented `SpectrumTelemetryEngine.kt`, `AgslSpectrumShader.kt`, C++23 `nativeDecimateFftLogBins`, and live gain-reduction metering on the first attempt with zero repair loops (`retry_count = 0`). | Verified all `48` repository files, C++23 JNI syntax, XML well-formedness, and FFT/ballistic math (`exit_code = 0`). | `PASS` (Exit `0`) |
