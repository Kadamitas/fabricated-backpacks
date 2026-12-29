"""Audit production classes, bundled dependencies and metadata."""
import io
import json
from pathlib import Path, PurePosixPath, PureWindowsPath
import re
from zipfile import ZipFile

from .files import check_fresh, object_json, require, sha256
from .reports import test_source_classes

MAX_JAR_BYTES = 512 * 1024 * 1024


def archive_names(jar: ZipFile, context: str, source_classes: set[str]) -> list[str]:
    names = jar.namelist()
    require(bool(names) and len(names) == len(set(names)), f"Empty or duplicate JAR entries in {context}")
    require(len(names) <= 100_000 and sum(entry.file_size for entry in jar.infolist()) <= MAX_JAR_BYTES,
            f"Oversized JAR contents in {context}")
    for entry in jar.infolist():
        require(entry.orig_filename == entry.filename, f"Unsafe JAR entry was normalized by the ZIP reader in {context}: {entry.orig_filename!r}")
    forbidden = ("gametest", "fabricated_backpacks_tests", ".codex-local", "fixture", "test_instance", "secret")
    for name in names:
        path = PurePosixPath(name)
        require(not path.is_absolute() and ".." not in path.parts and "\\" not in name
                and not PureWindowsPath(name).drive, f"Unsafe JAR entry in {context}: {name}")
        require(not any(token in name.lower() for token in forbidden)
                and not any(part.lower() in (".git", ".github", ".gradle", "agents", "agent", "tests", "test") for part in path.parts)
                and path.name.lower() not in ("agents.md", "claude.md", "codex.md", ".env")
                and not path.name.lower().startswith(".env."),
                f"Private or test content entered the production JAR: {name}")
        if path.suffix in (".class", ".java"):
            outer = name.rsplit(".", 1)[0].split("$", 1)[0]
            require(outer not in source_classes and re.search(r"(?:Test|Tests|TestCase)$", outer.rsplit("/", 1)[-1]) is None,
                    f"Private or test class entered the production JAR: {name}")
    require(jar.testzip() is None, f"Corrupt JAR contents in {context}")
    return names


def audit_jar(root: Path, started: float, version: str, minecraft: str) -> dict:
    path = root / "build/libs" / f"fabricated-backpacks-{version}.jar"
    source_classes = test_source_classes(root)
    check_fresh(path, started, MAX_JAR_BYTES)
    with ZipFile(path) as jar:
        names = archive_names(jar, path.name, source_classes)
        metadata = object_json(jar.read("fabric.mod.json"), "production fabric.mod.json")
        require(metadata.get("id") == "fabricated_backpacks" and metadata.get("version") == version,
                "Unexpected release coordinates")
        dependencies = metadata.get("depends")
        require(isinstance(dependencies, dict) and dependencies.get("minecraft") == minecraft,
                "Unexpected game target")
        require(metadata.get("license") == "MIT", "Unexpected project license")
        entrypoints = metadata.get("entrypoints")
        require(isinstance(entrypoints, dict) and "main" in entrypoints and "client" in entrypoints, "Missing production entrypoints")
        require("gametest" not in json.dumps(entrypoints).lower(), "Test entrypoint in production")
        require("com/kadamitas/fabricatedbackpacks/FabricatedBackpacks.class" in names, "Production mod class missing")
        energy = [name for name in names if name.startswith("META-INF/jars/energy-") and name.endswith(".jar")]
        require(len(energy) == 1, "Bundled Energy API missing or duplicated")
        declared = {entry["file"] for entry in metadata.get("jars", [])}
        require(energy[0] in declared, "Bundled Energy API is not declared for loading")
        for name in names:
            if name.endswith(".jar"):
                with ZipFile(io.BytesIO(jar.read(name))) as nested:
                    archive_names(nested, name, source_classes)
    return {"path": path.relative_to(root).as_posix(), "sha256": sha256(path), "entries": len(names),
            "version": version, "minecraft": minecraft}
