import io
import tempfile
import unittest
import zipfile
from pathlib import Path

from verify_release_jar import VerificationError
from verify_source_jar import verify_sources


JAVA = "src/main/java/net/example/Mod.java"
RESOURCE = "src/main/resources/fabric.mod.json"
VERSION = "1.0.0-beta"
J = b"package net.example; class Mod {}"
R = b'{"version":"${version}"}'


class VerifySourceJarTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for path, contents in ((JAVA, J), (RESOURCE, R)):
            target = self.root / path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(contents)

    @staticmethod
    def archive(entries):
        output = io.BytesIO()
        with zipfile.ZipFile(output, "w") as jar:
            for name, contents in entries:
                jar.writestr(name, contents)
        output.seek(0)
        return output

    def verify(self, java=J, resource=R, extra=()):
        entries = []
        if java is not None:
            entries.append(("net/example/Mod.java", java))
        if resource is not None:
            entries.append(("fabric.mod.json", resource))
        entries += list(extra)
        return verify_sources(self.archive(entries), [JAVA, RESOURCE], VERSION, self.root)

    def test_exact(self):
        self.assertEqual(2, self.verify(extra=[("META-INF/MANIFEST.MF", b"Manifest-Version: 1.0\n")]))

    def test_known_expansion_only(self):
        self.assertEqual(2, self.verify(resource=R.replace(b"${version}", VERSION.encode())))
        with self.assertRaisesRegex(VerificationError, "bytes differ"):
            self.verify(resource=b'{"version":"old"}')

    def test_missing(self):
        with self.assertRaisesRegex(VerificationError, "Missing source archive entry"):
            self.verify(java=None)
        with self.assertRaisesRegex(VerificationError, "Missing source archive entry"):
            self.verify(resource=None)

    def test_extra(self):
        with self.assertRaisesRegex(VerificationError, "Unexpected source archive files"):
            self.verify(extra=[("net/example/Untracked.java", J)])

    def test_different(self):
        with self.assertRaisesRegex(VerificationError, "bytes differ"):
            self.verify(java=J + b"\n")


if __name__ == "__main__":
    unittest.main()
