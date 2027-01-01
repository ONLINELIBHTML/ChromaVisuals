#!/usr/bin/env python3
"""Compile the actual FriendsShortcut against isolated API fixtures.

Run from any directory: python3 /path/to/repo/scripts/qa/friends-shortcut/run.py
Requires Python 3 and a JDK (java on PATH with the jdk.compiler module).
No Gradle, game download, network or GPU. All compiled output is temporary.
The game's actual key dispatch, rebinding, rendering and consent UI need a
separate native-client test; these fixtures verify the shortcut's own policy.
"""
import json
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
JAVA = ROOT / "src/main/java/net/developer/chromavisuals/client"
LANG = ROOT / "src/main/resources/assets/chromavisuals/lang"
SHORTCUT_ID = "key.chromavisuals.open_friends"


def check_wiring():
    client = (JAVA / "ChromaVisualsClient.java").read_text(encoding="utf-8")
    register = re.findall(r"\bFriendsShortcut\.register\(\s*KEY_CATEGORY\s*\)", client)
    tick = re.findall(r"\bFriendsShortcut\.tick\(\s*client\s*\)", client)
    if len(register) != 1 or len(tick) != 1:
        raise AssertionError("Expected one common-category registration and one client tick")
    tick_at = re.search(r"\bFriendsShortcut\.tick\(\s*client\s*\)", client).start()
    # A J click in the same tick may open the main menu; the shortcut then
    # sees that screen and must not replace it. No stale keys on disconnect.
    menu_at = client.index("while (openMenuKey.consumeClick())")
    world_guard = re.search(r"\bif\s*\(\s*client\.player\s*==\s*null\b", client[menu_at:])
    world_guard_at = menu_at + world_guard.start() if world_guard else -1
    if not menu_at < tick_at < world_guard_at:
        raise AssertionError("Shortcut must drain after the menu key and before the no-world return")
    for locale in ("en_us", "ru_ru"):
        translations = json.loads((LANG / f"{locale}.json").read_text(encoding="utf-8"))
        if not isinstance(translations.get(SHORTCUT_ID), str) or not translations[SHORTCUT_ID].strip():
            raise AssertionError(f"Missing binding label in {locale}")
    print("PASS: client registration, tick order and both localized key labels")


def run():
    with TemporaryDirectory(prefix="chroma-friends-shortcut-") as directory:
        temp = Path(directory)
        source = temp / "fixtures"
        classes = temp / "classes"
        classes.mkdir()
        fixture_defs = json.loads((HERE / "game-api-fakes.json").read_text(encoding="utf-8"))
        files = [JAVA / "gui/FriendsShortcut.java", HERE / "FriendsShortcutChecks.java"]
        for fq_name, body in sorted(fixture_defs.items()):
            if re.fullmatch(r"[A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)+", fq_name) is None:
                raise ValueError("Unsafe fixture class name")
            package, _, _ = fq_name.rpartition(".")
            path = source.joinpath(*fq_name.split(".")).with_suffix(".java")
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(f"package {package};\n{body}\n", encoding="utf-8")
            files.append(path)
        subprocess.run([
            "java", "-m", "jdk.compiler/com.sun.tools.javac.Main",
            "-encoding", "UTF-8", "-classpath", str(classes), "-sourcepath", str(source),
            "-d", str(classes), *map(str, files)
        ], check=True)
        subprocess.run([
            "java", "-ea", "-cp", str(classes),
            "net.developer.chromavisuals.client.gui.FriendsShortcutChecks"
        ], check=True)


if __name__ == "__main__":
    check_wiring()
    run()
