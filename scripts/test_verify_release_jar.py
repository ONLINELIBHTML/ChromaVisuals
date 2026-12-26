#!/usr/bin/env python3
"""Unit tests for release JAR package validation (no Java or network)."""
import io
import json
import unittest
import zipfile
from pathlib import Path

import verify_release_jar as verify


VERSION = "1.0.0-test"
MINECRAFT = "26.1.2"
CLASS_25_HEADER = b"\xca\xfe\xba\xbe\x00\x00\x00\x45\x00\x01"
MIXIN = verify.MOD + "client/mixin/TestMixin.class"


def make_zip(entries):
    target = io.BytesIO()
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, value in entries.items():
            archive.writestr(name, value)
    target.seek(0)
    return target


def fixture():
    entries = {name: b"placeholder resource" for name in verify.REQUIRED_RESOURCES}
    root = Path(__file__).resolve().parents[1] / "src/main/resources"
    entries.update({name: (root / name).read_bytes() for name in verify.JLAYER_MATERIALS})
    entries.update({name: CLASS_25_HEADER for name in verify.REQUIRED_CLASSES})
    entries[MIXIN] = CLASS_25_HEADER
    entries["fabric.mod.json"] = json.dumps({
        "schemaVersion": 1,
        "id": "chromavisuals",
        "version": VERSION,
        "environment": "client",
        "license": "LicenseRef-All-Rights-Reserved",
        "icon": verify.ASSETS + "icon.png",
        "depends": {
            "minecraft": "~" + MINECRAFT, "java": ">=25",
            "fabricloader": ">=0.19.5", "fabric-api": "*",
        },
        "entrypoints": {"client": [verify.MAIN_ENTRYPOINT]},
        "mixins": ["chromavisuals.mixins.json"],
        "jars": [{"file": verify.JLAYER}],
    }).encode()
    entries["chromavisuals.mixins.json"] = json.dumps({
        "package": "net.developer.chromavisuals.client.mixin",
        "compatibilityLevel": "JAVA_25",
        "client": ["TestMixin"],
    }).encode()
    entries[verify.JLAYER] = make_zip({
        "javazoom/jl/decoder/Decoder.class": b"decoder"
    }).getvalue()
    return entries


class ReleaseJarChecks(unittest.TestCase):
    def check(self, entries):
        verify.verify_jar(make_zip(entries), VERSION, MINECRAFT)

    def edit_metadata(self, entries, **updates):
        metadata = json.loads(entries["fabric.mod.json"])
        metadata.update(updates)
        entries["fabric.mod.json"] = json.dumps(metadata).encode()

    def test_valid_structure(self):
        self.check(fixture())

    def test_missing_jlayer_notice_rejected(self):
        entries = fixture()
        del entries[verify.JLAYER_NOTICES + "NOTICE.txt"]
        with self.assertRaisesRegex(verify.VerificationError, "Missing file: .*NOTICE.txt"):
            self.check(entries)

    def test_modified_jlayer_material_rejected(self):
        for name in verify.JLAYER_MATERIALS:
            with self.subTest(name=name):
                entries = fixture()
                entries[name] += b"changed"
                with self.assertRaisesRegex(verify.VerificationError, "Changed JLayer material"):
                    self.check(entries)

    def test_sources_only_rejected(self):
        entries = fixture()
        for name in list(entries):
            if name.endswith(".class"):
                entries[name.replace(".class", ".java")] = entries.pop(name)
        with self.assertRaisesRegex(verify.VerificationError, "Missing file: .*class"):
            self.check(entries)

    def test_version_mismatch_rejected(self):
        entries = fixture()
        self.edit_metadata(entries, version="1.0.0-stale")
        with self.assertRaisesRegex(verify.VerificationError, "Expected mod version"):
            self.check(entries)

    def test_unexpanded_metadata_rejected(self):
        entries = fixture()
        self.edit_metadata(entries, version="${version}")
        with self.assertRaisesRegex(verify.VerificationError, "Expected mod version"):
            self.check(entries)

    def test_wrong_game_rejected(self):
        entries = fixture()
        metadata = json.loads(entries["fabric.mod.json"])
        metadata["depends"]["minecraft"] = "~1.21.11"
        entries["fabric.mod.json"] = json.dumps(metadata).encode()
        with self.assertRaisesRegex(verify.VerificationError, "Minecraft compatibility"):
            self.check(entries)

    def test_missing_shader_rejected(self):
        entries = fixture()
        del entries[verify.ASSETS + "shaders/core/worldfx.fsh"]
        with self.assertRaisesRegex(verify.VerificationError, "Missing file: .*worldfx"):
            self.check(entries)

    def test_wrong_bytecode_rejected(self):
        entries = fixture()
        entries[verify.REQUIRED_CLASSES[0]] = b"\xca\xfe\xba\xbe\x00\x00\x00\x44\x00\x01"
        with self.assertRaisesRegex(verify.VerificationError, "Not a Java 25 class"):
            self.check(entries)

    def test_undeclared_runtime_entrypoint_rejected(self):
        entries = fixture()
        self.edit_metadata(entries, entrypoints={"client": []})
        with self.assertRaisesRegex(verify.VerificationError, "Missing client entrypoint"):
            self.check(entries)

    def test_missing_mixin_rejected(self):
        entries = fixture()
        del entries[MIXIN]
        with self.assertRaisesRegex(verify.VerificationError, "Missing file: .*TestMixin.class"):
            self.check(entries)

    def test_missing_nested_decoder_rejected(self):
        entries = fixture()
        entries[verify.JLAYER] = make_zip({"bad.class": b"bad"}).getvalue()
        with self.assertRaisesRegex(verify.VerificationError, "Missing file: .*Decoder.class"):
            self.check(entries)

    def test_corrupt_zip_rejected(self):
        with self.assertRaises(zipfile.BadZipFile):
            verify.verify_jar(io.BytesIO(b"not a JAR"), VERSION, MINECRAFT)

    def test_duplicate_zip_entry_rejected(self):
        import warnings
        target = io.BytesIO()
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with zipfile.ZipFile(target, "w") as archive:
                archive.writestr("fabric.mod.json", b"{}")
                archive.writestr("fabric.mod.json", b"{}")
        target.seek(0)
        with self.assertRaisesRegex(verify.VerificationError, "duplicate"):
            verify.verify_jar(target, VERSION, MINECRAFT)

    def test_gradle_properties(self):
        self.assertEqual(verify.properties("# comment\nversion = 1.0.0-test\nminecraft_version=26.1.2\n"),
                         (VERSION, MINECRAFT))
        with self.assertRaisesRegex(verify.VerificationError, "Duplicate property"):
            verify.properties("version=one\nversion=two\nminecraft_version=26.1.2\n")
        with self.assertRaisesRegex(verify.VerificationError, "needs version"):
            verify.properties("minecraft_version=26.1.2\n")


if __name__ == "__main__":
    unittest.main()
