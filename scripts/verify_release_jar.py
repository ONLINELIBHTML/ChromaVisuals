#!/usr/bin/env python3
"""Check a built ChromaVisuals runtime JAR without launching Java."""
import argparse
import hashlib
import io
import json
import re
import sys
import zipfile
from pathlib import Path


MOD = "net/developer/chromavisuals/"
ASSETS = "assets/chromavisuals/"
JLAYER = "META-INF/jars/jlayer-1.0.1.jar"
JLAYER_NOTICES = "META-INF/licenses/jlayer-1.0.1/"
# Unmodified upstream materials, copied as resources rather than loaded as mods.
JLAYER_MATERIALS = {
    JLAYER_NOTICES + "LGPL-2.0.txt": "cc535c21133c895b56b374c8a1dc1eb948d99003ed2b47372069456b62f42b24",
    JLAYER_NOTICES + "jlayer-1.0.1-sources.zip": "ecde410fc8940ab5d8d5a1d5c585870a3a194f4001701e66a27b8dd8cb7b75ce",
}
REQUIRED_RESOURCES = (
    "fabric.mod.json", "chromavisuals.mixins.json",
    "LICENSE_ChromaVisuals", "LICENSE_Roboto_OFL.txt", JLAYER, JLAYER_NOTICES + "NOTICE.txt",
    ASSETS + "icon.png", ASSETS + "textures/gui/logo.png",
    ASSETS + "lang/en_us.json", ASSETS + "lang/ru_ru.json",
    ASSETS + "font/ui.json", ASSETS + "font/ui.ttf",
    ASSETS + "font/ui_bold.json", ASSETS + "font/ui_bold.ttf",
    ASSETS + "shaders/core/final.fsh", ASSETS + "shaders/core/worldfx.fsh",
)
REQUIRED_CLASSES = (
    MOD + "client/ChromaVisualsClient.class",
    MOD + "client/gui/MyModMenuScreen.class",
    MOD + "client/gui/StudioBoard.class",
    MOD + "client/render/WorldDraw.class",
    MOD + "module/effects/OptimizationModule.class",
)
MAIN_ENTRYPOINT = "net.developer.chromavisuals.client.ChromaVisualsClient"


class VerificationError(ValueError):
    pass


def require(condition, message):
    if not condition:
        raise VerificationError(message)


def properties(text):
    """Read the two simple Gradle properties used by this build."""
    values = {}
    for line in text.splitlines():
        match = re.fullmatch(r"\s*(version|minecraft_version)\s*=\s*(\S+)\s*", line)
        if match:
            key, value = match.groups()
            require(key not in values, f"Duplicate property: {key}")
            require(re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9.+-]*", value),
                    f"Invalid property: {key}")
            values[key] = value
    require("version" in values and "minecraft_version" in values,
            "gradle.properties needs version and minecraft_version")
    return values["version"], values["minecraft_version"]


def zip_contents(archive):
    entries = archive.namelist()
    require(len(entries) == len(set(entries)), "ZIP contains duplicate entries")
    bad = archive.testzip()
    require(bad is None, f"Corrupt ZIP entry: {bad}")
    return set(entries)


def required_file(archive, names, filename):
    require(filename in names, f"Missing file: {filename}")
    data = archive.read(filename)
    require(data, f"Empty file: {filename}")
    return data


def json_file(archive, names, filename):
    raw = required_file(archive, names, filename)
    try:
        result = json.loads(raw)
    except (UnicodeError, ValueError) as exc:
        raise VerificationError(f"Invalid JSON: {filename}") from exc
    require(isinstance(result, dict), f"Expected JSON object: {filename}")
    return result


def java_25_class(archive, names, filename):
    data = required_file(archive, names, filename)
    require(len(data) >= 10 and data[:4] == b"\xca\xfe\xba\xbe"
            and int.from_bytes(data[6:8], "big") == 69,
            f"Not a Java 25 class: {filename}")


