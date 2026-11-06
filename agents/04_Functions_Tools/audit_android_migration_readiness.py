#!/usr/bin/env python3
"""
20-migration-upgrader: Audits Android repositories for deprecated Gradle/Kotlin DSLs,
missing 16KB NDK page-size alignment, CMake 4.4.5 policy ordering, and legacy View APIs.
"""

import argparse
import json
import sys
from pathlib import Path


def audit_migration(root: Path) -> dict:
    actions: list[str] = []
    deprecated_kotlin = False
    cmake_16kb = True
    cmake_policies = True
    legacy_views = False

    for gradle_file in root.glob("**/build.gradle.kts"):
        text = gradle_file.read_text(encoding="utf-8", errors="replace")
        if "kotlinOptions" in text:
            deprecated_kotlin = True
            actions.append(f"{gradle_file.relative_to(root)}: Migrate deprecated 'kotlinOptions' to 'compilerOptions' DSL.")

    for cmake_file in root.glob("**/CMakeLists.txt"):
        text = cmake_file.read_text(encoding="utf-8", errors="replace")
        if "max-page-size=16384" not in text:
            cmake_16kb = False
            actions.append(f"{cmake_file.relative_to(root)}: Add '-Wl,-z,max-page-size=16384' for NDK r30 16KB ELF alignment.")
        if "CMP0215" in text and ("CMP0157" not in text or "CMP0195" not in text):
            cmake_policies = False
            actions.append(f"{cmake_file.relative_to(root)}: Set CMP0157 and CMP0195 to NEW before CMP0215.")

    for kt_file in root.glob("**/src/main/**/*.kt"):
        text = kt_file.read_text(encoding="utf-8", errors="replace")
        if "findViewById" in text:
            legacy_views = True
            actions.append(f"{kt_file.relative_to(root)}: Replace legacy 'findViewById' with Jetpack Compose state.")

    return {
        "deprecated_kotlin_options_found": deprecated_kotlin,
        "cmake_16kb_aligned": cmake_16kb,
        "cmake_policies_valid": cmake_policies,
        "legacy_view_apis_found": legacy_views,
        "migration_actions": actions,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="20-migration-upgrader readiness script")
    parser.add_argument("--project-root", default=".", help="Path to Android repository root")
    args = parser.parse_args()
    report = audit_migration(Path(args.project_root).resolve())
    print(json.dumps(report, indent=2))
    return 0 if not report["migration_actions"] else 1


if __name__ == "__main__":
    sys.exit(main())
