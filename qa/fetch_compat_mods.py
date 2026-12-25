#!/usr/bin/env python3
"""Download only reviewed, pinned official Fabric releases into an isolated test directory."""
import hashlib
import json
import sys
import time
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

# Official release pages and IDs verified for Minecraft 26.1.2.
# https://modrinth.com/mod/sodium/version/PpYtWuMk
# https://modrinth.com/mod/sodium/version/tZQ3jqnf
# https://modrinth.com/mod/iris/version/sZbVsl2Q
# Iris 1.11.4 specifically updated to Sodium 0.9.2: do not pair with 0.9.4.
PROFILES = {
    "vanilla": [],
    "sodium": [("sodium", "AANobbMI", "PpYtWuMk", "0.9.4")],
    "iris-off": [
        ("sodium", "AANobbMI", "tZQ3jqnf", "0.9.2"),
        ("iris", "YL57xq9U", "sZbVsl2Q", "1.11.4"),
    ],
}
PROFILES["iris-active"] = PROFILES["iris-off"]
MAX_SIZE = 50 * 1024 * 1024

def fetch(url, host):
    assert urllib.parse.urlsplit(url).scheme == "https"
    assert urllib.parse.urlsplit(url).hostname == host
    req = urllib.request.Request(url, headers={"User-Agent": "ONLINELIBHTML/ChromaVisuals QA (pinned mod compatibility)"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=50) as response:
                assert urllib.parse.urlsplit(response.geturl()).hostname == host, "unexpected download host"
                data = response.read(MAX_SIZE + 1)
                assert len(data) <= MAX_SIZE, "unexpectedly large release"
                return data
        except OSError:
            if attempt == 2:
                raise
            time.sleep(2**attempt)

def main():
    profile = sys.argv[1]
    output = Path("qa-mods")
    output.mkdir(exist_ok=False)  # Never use a pre-existing user/mod environment.
    report = []
    for mod_id, project_id, version_id, expected in PROFILES[profile]:
        metadata = json.loads(fetch("https://api.modrinth.com/v2/version/" + version_id, "api.modrinth.com"))
        assert metadata["id"] == version_id and metadata["project_id"] == project_id
        assert metadata["version_type"] == "release" and "fabric" in metadata["loaders"]
        assert "26.1.2" in metadata["game_versions"], metadata["game_versions"]
        primary = [entry for entry in metadata["files"] if entry["primary"] and entry["filename"].endswith(".jar")]
        assert len(primary) == 1, "ambiguous primary jar"
        file = primary[0]
        assert Path(file["filename"]).name == file["filename"]
        data = fetch(file["url"], "cdn.modrinth.com")
        assert len(data) == file["size"]
        digest = hashlib.sha512(data).hexdigest()
        assert digest == file["hashes"]["sha512"], "release checksum mismatch"
        import io
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            mod = json.loads(jar.read("fabric.mod.json"))
            assert mod["id"] == mod_id, "unexpected mod id"
            assert mod["version"] == expected or mod["version"].startswith(expected + "+"), mod["version"]
            assert mod.get("environment", "*") in ("client", "*")
        (output / file["filename"]).write_bytes(data)
        row = {"id": mod_id, "mod_version": mod["version"], "version_id": version_id,
               "sha512": digest, "filename": file["filename"], "source": file["url"]}
        print("CV_COMPAT_DOWNLOAD " + json.dumps(row), flush=True)
        report.append(row)
    Path("client-smoke-logs").mkdir(exist_ok=True)
    Path("client-smoke-logs/pinned-releases.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")

if __name__ == "__main__":
    main()
