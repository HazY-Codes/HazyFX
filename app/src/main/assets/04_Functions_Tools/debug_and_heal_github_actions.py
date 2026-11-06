#!/usr/bin/env python3
"""
18-ci-gh-debugger: Deterministic GitHub Actions & Android Build Debugger and Auto-Healer.
Audits and repairs:
1. Missing or gitignored gradle/wrapper/gradle-wrapper.jar and non-executable gradlew.
2. Broken script paths in .github/workflows/*.yml (04_Functions_Tools vs app/src/main/assets/04_Functions_Tools).
3. Unguarded chmod +x globs and banned legacy scripts (legacy-cleanup-script) in workflows.
4. CMake 4.4.x SDK directory bridging ($ANDROID_HOME/cmake/<ver>/bin/cmake + ninja).
5. Stale 7-module assertions in multi-module Android scheduled-health-check.yml after 4-module consolidation.
"""

import argparse
import json
import re
import stat
import sys
from pathlib import Path


def find_modules(root: Path) -> list[str]:
    settings = root / "settings.gradle.kts"
    if not settings.exists():
        return []
    text = settings.read_text(encoding="utf-8", errors="replace")
    return re.findall(r'include\(\s*"([^"]+)"\s*\)', text)


def detect_cmake_and_jdk(root: Path) -> tuple[str, str]:
    cmake_ver = "3.22.1"
    jdk_ver = "21"
    toml = root / "gradle/libs.versions.toml"
    if toml.exists():
        t = toml.read_text(encoding="utf-8", errors="replace")
        m_cmake = re.search(r'^cmake\s*=\s*"([^"]+)"', t, flags=re.MULTILINE)
        if m_cmake:
            cmake_ver = m_cmake.group(1)
        m_jdk = re.search(r'^jdk\s*=\s*"([^"]+)"', t, flags=re.MULTILINE)
        if m_jdk:
            jdk_ver = m_jdk.group(1)
    daemon_props = root / "gradle/gradle-daemon-jvm.properties"
    if daemon_props.exists():
        d = daemon_props.read_text(encoding="utf-8", errors="replace")
        m_tc = re.search(r"^toolchainVersion\s*=\s*(\d+)", d, flags=re.MULTILINE)
        if m_tc:
            jdk_ver = m_tc.group(1)
    return cmake_ver, jdk_ver


