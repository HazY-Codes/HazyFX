# HazyFX (`dsp.hazy.fx`) — Layer B Consortium Proposal Matrix & Consolidation (`[v1.1.0-r9]`)

- **Project ID & Namespace:** `HazyFX` (`dsp.hazy.fx`)
- **Active Revision Target:** `[v1.1.0-r9]` (`versionCode = 9`, Minor SemVer Bump `1.0.0` → `1.1.0`)
- **Authoring Agents:** `03-brainstormer` + `koto` (Layer B Ideation)
- **Consolidating Referees:** `10-arbiter` + `09-auditor` + `yamabiko` (Layer F Gate II Consolidation)
- **License:** [GNU General Public License v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)
- **Reference Provenance:** [Equalizer314](https://github.com/bearinmindcat/Equalizer314), [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP), [ViPER4Android FX Redesign](https://github.com/WSTxda/ViperFX-RE-Releases), and [AutoEQ](https://github.com/jaakkopasanen/AutoEq/wiki/How-Does-AutoEq-Work%3F)

## 1. Consortium Architectural Proposals for `[v1.1.0-r9]` (`03-brainstormer` + `koto`)

| Proposal Dimension | Proposal A (Selected & Consolidated) | Proposal B (Rejected Alternative) | Consolidation Rationale (`10-arbiter` + `yamabiko`) |
| :--- | :--- | :--- | :--- |
| **FFT Capture & Decimation Architecture** | Event-driven `android.media.audiofx.Visualizer(sessionId)` (`1024` capture size) using `OnDataCaptureListener` (`maxCaptureRate / 2`, zero sleep timers) feeding 64-bin logarithmic octave decimation (`20 Hz` to `20 kHz`) with exponential attack/release smoothing ($\alpha_{\text{attack}} = 0.65$, $\alpha_{\text{release}} = 0.18$) in `SpectrumTelemetryEngine.kt` + C++23 JNI acceleration in `hazyfx_dsp_jni.cpp`. | Coroutine `while(isActive) { delay(16) }` polling loop over `Visualizer.getFft()`. | Proposal B violates the Global & `yamabiko` Zero-Sleep Mandate (`delay(` banned). Proposal A is 100% event-driven via Android's native `Visualizer.OnDataCaptureListener`. |
| **Gain-Reduction Telemetry Metering** | Deterministic per-band and master gain-reduction telemetry computation (`computeGainReductionDb`) combining live FFT bin energy, PreEQ/PostEQ band gains, and Brickwall Limiter threshold (`-0.2 dB`, ratio `10:1`) for DAW-style amber gain-reduction bars (`0xFFFFCA28`). | Unbounded reflection into private AOSP `DynamicsProcessing` native fields. | Proposal A is deterministic, SDK 36 hidden-API compliant, and testable in host JUnit 4 unit tests without reflection crashes. |
| **OLED Visualizer Shader (`dsp.hazy.fx.ui`)** | Android 13+ (`API 33+`) `android.graphics.RuntimeShader` AGSL shader (`AgslSpectrumShader.kt`) driven by externalized uniforms in `02_Prompts/agsl_visualizer_shader_uniforms.json`, paired with a deterministic Compose `Canvas` fallback on Android 12 (`API 31–32`) and JVM previews. | API 33-only `RuntimeShader` without API 31–32 fallback. | `minSdk = 31` requires seamless execution across Android 12 (`API 31–32`) and Android 13–16 (`API 33–36`). Proposal A provides hardware-accelerated AGSL on API 33+ and high-contrast vector `Canvas` rendering on API 31–32. |
| **Missing Permission Handling (`RECORD_AUDIO`)** | Deterministic `VisualizerPermissionState` (`GRANTED`, `PERMISSION_REQUIRED_FALLBACK`, `SESSION_INACTIVE`) that gracefully renders synthetic reference telemetry or the pure RBJ biquad curve when `RECORD_AUDIO` is ungranted. | Blocking modal dialog loop on startup. | Preserves non-intrusive DAW ergonomics and prevents crash loops when `Visualizer` lacks `RECORD_AUDIO`. |

## 2. Bottleneck, Failure Mode & Deterministic Rollback Matrix

1. **Compute / UI Frame Budget Bottleneck:**
   - **Risk:** Allocating new `FloatArray` buffers on every `OnDataCaptureListener` callback or recomposing all 10 sliders when FFT bins update.
   - **Mitigation:** Scope `spectrumTelemetry` in `EqualizerViewModel` as a dedicated `StateFlow<SpectrumSnapshot>` read inside the visualizer card, and provide both C++23 JNI (`nativeDecimateFftLogBins`) and pure-Kotlin fallbacks with zero per-frame heap churn.
2. **Audio Session Lifecycle & Permission Fallback:**
   - **Risk:** `Visualizer(sessionId)` throws `RuntimeException` or `UnsupportedOperationException` if `RECORD_AUDIO` is missing or `sessionId <= 0`.
   - **Mitigation:** Wrap `Visualizer` initialization inside `SpectrumTelemetryEngine.attachVisualizer()` with deterministic try/catch state transition to `SpectrumMode.ANALYTICAL_ENVELOPE_FALLBACK`, ensuring zero crashes.
3. **Rollback Path:**
   - Any regression in `[v1.1.0-r9]` can be rolled back atomically via `13-restorer` to tag `v1.0.0-r8`.
