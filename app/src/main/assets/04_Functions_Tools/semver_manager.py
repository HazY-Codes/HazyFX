#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""
HazyFX (dsp.hazy.fx) Dynamic Semantic Versioning Pure-Function Controller [v1.2.0-r13].
Manages version.properties, validates [v<MAJOR>.<MINOR>.<PATCH>-r<REV>] commit headers,
and synchronizes version tags across Gradle and CMake.
"""

import argparse
import json
import re
import sys
from pathlib import Path

COMMIT_REGEX = re.compile(
    r"^\[v(\d+)\.(\d+)\.(\d+)-r(\d+)\]\s+(feat|fix|build|ci|docs|refactor|test|chore)\([a-z0-9_-]+\):\s+.+"
)


def find_repo_root() -> Path:
    here = Path(__file__).resolve()
    for parent in [here.parent, *here.parents]:
        if (parent / "version.properties").exists() and (parent / "settings.gradle.kts").exists():
            return parent
    return Path.cwd().resolve()


def read_version_props(root: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    vp = root / "version.properties"
    if not vp.exists():
        return props
    for line in vp.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def main() -> int:
    parser = argparse.ArgumentParser(description="HazyFX SemVer Manager")
    parser.add_argument("action", nargs="?", default="status", choices=["status", "bump", "check"])
    parser.add_argument("--check", action="store_true", help="Verify version.properties consistency")
    parser.add_argument("--validate-commit-file", default="", help="Validate commit message file")
    args = parser.parse_args()

    root = find_repo_root()
    props = read_version_props(root)
    version_name = props.get("VERSION_NAME", "")
    version_code = props.get("VERSION_CODE", "")
    version_rev = props.get("VERSION_REVISION", "")

    if args.validate_commit_file:
        msg = Path(args.validate_commit_file).read_text(encoding="utf-8").strip().splitlines()[0]
        if not COMMIT_REGEX.match(msg):
            print(f"ERROR: Invalid HazyFX commit header: {msg}", file=sys.stderr)
            return 1
        print(f"Commit header valid: {msg}")
        return 0

    expected_tag = f"v{props.get('VERSION_MAJOR', '1')}.{props.get('VERSION_MINOR', '1')}.{props.get('VERSION_PATCH', '0')}-r{version_rev}"
    consistent = (version_name == expected_tag) and (version_code == version_rev)
    payload = {
        "project": "HazyFX",
        "namespace": "dsp.hazy.fx",
        "version_name": version_name,
        "version_code": int(version_code) if version_code.isdigit() else 0,
        "expected_tag": expected_tag,
        "consistent": consistent,
    }
    print(json.dumps(payload, indent=2))
    return 0 if consistent else 1


if __name__ == "__main__":
    sys.exit(main())
