#!/usr/bin/env python3
# [v1.1.0-r9] test(verify): path resolution and required-file checks for verify_hazyfx_project.py
# SPDX-License-Identifier: GPL-3.0-only

import os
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


if __name__ == "__main__":
    unittest.main()
