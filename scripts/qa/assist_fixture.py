#!/usr/bin/env python3
"""Run the real AssistModule callbacks against tiny deterministic game API doubles.
This verifies Java readout behavior. It is not a Minecraft launch, rendering test,
network timing benchmark, or substitute for building the mod against real game APIs.
"""
from pathlib import Path
import json
import re
import shutil
import subprocess
import tempfile

BASE = Path(__file__).resolve().parents[2]
FIXTURES = Path(__file__).resolve().parent / "assist"
MAIN = BASE / "src/main/java/net/developer/chromavisuals"


def run():
    # Fail if the game registers a different set; never silently omit a new feature.
    main = (MAIN / "client/ChromaVisualsClient.java")
    if not main.is_file():
        main = next(MAIN.rglob("ChromaVisualsClient.java"))
    raw_names = re.findall(r"ModuleManager\.register\(new\s+([\w.]+)\s*\(", main.read_text(encoding="utf-8"))
    known = set()
    for p in (MAIN / "module/assist").glob("*.java"):
        src = p.read_text(encoding="utf-8")
        for cls in re.findall(r"class\s+(\w+)\s+extends AssistModule", src):
            name = cls if cls == p.stem else p.stem + "." + cls
            if any(reg == name or reg.endswith("." + name) for reg in raw_names):
                known.add(name.replace(".", "$"))
    harness = FIXTURES / "EntryFixture.java"
    inventory = set(re.findall(r'"([\w$]+Module)"', harness.read_text(encoding="utf-8").split("static final String[] TYPES={", 1)[1].split("};", 1)[0]))
    if known != inventory:
        raise ValueError(f"registration mismatch: missing={known - inventory}; extra={inventory - known}")

    with tempfile.TemporaryDirectory(prefix="chroma-assist-") as td:
        root = Path(td)
        files = [str(harness)]
        for fq, body in json.loads((FIXTURES / "game-api-fakes.json").read_text(encoding="utf-8")).items():
            path = root / (fq.replace(".", "/") + ".java")
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("package " + fq.rsplit(".", 1)[0] + "; public " + body + "\n", encoding="utf-8")
            files.append(str(path))
        files.extend(str(p) for p in sorted((MAIN / "module/assist").glob("*.java"))
                     if p.name not in {"AssistPanelRenderer.java", "HudPanels.java"})
        java = shutil.which("java") or "java"
        subprocess.run([java, "-m", "jdk.compiler/com.sun.tools.javac.Main", "-encoding", "UTF-8",
                        "-d", str(root), *files], check=True)
        subprocess.run([java, "-ea", "-cp", str(root),
                        "net.developer.chromavisuals.module.assist.EntryFixture"], check=True)


if __name__ == "__main__":
    run()
