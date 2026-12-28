"""Offline packaging checks (synthetic Git repo, no game, tokens or network)."""
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
import zipfile

import package_release_candidate as pack
from test_verify_release_jar import fixture, make_zip, VERSION, MINECRAFT
from verify_release_jar import VerificationError


class CandidateChecks(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name) / "repo"
        self.root.mkdir()
        self.run_git("init", "-q")
        self.put("gradle.properties", f"version={VERSION}\nminecraft_version={MINECRAFT}\n".encode())
        self.put("src/main/java/sample/Main.java", b"class Main {}\n")
        self.put("src/checks/java/sample/ExampleChecks.java", b"class ExampleChecks {}\n")
        self.put(".github/workflows/check.yml", b"name: check\n")
        self.put("gradlew", b"#!/bin/sh\n").chmod(0o755)
        self.run_git("add", ".")
        # NTFS chmod does not convey Git executable metadata; seed the real index.
        self.run_git("update-index", "--chmod=+x", "--", "gradlew")
        self.run_git("-c", "user.name=Fixture", "-c", "user.email=fixture@invalid.example",
                     "commit", "-qm", "Fixture")
        self.head = pack.clean_head(self.root)
        self.runtime = self.put(f"build/libs/ChromaVisuals-{VERSION}.jar",
                                make_zip(fixture()).getvalue())
        self.sources = self.put(f"build/libs/ChromaVisuals-{VERSION}-sources.jar",
                                make_zip({"sample/Main.java": b"class Main {}\n"}).getvalue())
        self.put("private-local-token.txt", b"synthetic untracked fixture")
        self.out = Path(self.tmp.name) / "out"

    def run_git(self, *args):
        return subprocess.check_output(["git", "-C", str(self.root), *args])

    def put(self, name, data):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    def test_bundle_matches_bytes_modes_commit_and_checksums(self):
        manifest = pack.bundle(self.root, self.out, self.head)
        self.assertEqual(manifest, json.loads((self.out / "build-manifest.json").read_text()))
        self.assertEqual(manifest["commit"], self.head)
        self.assertEqual(manifest["source_files"], 5)
        for name, fields in manifest["artifacts"].items():
            raw = (self.out / name).read_bytes()
            self.assertEqual(fields, {"bytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest()})
        sums = (self.out / "SHA256SUMS").read_text().splitlines()
        self.assertEqual(len(sums), 4)
        for line in sums:
            sha, name = line.split("  ")
            self.assertEqual(sha, pack.digest(self.out / name))
        self.assertEqual((self.out / self.runtime.name).read_bytes(), self.runtime.read_bytes())
        with zipfile.ZipFile(next(self.out.glob("*-full-source.zip"))) as z:
            self.assertNotIn("private-local-token.txt", z.namelist())
            self.assertNotIn(self.runtime.name, z.namelist())
            self.assertIn(".github/workflows/check.yml", z.namelist())
            self.assertEqual(z.getinfo("gradlew").external_attr >> 16, 0o100755)
            self.assertEqual(z.read("gradlew"), b"#!/bin/sh\n")
        with self.assertRaisesRegex(VerificationError, "Output already exists"):
            pack.bundle(self.root, self.out, self.head)

    def test_wrong_commit_rejected(self):
        with self.assertRaisesRegex(VerificationError, "expected CI commit"):
            pack.bundle(self.root, self.out, "0" * 40)
        self.assertFalse(self.out.exists())

    def test_dirty_tracked_input_rejected(self):
        self.put("gradlew", b"change\n")
        with self.assertRaisesRegex(VerificationError, "Tracked changes"):
            pack.bundle(self.root, self.out)
        self.assertFalse(self.out.exists())

    def test_stale_sources_rejected(self):
        self.sources.write_bytes(make_zip({"sample/Main.java": b"different"}).getvalue())
        with self.assertRaisesRegex(VerificationError, "Source archive bytes differ"):
            pack.bundle(self.root, self.out)
        self.assertFalse(self.out.exists())

    def test_qa_inner_class_rejected(self):
        stuff = fixture()
        stuff["sample/ExampleChecks$Inner.class"] = b"test artifact"
        self.runtime.write_bytes(make_zip(stuff).getvalue())
        with self.assertRaisesRegex(VerificationError, "Test class in runtime"):
            pack.bundle(self.root, self.out)
        self.assertFalse(self.out.exists())

    def test_source_zip_missing_entry_rejected(self):
        rows = pack.entries(self.root, self.head)
        bad = self.put("missing.zip", make_zip({"gradlew": b"#!/bin/sh\n"}).getvalue())
        with self.assertRaisesRegex(VerificationError, "file list differs"):
            pack.verify_zip(self.root, rows, bad)
