#!/usr/bin/env python3
"""Create tester deliverables from verified JARs and the exact checked-out commit.

Offline; no credentials, publication, or checkout of untrusted archives. Run after
a clean Gradle build and the existing binary + source JAR checks.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile

from verify_release_jar import properties, require, verify_jar
from verify_source_jar import verify_sources


def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args])


def clean_head(repo, expected=None):
    head = git(repo, "rev-parse", "--verify", "HEAD^{commit}").decode().strip()
    require(not expected or expected == head, "Checkout does not match expected CI commit")
    require(not git(repo, "status", "--porcelain=v1", "--untracked-files=no"),
            "Tracked changes present; build in a clean checkout")
    return head


def entries(repo, commit):
    rows = {}
    for record in git(repo, "ls-tree", "-rz", "--full-tree", commit).split(b"\0"):
        if not record:
            continue
        meta, raw = record.split(b"\t", 1)
        mode, kind, oid = meta.decode("ascii").split()
        name = raw.decode("utf-8")
        require(kind == "blob" and mode in ("100644", "100755"),
                f"Unsupported tree entry (links/submodules not packaged): {name}")
        parts = name.split("/")
        require(not any(part in ("", ".", "..") or part.casefold() == ".git" for part in parts)
                and "\\" not in name and ":" not in name, f"Unsafe ZIP path: {name!r}")
        rows[name] = (int(mode, 8), oid)
    require(rows, "Empty source tree")
    require(len({s.casefold() for s in rows}) == len(rows), "Case-colliding ZIP paths")
    return rows


def source_zip(repo, rows, path):
    # Read tracked Git objects, never the working directory (.git, secrets in
    # local files, caches, test worlds, logs, build output are not swept in).
    with zipfile.ZipFile(path, "w") as archive:
        for name, (mode, oid) in sorted(rows.items()):
            info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.create_system = 3
            info.external_attr = mode << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            archive.writestr(info, git(repo, "cat-file", "blob", oid))


def verify_zip(repo, rows, path):
    with zipfile.ZipFile(path) as archive:
        require(sorted(archive.namelist()) == sorted(rows), "Source ZIP: file list differs")
        for name, (mode, oid) in rows.items():
            require(archive.getinfo(name).external_attr >> 16 == mode, f"Incorrect mode: {name}")
            require(archive.read(name) == git(repo, "cat-file", "blob", oid),
                    f"Incorrect source bytes: {name}")


def reject_check_classes(runtime, rows):
    checks = {p.removeprefix("src/checks/java/")[:-5] for p in rows
              if p.startswith("src/checks/java/") and p.endswith(".java")}
    with zipfile.ZipFile(runtime) as archive:
        for p in archive.namelist():
            if p.endswith(".class"):
                require(p[:-6].split("$", 1)[0] not in checks, f"Test class in runtime: {p}")


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def bundle(repo, out, expected=None):
    head = clean_head(repo, expected)
    rows = entries(repo, head)
    version, mc = properties((repo / "gradle.properties").read_text(encoding="utf-8"))
    base = f"ChromaVisuals-{version}"
    runtime = repo / "build" / "libs" / (base + ".jar")
    sources = runtime.with_name(base + "-sources.jar")
    verify_jar(runtime, version, mc)
    reject_check_classes(runtime, rows)
    main = [p for p in rows if p.startswith(("src/main/java/", "src/main/resources/"))]
    verify_sources(sources, main, version, base=repo)
    require(not out.exists(), f"Output already exists: {out}; choose a fresh directory")
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".candidate-", dir=out.parent) as temp:
        target = Path(temp) / "bundle"
        target.mkdir()
        archive = target / (base + "-full-source.zip")
        source_zip(repo, rows, archive)
        verify_zip(repo, rows, archive)
        shutil.copyfile(runtime, target / runtime.name)
        shutil.copyfile(sources, target / sources.name)
        files = {p.name: {"bytes": p.stat().st_size, "sha256": digest(p)}
                 for p in sorted(target.iterdir())}
        manifest = {"schema": 1, "kind": "tester-candidate", "commit": head,
                    "version": version, "minecraft": mc, "java": 25,
                    "source_files": len(rows), "artifacts": files}
        manifest_path = target / "build-manifest.json"
        manifest_path.write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n",
                                 encoding="utf-8")
        sums = [f"{digest(p)}  {p.name}\n" for p in sorted(target.iterdir())]
        (target / "SHA256SUMS").write_text("".join(sums), encoding="utf-8")
        target.rename(out)
    return manifest


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=Path("build/candidate-bundle"))
    parser.add_argument("--expected-commit", default=os.environ.get("GITHUB_SHA"))
    args = parser.parse_args()
    try:
        result = bundle(Path.cwd(), args.out.resolve(), args.expected_commit)
        print(f"PASS: candidate {result['version']} at {result['commit']}, "
              f"{result['source_files']} exact tracked files; {args.out}")
    except (OSError, ValueError, zipfile.BadZipFile, subprocess.SubprocessError) as exc:
        sys.exit(f"FAIL: {exc}")
