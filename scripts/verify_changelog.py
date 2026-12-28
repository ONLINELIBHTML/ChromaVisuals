#!/usr/bin/env python3
"""Fail CI for stale, unordered, empty or untranslated bundled release notes."""
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
RESOURCE = "assets/chromavisuals/releases.json"
def validate(releases, version):
    def need(ok, message):
        if not ok:
            raise ValueError(message)
    need(isinstance(releases, list) and bool(releases), "missing release list")
    need(releases[0].get("version") == version, "first release must exactly match gradle.properties version")
    versions = set()
    labels = set()
    prev = None
    for row in releases:
        for field in ("version", "label"):
            need(isinstance(row.get(field), str) and row[field].strip() == row[field] and 0 < len(row[field]) <= 80, f"invalid {field}")
        need(row["version"] not in versions and row["label"] not in labels, "duplicate version/label")
        versions.add(row["version"]); labels.add(row["label"])
        # Enforce newest-first when successive versions share their numeric release series.
        m = re.fullmatch(r"(.+?)(\d+)", row["version"])
        if prev and m and prev.group(1) == m.group(1):
            need(int(prev.group(2)) > int(m.group(2)), "releases out of order")
        prev = m
        notes = row.get("entries")
        need(isinstance(notes, list) and 1 <= len(notes) <= 256, "a release must have 1–256 notes")
        for e in notes:
            for lang in ("ru", "en"):
                s = e.get(lang) if isinstance(e, dict) else None
                need(isinstance(s, str) and s == s.strip() and 0 < len(s) <= 1500 and s.isprintable(), f"invalid {lang} note")
    return True
def main():
    version = re.search(r"(?m)^version\s*=\s*(\S+)\s*$", (ROOT/"gradle.properties").read_text()).group(1)
    raw = (ROOT/"src/main/resources"/RESOURCE).read_bytes()
    validate(json.loads(raw), version)
    # The CI calls this after build; also support a simple content-only preflight locally.
    jar = ROOT / f"build/libs/ChromaVisuals-{version}.jar"
    if jar.is_file():
        with ZipFile(jar) as z:
            if z.read(RESOURCE) != raw:
                raise ValueError("packaged and source release catalogs differ")
    print(f"Changelog verified: {version} ({len(json.loads(raw))} releases)")
if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, KeyError, TypeError, AttributeError) as e:
        sys.exit(f"Changelog: {e}")
