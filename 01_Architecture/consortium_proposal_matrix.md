---
title: HazyFX (dsp.hazy.fx) Consortium Proposal & Bottleneck Assessment Matrix
owner_agent: "[[03-brainstormer]]"
consolidator: "[[10-arbiter]]"
project_id: HazyFX
namespace: dsp.hazy.fx
license: GPL-3.0-only
---

# Consortium Proposal & Bottleneck Assessment Matrix (`03-brainstormer` -> `10-arbiter`)

## 1. Progressive 3-Tier Audio DSP Architecture Matrix

| Dimension | Tier 1: Standard Rootless (Milestone 1 Active) | Tier 2: Shizuku Rootless Capture (Milestone 2 Scaffold) | Tier 3: Root Native SoundFX (Milestone 3 Scaffold) | Empirical Reference Citation (`02-investigator`) |
| :--- | :--- | :--- | :--- | :--- |
| **Android API / Hook** | `android.media.audiofx.DynamicsProcessing` (API 28+) + `AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` | `AudioPlaybackCaptureConfiguration` (`PROJECT_MEDIA` + `DUMP` via Shizuku UID 2000) | Native C++ `/vendor/lib64/soundfx/libhazyfx_dsp.so` hooking `AudioFlinger` global session `0` | [Equalizer314](https://github.com/bearinmindcat/Equalizer314), [RootlessJamesDSP Modes](https://github.com/evoeram/Loundess-PEQ-RootlessJamesDSP/blob/master/docs/PROCESSING_MODES.md), [ViperFX-RE](https://github.com/WSTxda/ViperFX-RE-Releases) |
| **DSP Stage Pipeline** | `InputGain (Preamp)` -> `PreEQ (10-Band ISO Parametric/Graphic)` -> `MBC (Static Gain/Ratio 1:1)` -> `PostEQ` -> `Limiter (Brickwall -0.1dB)` | Full C++ 64-bit Float Biquad Cascade + FIR Convolver + Crossfeed + Dynamic Bass | Full C++ 64-bit Float Biquad Cascade + FIR Convolver + ViPER Clarity/Bass in HAL thread | [RootlessJamesDSP Processing Modes](https://github.com/evoeram/Loundess-PEQ-RootlessJamesDSP/blob/master/docs/PROCESSING_MODES.md) |
| **Compute & IPC Latency** | `< 2ms` (runs inside AOSP AudioServer effect chain; zero app-side PCM ringbuffer copy) | `~15–35ms` (`AudioRecord` capture loop -> JNI C++ DSP -> `AudioTrack` playback) | `< 1.5ms` (direct in-place buffer processing inside `AudioFlinger` mixer thread) | [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) |
| **Streaming App Compatibility** | **Universal** (processes Spotify, YouTube Music, Apple Music, Tidal, local players via session ID) | Restricted by `ALLOW_CAPTURE_BY_NONE` unless app is patched or fallback to Tier 1 is triggered | **Universal** (processes all system audio streams at HAL/AudioFlinger level) | [RootlessJamesDSP README](https://github.com/timschneeb/RootlessJamesDSP) |
| **Failure Mode & Deterministic Rollback** | Session release on `ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION` + automatic `DynamicsProcessing.release()` on service stop | Automatic fallback to Tier 1 `DynamicsProcessing` if Shizuku binder dies (`IBinder.DeathRecipient`) | Magisk/KernelSU `post-fs-data.sh` bootloop guard removing overlay if `AudioFlinger` crashes | [Equalizer314](https://github.com/bearinmindcat/Equalizer314) |

## 2. Gate II Arbiter Consolidation Verdict (`10-arbiter`)

- **Selected Milestone 1 Implementation:** Implement the complete `DspEngineController` sealed interface supporting all three tiers (`Tier1DynamicsProcessing`, `Tier2ShizukuCapture`, `Tier3RootSoundFx`), with **Tier 1 (`DynamicsProcessingEngine`)** fully active and wired to:
  1. **10-Band ISO Equalizer + Preamp + Brickwall Limiter** using `android.media.audiofx.DynamicsProcessing` (`PreEQ` + `PostEQ` + `Limiter`),
  2. **EqualizerAPO Preset Parser & Exporter** (`Preamp: -X dB` and `Filter N: ON PK Fc X Hz Gain Y dB Q Z`), inspired by [Equalizer314](https://github.com/bearinmindcat/Equalizer314),
  3. **CMake 3.31.1 / NDK r29 (`29.0.14206865`) Native C++ Biquad Engine (`libhazyfx_dsp.so`)** ready for Tier 2/3 PCM processing and real-time frequency-response magnitude calculation for the UI curve,
  4. **Jetpack Compose Material 3 Expressive OLED UI** with interactive EQ response graph, 10-band vertical sliders, preamp/limiter controls, EqualizerAPO import/export, and execution-tier switcher.
- **Zero New Facts Check:** Verified 100% compliant with `05_Memory_Telemetry/evidence_citation_packet.json` and `00_Intake_Specs/context_intent_spec.json`.
