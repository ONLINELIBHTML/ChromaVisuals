"""Fetch only the two reviewed official release files into runner temp, verifying metadata and SHA-512.
No shaderpacks, no user-supplied archives, no binary redistribution. HTTP errors fail; no retries.
"""
import hashlib
import json
import sys
import urllib.request
from pathlib import Path
from urllib.parse import urlsplit
import zipfile

DEST = Path(sys.argv[1])
DEST.mkdir(parents=True, exist_ok=True)
AGENT = {"User-Agent": "ChromaVisuals/1.0 Compatibility-QA"}
LIMIT = 48 * 1024 * 1024

class StrictRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        url = urlsplit(newurl)
        if url.scheme != "https" or url.hostname not in ("api.modrinth.com", "cdn.modrinth.com"):
            raise RuntimeError("unexpected download redirect")
        return super().redirect_request(req, fp, code, msg, headers, newurl)

opener = urllib.request.build_opener(StrictRedirect())

def get(url, limit):
    host = urlsplit(url)
    if host.scheme != "https" or host.hostname not in ("api.modrinth.com", "cdn.modrinth.com"):
        raise RuntimeError("unexpected official download host")
    with opener.open(urllib.request.Request(url, headers=AGENT), timeout=30) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise RuntimeError("oversized release payload")
    return data

def download(mod, project_id, version_id, number, pinned_sha512):
    meta = json.loads(get("https://api.modrinth.com/v2/version/" + version_id, 1024 * 1024))
    assert meta["id"] == version_id and meta["project_id"] == project_id
    assert meta["version_type"] == "release"
    assert meta["version_number"] == number, meta["version_number"]
    assert "26.1.2" in meta["game_versions"] and "fabric" in meta["loaders"], [meta["game_versions"],meta["loaders"]]
    if mod == "iris":
        required = [d for d in meta["dependencies"] if d["dependency_type"] == "required"]
        assert len(required) == 1 and required[0]["project_id"] == "AANobbMI" and required[0]["version_id"] == "tZQ3jqnf", "official Iris Sodium dependency changed"
    files = [f for f in meta["files"] if f["primary"] and f["filename"].endswith(".jar")]
    assert len(files) == 1, "official primary jar not unique"
    f = files[0]
    assert 0 < f["size"] <= LIMIT and len(f["hashes"]["sha512"]) == 128
    url = urlsplit(f["url"])
    assert url.hostname == "cdn.modrinth.com" and url.scheme == "https"
    raw = get(f["url"], LIMIT)
    assert len(raw) == f["size"], "official file length mismatch"
    sha = hashlib.sha512(raw).hexdigest()
    assert sha.lower() == f["hashes"]["sha512"].lower() == pinned_sha512, "official SHA512 mismatch"
    target = DEST / (mod + ".jar")
    target.write_bytes(raw)
    with zipfile.ZipFile(target) as jar:
        mf = json.loads(jar.read("fabric.mod.json"))
    assert mf["id"] == mod, mf["id"]
    print("CV_OFFICIAL_RELEASE", mod, "listingVersion="+number, "jarVersion="+mf["version"], "sha512="+sha,
          "requires="+json.dumps(mf.get("depends", {}),sort_keys=True), flush=True)

# Version IDs and versions from the creators' official Modrinth listings, exact MC 26.1.2 Fabric.
if sys.argv[2] == "sodium":
    download("sodium", "AANobbMI", "tZQ3jqnf", "mc26.1.2-0.9.2-fabric", "9a3cbc8111979fb2cada74d4df24867f4a8a76053b28d76796f0d1c9156cfc96c4f7d88b07072aea8d9574d46b5bc3ebf3b4d23c09c501f0089ee37681743475")
elif sys.argv[2] == "iris":
    assert (DEST / "sodium.jar").is_file(), "reuse already verified Sodium file"
    download("iris", "YL57xq9U", "sZbVsl2Q", "1.11.4+26.1-fabric", "d99b309d282edb1266dfbdfeda792beba1f808334489604818d6b298c328393dcd7eb5b28a56cea14c9cf8e4eb9c088cb2e80b228b3427a836d154a368b1bcb9")
else:
    raise RuntimeError("unexpected renderer mode")

