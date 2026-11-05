#!/usr/bin/env python3
# [v1.1.0-r9] build(semver): pure-function Dynamic Semantic Versioning controller for HazyFX (05-coder / 06-runner)
# SPDX-License-Identifier: GPL-3.0-only

import argparse
import json
import os
import re
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.abspath(os.path.join(SCRIPT_DIR, *([os.pardir] * 5)))
VERSION_FILE = os.path.join(PROJECT_ROOT, "version.properties")
COMMIT_MSG_OUT = os.path.join(PROJECT_ROOT, "COMMIT_MESSAGE.txt")

HEADER_EXTENSIONS = (".kt", ".kts", ".cpp", ".xml", ".py", ".toml", ".pro")
COMMIT_REGEX = re.compile(
    r"^\[v(\d+)\.(\d+)\.(\d+)-r(\d+)\]\s+(feat|fix|build|ci|docs|refactor|test|perf|chore)\(([a-z0-9_-]+)\):\s+(.+)$"
)


def read_version_props():
    props = {
        "VERSION_MAJOR": "1",
        "VERSION_MINOR": "1",
        "VERSION_PATCH": "0",
        "VERSION_REVISION": "9",
        "VERSION_NAME": "v1.1.0-r9",
        "VERSION_CODE": "9",
    }
    if os.path.isfile(VERSION_FILE):
        with open(VERSION_FILE, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith("#") or "=" not in line:
                    continue
                k, v = line.split("=", 1)
                props[k.strip()] = v.strip()
    return props


def write_version_props(major: int, minor: int, patch: int, rev: int):
    version_name = f"v{major}.{minor}.{patch}-r{rev}"
    content = (
        f"# [{version_name}] HazyFX (dsp.hazy.fx) Dynamic Semantic Versioning Properties\n"
        f"# SPDX-License-Identifier: GPL-3.0-only\n"
        f"VERSION_MAJOR={major}\n"
        f"VERSION_MINOR={minor}\n"
        f"VERSION_PATCH={patch}\n"
        f"VERSION_REVISION={rev}\n"
        f"VERSION_NAME={version_name}\n"
        f"VERSION_CODE={rev}\n"
    )
    with open(VERSION_FILE, "w", encoding="utf-8") as f:
        f.write(content)
    return version_name


def sync_file_headers(target_tag: str):
    tag_pattern = re.compile(r"\[v\d+\.\d+\.\d+-r\d+\]")
    updated_count = 0
    for root, dirs, files in os.walk(PROJECT_ROOT):
        dirs[:] = [d for d in dirs if d not in (".git", ".gradle", "build", ".cxx")]
        for fname in files:
            if not fname.endswith(HEADER_EXTENSIONS):
                continue
            fpath = os.path.join(root, fname)
            with open(fpath, "r", encoding="utf-8") as f:
                text = f.read()
            lines = text.splitlines(keepends=True)
            changed = False
            for idx in range(min(5, len(lines))):
                if tag_pattern.search(lines[idx]):
                    new_line = tag_pattern.sub(f"[{target_tag}]", lines[idx])
                    if new_line != lines[idx]:
                        lines[idx] = new_line
                        changed = True
            if changed:
                with open(fpath, "w", encoding="utf-8") as f:
                    f.writelines(lines)
                updated_count += 1
    return updated_count


def cmd_status():
    props = read_version_props()
    print(json.dumps(props, indent=2))
    return 0


def cmd_bump(args):
    props = read_version_props()
    major = int(props["VERSION_MAJOR"])
    minor = int(props["VERSION_MINOR"])
    patch = int(props["VERSION_PATCH"])
    rev = int(props["VERSION_REVISION"])

    if args.level == "major":
        major += 1
        minor = 0
        patch = 0
    elif args.level == "minor":
        minor += 1
        patch = 0
    elif args.level == "patch":
        patch += 1

    rev = args.rev if args.rev is not None else (rev + 1)
    if args.major is not None:
        major = args.major
    if args.minor is not None:
        minor = args.minor
    if args.patch is not None:
        patch = args.patch

    version_name = write_version_props(major, minor, patch, rev)
    synced = 0
    if args.sync_headers:
        synced = sync_file_headers(version_name)

    header = f"[{version_name}] {args.type}({args.scope}): {args.subject}"
    with open(COMMIT_MSG_OUT, "w", encoding="utf-8") as f:
        f.write(header + "\n")

    print(
        json.dumps(
            {
                "version_name": version_name,
                "version_code": rev,
                "commit_header": header,
                "synced_files": synced,
            },
            indent=2,
        )
    )
    return 0


def cmd_validate_commit(args):
    msg = args.message.strip().splitlines()[0] if args.message else ""
    if not COMMIT_REGEX.match(msg):
        print(f"INVALID_COMMIT_HEADER: {msg}", file=sys.stderr)
        return 1
    print(f"VALID_COMMIT_HEADER: {msg}")
    return 0


def main():
    parser = argparse.ArgumentParser(description="HazyFX Dynamic Semantic Version Controller")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("status")

    bump_p = sub.add_parser("bump")
    bump_p.add_argument("--level", choices=["major", "minor", "patch", "rev"], default="rev")
    bump_p.add_argument("--major", type=int, default=None)
    bump_p.add_argument("--minor", type=int, default=None)
    bump_p.add_argument("--patch", type=int, default=None)
    bump_p.add_argument("--rev", type=int, default=None)
    bump_p.add_argument("--type", default="feat")
    bump_p.add_argument("--scope", default="ui")
    bump_p.add_argument("--subject", default="update HazyFX")
    bump_p.add_argument("--sync-headers", action="store_true")

    val_p = sub.add_parser("validate-commit")
    val_p.add_argument("--message", required=True)

    args = parser.parse_args()
    if args.command == "status":
        sys.exit(cmd_status())
    elif args.command == "bump":
        sys.exit(cmd_bump(args))
    elif args.command == "validate-commit":
        sys.exit(cmd_validate_commit(args))


if __name__ == "__main__":
    main()
