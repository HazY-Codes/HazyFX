# HazyFX (`dsp.hazy.fx`) — Progressive 3-Tier Android Equalizer, 10-Band MBC & AutoEQ Suite (`[v1.2.0-r13]`)

- **License:** [GNU GPL v3.0 (`GPL-3.0-only`)](https://choosealicense.com/licenses/gpl-3.0/)
- **Active Version:** `v1.2.0-r13` (`versionCode = 12`)
- **Toolchain:** Gradle `9.8.2`, AGP `9.5.0`, Kotlin `2.4.21`, JDK `27` (`27.0.1`) + `JVM_26` target, SDK `36` (`minSdk 31`), NDK `r30 LTS` (`30.0.16248370`), CMake `4.4.5` (`C++23`, 16 KB page alignment), Compose BOM `2026.09.00`.
- **AndroidHarness (`00`–`21` + Sound Pantheon):** Configured via `harness.json`, `AGENTS.md`, and `.harness/skills/` (`00-intake` through `21-ipc-frro-bridge` paired with `benzaiten`, `biwa`, `koto`, `shishi`, `shoden`, `suzu`, `taiko`, `yamabiko`, `yatagarasu`).

## Relocated Runtime & Verification Assets (`app/src/main/assets/`)
- `app/src/main/assets/02_Prompts/hazyfx_design_token_tree.json`
- `app/src/main/assets/02_Prompts/agsl_visualizer_shader_uniforms.json`
- `app/src/main/assets/04_Functions_Tools/semver_manager.py`
- `app/src/main/assets/04_Functions_Tools/verify_hazyfx_project.py`
- `app/src/main/assets/04_Functions_Tools/debug_and_heal_github_actions.py`
- `app/src/main/assets/04_Functions_Tools/verify_android_runtime_gate.py`
- `app/src/main/assets/04_Functions_Tools/run_compose_preview_audit.py`
- `app/src/main/assets/04_Functions_Tools/audit_android_migration_readiness.py`
- `app/src/main/assets/04_Functions_Tools/verify_ipc_and_frro_boundaries.py`
