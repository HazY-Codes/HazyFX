#!/usr/bin/env python3
# [v1.1.0-r9] test(verify): path resolution and required-file checks for verify_hazyfx_project.py
# SPDX-License-Identifier: GPL-3.0-only

import os
import re
import tempfile
import unittest

import verify_hazyfx_project as v


class VerifierPathTest(unittest.TestCase):
    def test_project_dir_is_repo_root(self):
        self.assertTrue(os.path.isfile(os.path.join(v.PROJECT_DIR, "version.properties")))
        self.assertTrue(os.path.isfile(os.path.join(v.PROJECT_DIR, "settings.gradle.kts")))

    def test_required_files_exist(self):
        missing = [p for p in v.REQUIRED_FILES if not os.path.isfile(os.path.join(v.PROJECT_DIR, p))]
        self.assertEqual([], missing)

    def test_stale_entries_removed(self):
        self.assertNotIn("cleanup.sh", v.REQUIRED_FILES)
        self.assertNotIn("gradle/wrapper/gradle-wrapper.jar", v.REQUIRED_FILES)
        self.assertFalse([p for p in v.REQUIRED_FILES if p.startswith("04_Functions_Tools/")])

    def test_toolchain_alignment(self):
        errors = []
        v.verify_toolchain_alignment(errors)
        self.assertEqual([], errors)

    def test_find_project_root_from_nested_dir(self):
        with tempfile.TemporaryDirectory() as tmp:
            for name in ("version.properties", "settings.gradle.kts"):
                open(os.path.join(tmp, name), "w").close()
            nested = os.path.join(tmp, "a", "b")
            os.makedirs(nested)
            self.assertEqual(os.path.abspath(tmp), v.find_project_root(nested))

    def test_find_project_root_missing_raises(self):
        with tempfile.TemporaryDirectory() as tmp:
            with self.assertRaises(RuntimeError):
                v.find_project_root(tmp)


class VersionAgreementTest(unittest.TestCase):
    def _read(self, rel):
        with open(os.path.join(v.PROJECT_DIR, rel), "r", encoding="utf-8") as f:
            return f.read()

    def _version_name(self):
        return re.search(r"^VERSION_NAME=(\S+)$", self._read("version.properties"), re.M).group(1)

    def test_version_name_format(self):
        name = self._version_name()
        self.assertRegex(name, r"^v\d+\.\d+\.\d+-r\d+$")
        props = dict(
            ln.strip().split("=", 1)
            for ln in self._read("version.properties").splitlines()
            if "=" in ln and not ln.startswith("#")
        )
        self.assertEqual(
            f"v{props['VERSION_MAJOR']}.{props['VERSION_MINOR']}.{props['VERSION_PATCH']}-r{props['VERSION_REVISION']}",
            name,
        )
        self.assertEqual(props["VERSION_REVISION"], props["VERSION_CODE"])

    def test_hardcoded_versions_match(self):
        name = self._version_name()
        base = "app/src/main/kotlin/dsp/hazy/fx/"
        self.assertIn(f'semanticVersion: String = "{name}"', self._read(base + "model/EqModels.kt"))
        self.assertIn(f'FALLBACK_ENGINE_VERSION = "{name}"', self._read(base + "dsp/NativeBiquadBridge.kt"))

    def test_python_tool_defaults_match(self):
        import semver_manager as s
        name = self._version_name()
        self.assertEqual(name, s.read_version_props()["VERSION_NAME"])
        self.assertEqual(f"[{name}]", v.load_active_version_tag())

    def test_releaserc_and_workflow_formats(self):
        name = self._version_name()
        rev = name.split("-")[-1]
        self.assertIn('"v${version}-' + rev + '"', self._read(".releaserc.json"))
        release = self._read(".github/workflows/release.yml")
        self.assertEqual({name}, set(re.findall(r"v\d+\.\d+\.\d+-r\d+", release)))
        self.assertIn(f"default: '{name}'", release)


if __name__ == "__main__":
    unittest.main()
