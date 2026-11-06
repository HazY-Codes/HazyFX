#!/usr/bin/env python3
"""
21-ipc-frro-bridge: Verifies Zero-AIDL boundaries, zero Thread.sleep timers in IPC bridges,
and zero temporary APK/XML disk writes in FabricatedOverlay compilers.
"""

import argparse
import json
import sys
from pathlib import Path


def audit_ipc(root: Path) -> dict:
    violations: list[str] = []
    aidl_files = list(root.glob("**/src/**/*.aidl"))
    zero_aidl = len(aidl_files) == 0
    if not zero_aidl:
        violations.append(f"Found forbidden .aidl files: {[str(p.relative_to(root)) for p in aidl_files]}")

    zero_sleep = True
    temp_disk_free = True

    for kt in root.glob("**/src/main/**/*.kt"):
        text = kt.read_text(encoding="utf-8", errors="replace")
        if "Thread.sleep(" in text:
            zero_sleep = False
            violations.append(f"{kt.relative_to(root)}: Contains forbidden Thread.sleep() call.")
        if "FabricatedOverlay" in text and ("createTempFile" in text or ".apk" in text):
            temp_disk_free = False
            violations.append(f"{kt.relative_to(root)}: FabricatedOverlay compiler must be in-memory with zero temp file writes.")

    passed = zero_aidl and zero_sleep and temp_disk_free
    return {
        "zero_aidl_verified": zero_aidl,
        "zero_sleep_verified": zero_sleep,
        "temp_disk_writes_free": temp_disk_free,
        "violations": violations,
        "verdict": "PASS" if passed else "FAIL",
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="21-ipc-frro-bridge boundary verifier")
    parser.add_argument("--project-root", default=".", help="Path to Android repository root")
    args = parser.parse_args()
    report = audit_ipc(Path(args.project_root).resolve())
    print(json.dumps(report, indent=2))
    return 0 if report["verdict"] == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
