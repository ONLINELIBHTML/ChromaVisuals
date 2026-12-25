#!/usr/bin/env python3
"""Verify that the sources JAR is an exact snapshot of the built main source tree."""
import hashlib
import subprocess
import sys
import zipfile
from pathlib import Path

from verify_release_jar import properties, require, VerificationError, zip_contents


def verify_sources(archive, source_paths, version, base=Path(".")):
    expected = {}
    for path in source_paths:
        destination = path.split("/", 3)[3]
        require(destination not in expected, f"Source path collision: {destination}")
        expected[destination] = base / path
    require(expected and any(name.endswith(".java") for name in expected), "No Java source files")
    with zipfile.ZipFile(archive) as jar:
        names = zip_contents(jar)
        for entry, path in expected.items():
            require(entry in names, f"Missing source archive entry: {entry}")
            actual, raw = jar.read(entry), path.read_bytes()
            # The only supported transformation is Gradle's documented
            # processResources expansion of the mod version placeholder.
            permitted = {raw}
            if entry == "fabric.mod.json":
                permitted.add(raw.replace(b"${version}", version.encode("utf-8")))
            require(actual in permitted, f"Source archive bytes differ: {entry}")
        # Standard manifest and directories are not source files.
        extra = {name for name in names if not name.endswith("/") and name not in expected}
        require(extra <= {"META-INF/MANIFEST.MF"}, f"Unexpected source archive files: {sorted(extra)}")
    return len(expected)


def main():
    try:
        version, _ = properties(Path("gradle.properties").read_text(encoding="utf-8"))
        path = Path("build/libs") / f"ChromaVisuals-{version}-sources.jar"
        subprocess.run(["git", "diff", "--quiet", "HEAD", "--", "src/main/java", "src/main/resources"],
                       check=True)
        tracked = subprocess.check_output(
            ["git", "ls-files", "-z", "--", "src/main/java", "src/main/resources"]
        ).decode("utf-8").split("\0")
        count = verify_sources(path, [name for name in tracked if name], version)
        with path.open("rb") as file:
            digest = hashlib.file_digest(file, "sha256").hexdigest()
        print(f"PASS: {path.name} ({count} exact tracked sources/resources); SHA-256 {digest}")
        return 0
    except (VerificationError, OSError, ValueError, zipfile.BadZipFile, subprocess.SubprocessError) as exc:
        print(f"FAIL: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