def audit_and_heal(root: Path, heal: bool) -> dict:
    issues: list[str] = []
    healed: list[str] = []
    modules = find_modules(root)
    cmake_ver, jdk_ver = detect_cmake_and_jdk(root)

    # 1. Check .gitignore for gradle-wrapper.jar and assets/tools negations
    gitignore = root / ".gitignore"
    if gitignore.exists():
        gi_text = gitignore.read_text(encoding="utf-8", errors="replace")
        needed_negations = [
            "!gradle/wrapper/gradle-wrapper.jar",
            "!.githooks/**",
        ]
        if (root / "app/src/main/assets/04_Functions_Tools").exists():
            needed_negations.append("!app/src/main/assets/04_Functions_Tools/**")
        elif (root / "04_Functions_Tools").exists():
            needed_negations.append("!04_Functions_Tools/**")

        missing_neg = [n for n in needed_negations if n not in gi_text]
        if missing_neg:
            issues.append(f".gitignore is missing required negations: {missing_neg}")
            if heal:
                gi_text = gi_text.rstrip() + "\n\n# CI/CD Required Negations\n" + "\n".join(missing_neg) + "\n"
                gitignore.write_text(gi_text, encoding="utf-8")
                healed.append(".gitignore")

    # 2. Check gradlew executable bit
    gradlew = root / "gradlew"
    if gradlew.exists():
        mode = gradlew.stat().st_mode
        if not (mode & stat.S_IXUSR):
            issues.append("gradlew is not marked executable.")
            if heal:
                gradlew.chmod(mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH)
                healed.append("gradlew")

    # 3. Audit .github/workflows/*.yml
    wf_dir = root / ".github/workflows"
    if wf_dir.exists():
        for wf in sorted(wf_dir.glob("*.yml")):
            text = wf.read_text(encoding="utf-8", errors="replace")
            orig_text = text

            if "legacy-cleanup-script" in text:
                issues.append(f"{wf.name}: contains banned 'legacy-cleanup-script' reference.")
                if heal:
                    text = re.sub(r".*legacy-cleanup-script.*\n?", "", text)

            # Check for unguarded chmod +x globs
            if re.search(r"chmod\s+\+x\s+04_Functions_Tools/\*", text):
                issues.append(f"{wf.name}: contains unguarded 'chmod +x 04_Functions_Tools/*' glob.")
                if heal:
                    guarded = (
                        "if [ -d 04_Functions_Tools ]; then find 04_Functions_Tools -type f \( -name '*.py' -o -name '*.sh' \) -exec chmod +x {} +; fi; "
                        "if [ -d app/src/main/assets/04_Functions_Tools ]; then find app/src/main/assets/04_Functions_Tools -type f \( -name '*.py' -o -name '*.sh' \) -exec chmod +x {} +; fi"
                    )
                    text = re.sub(r"chmod\s+\+x\s+04_Functions_Tools/\S+", guarded, text)

            # Check for hardcoded 04_Functions_Tools/ when relocated to app/src/main/assets/04_Functions_Tools/
            if (root / "app/src/main/assets/04_Functions_Tools").exists() and not (root / "04_Functions_Tools").exists():
                if "python3 04_Functions_Tools/" in text:
                    issues.append(
                        f"{wf.name}: references '04_Functions_Tools/' but scripts were relocated to 'app/src/main/assets/04_Functions_Tools/'."
                    )
                    if heal:
                        text = text.replace(
                            "python3 04_Functions_Tools/",
                            "python3 app/src/main/assets/04_Functions_Tools/",
                        )

            # Check for sdkmanager "cmake;4.4.5" or "cmake;4.4.4" trap
            if re.search(r"cmake;4\.4\.\d+", text):
                issues.append(
                    f"{wf.name}: requests 'cmake;4.4.x' from sdkmanager (Android SDK repo only hosts 3.22.1; 4.4.x must be installed via setup-cmake/pip and symlinked into $ANDROID_HOME/cmake/{cmake_ver})."
                )
                if heal:
                    text = re.sub(r"cmake;4\.4\.\d+", "cmake;3.22.1", text)

            # Check for stale 7-module check in multi-module Android when settings.gradle.kts has 4 modules
            if len(modules) == 4 and ("7-Module" in text or ":core:ipc-bridge" in text or ":legacy-module" in text):
                issues.append(
                    f"{wf.name}: checks stale 7-module matrix (:core:ipc-bridge / :legacy-module) on a consolidated 4-module repository ({modules})."
                )
                if heal:
                    text = text.replace("7-Module", "4-Module")
                    text = text.replace(":core:ipc-bridge", ":app")
                    text = text.replace(":core:compiler", ":app")
                    text = text.replace(":legacy-module", ":app")

            if heal and text != orig_text:
                wf.write_text(text, encoding="utf-8")
                healed.append(str(wf.relative_to(root)))

    status = "HEALTHY" if not issues else ("HEALED" if heal and healed else "NEEDS_MANUAL_REVIEW")
    return {
        "project_root": str(root),
        "detected_modules": modules,
        "cmake_version": cmake_ver,
        "jdk_toolchain": jdk_ver,
        "issues_found": issues,
        "healed_files": healed,
        "status": status,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="18-ci-gh-debugger diagnostic and healer script")
    parser.add_argument("--project-root", default=".", help="Path to Android repository root")
    parser.add_argument("--mode", choices=["audit", "heal"], default="audit", help="Audit only or apply fixes")
    args = parser.parse_args()

    report = audit_and_heal(Path(args.project_root).resolve(), heal=(args.mode == "heal"))
    print(json.dumps(report, indent=2))
    return 0 if report["status"] in {"HEALTHY", "HEALED"} else 1


if __name__ == "__main__":
    sys.exit(main())
