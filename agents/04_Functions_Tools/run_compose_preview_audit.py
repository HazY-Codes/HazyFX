#!/usr/bin/env python3
"""
19-compose-preview-runner: Static & Headless Jetpack Compose Lifecycle and Preview Auditor.
"""

import argparse
import json
import re
import sys
from pathlib import Path


def audit_compose(root: Path) -> dict:
    kt_files = list(root.glob("**/src/main/**/*.kt"))
    composable_files = 0
    preview_count = 0
    violations: list[str] = []
    state_ok = True
    disposable_ok = True
    agsl_ok = True

    for kt in kt_files:
        text = kt.read_text(encoding="utf-8", errors="replace")
        if "@Composable" not in text:
            continue
        composable_files += 1
        preview_count += len(re.findall(r"@Preview\b", text))

        if "DisposableEffect" in text and "onDispose" not in text:
            disposable_ok = False
            violations.append(f"{kt.name}: DisposableEffect without onDispose block.")

        if "RuntimeShader" in text and "TIRAMISU" not in text and "SDK_INT >= 33" not in text:
            agsl_ok = False
            violations.append(f"{kt.name}: Uses RuntimeShader without API 33 (TIRAMISU) version guard.")

        if "GlanceAppWidget" in text and ".first()" in text.split("provideContent")[0]:
            state_ok = False
            violations.append(f"{kt.name}: Calls .first() outside provideContent in GlanceAppWidget.")

        if "Thread.sleep" in text:
            violations.append(f"{kt.name}: Contains forbidden Thread.sleep inside UI/Composable source.")

    passed = state_ok and disposable_ok and agsl_ok and len(violations) == 0
    return {
        "composable_files_scanned": composable_files,
        "preview_count": preview_count,
        "state_hoisting_passed": state_ok,
        "disposable_cleanup_passed": disposable_ok,
        "agsl_api_guard_passed": agsl_ok,
        "violations": violations,
        "verdict": "PASS" if passed else "FAIL_ROUTE_TO_07_PATCHER",
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="19-compose-preview-runner audit script")
    parser.add_argument("--project-root", default=".", help="Path to Android repository root")
    args = parser.parse_args()
    report = audit_compose(Path(args.project_root).resolve())
    print(json.dumps(report, indent=2))
    return 0 if report["verdict"] == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