def verify_jar(source, version, minecraft):
    """Validate package structure and metadata; accept a path or binary file-like object."""
    with zipfile.ZipFile(source) as jar:
        names = zip_contents(jar)
        for path in REQUIRED_RESOURCES:
            required_file(jar, names, path)
        for path, expected in JLAYER_MATERIALS.items():
            data = required_file(jar, names, path)
            require(hashlib.sha256(data).hexdigest() == expected, f"Changed JLayer material: {path}")
        for path in REQUIRED_CLASSES:
            java_25_class(jar, names, path)

        metadata = json_file(jar, names, "fabric.mod.json")
        require(metadata.get("schemaVersion") == 1, "Unexpected Fabric schemaVersion")
        require(metadata.get("id") == "chromavisuals", "Unexpected mod id")
        require(metadata.get("version") == version, f"Expected mod version {version}")
        require(metadata.get("environment") == "client", "Expected a client-only mod")
        require(metadata.get("license") == "LicenseRef-All-Rights-Reserved",
                "Unexpected declared license")
        require(metadata.get("icon") == ASSETS + "icon.png", "Unexpected mod icon")
        depends = metadata.get("depends", {})
        require(isinstance(depends, dict), "Malformed dependency metadata")
        require(depends.get("minecraft") == "~" + minecraft,
                f"Expected Minecraft compatibility ~{minecraft}")
        require(depends.get("java") == ">=25", "Expected Java 25 dependency")
        require(depends.get("fabricloader") == ">=0.19.5", "Unexpected Fabric Loader dependency")
        require("fabric-api" in depends, "Missing Fabric API dependency")

        entrypoints = metadata.get("entrypoints", {})
        require(isinstance(entrypoints, dict), "Malformed entrypoints")
        clients = entrypoints.get("client", [])
        require(isinstance(clients, list) and MAIN_ENTRYPOINT in clients,
                "Missing client entrypoint")
        for entry in clients:
            # Fabric also allows objects {adapter, value}; validate Java default entries.
            if isinstance(entry, dict):
                require(entry.get("adapter", "default") == "default",
                        "Unexpected entrypoint adapter")
                entry = entry.get("value")
            require(isinstance(entry, str) and entry.startswith(MOD.replace("/", ".")),
                    f"Unexpected client entrypoint: {entry}")
            java_25_class(jar, names, entry.replace(".", "/") + ".class")

        mixin_files = metadata.get("mixins", [])
        require(isinstance(mixin_files, list) and "chromavisuals.mixins.json" in mixin_files,
                "Missing declared mixin configuration")
        for mixin_file in mixin_files:
            if isinstance(mixin_file, dict):
                mixin_file = mixin_file.get("config")
            require(isinstance(mixin_file, str), "Malformed mixin configuration reference")
            config = json_file(jar, names, mixin_file)
            package = config.get("package")
            require(isinstance(package, str) and package.startswith(MOD.replace("/", ".")),
                    "Unexpected mixin package")
            require(config.get("compatibilityLevel") == "JAVA_25", "Unexpected mixin Java version")
            client_mixins = config.get("client", [])
            require(isinstance(client_mixins, list) and client_mixins, "No client mixins")
            for key in ("client", "server", "mixins"):
                mixins = config.get(key, [])
                require(isinstance(mixins, list), f"Malformed mixin list: {key}")
                for name in mixins:
                    require(isinstance(name, str) and name, "Invalid mixin class name")
                    path = (package + "." + name).replace(".", "/") + ".class"
                    java_25_class(jar, names, path)

        nested = metadata.get("jars", [])
        require(isinstance(nested, list) and all(isinstance(x, dict) for x in nested),
                "Malformed nested JAR declarations")
        declared = [x.get("file") for x in nested]
        require(JLAYER in declared, "Missing embedded MP3 decoder declaration")
        for path in declared:
            require(isinstance(path, str), "Malformed nested JAR path")
            with zipfile.ZipFile(io.BytesIO(required_file(jar, names, path))) as dep:
                dep_names = zip_contents(dep)
                if path == JLAYER:
                    required_file(dep, dep_names, "javazoom/jl/decoder/Decoder.class")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", nargs="?", type=Path,
                        help="runtime JAR (default: build/libs/ChromaVisuals-<version>.jar)")
    parser.add_argument("--properties", type=Path, default=Path("gradle.properties"),
                        help="Gradle properties for the target release")
    args = parser.parse_args(argv)
    try:
        version, minecraft = properties(args.properties.read_text(encoding="utf-8"))
        expected_name = f"ChromaVisuals-{version}.jar"
        path = args.jar if args.jar is not None else Path("build/libs") / expected_name
        require(path.name == expected_name, f"Expected runtime filename {expected_name}, not {path.name}")
        verify_jar(path, version, minecraft)
        with path.open("rb") as archive:
            digest = hashlib.file_digest(archive, "sha256").hexdigest()
        print(f"PASS: {path.name} (Minecraft {minecraft}, Java 25); SHA-256 {digest}")
        return 0
    except (VerificationError, OSError, ValueError, zipfile.BadZipFile, RuntimeError) as exc:
        print(f"FAIL: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
