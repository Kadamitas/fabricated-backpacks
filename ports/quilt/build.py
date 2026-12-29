"""Package the production Fabric build with a Quilt initializer and its API dependencies."""
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from dependencies import API, BUILD, FABRIC_MAVEN, HERE, LOADER, MINECRAFT, ROOT, maven, quilt_loader

sys.path.insert(0, str(ROOT / "tools"))
from verification.project import project_properties
from verification.runner import java_home

META = "fabric.mod.json"
PACKAGE = "com.kadamitas.fabricatedbackpacks"
ENTRY = PACKAGE + ".quilt.QuiltBackpacks"
CLASS = ENTRY.replace(".", "/") + ".class"
NOTICE = f"""Fabric API {API} by FabricMC, https://github.com/FabricMC/fabric
This distribution includes selected Apache-2.0 modules with their original licenses.
Fabricated Backpacks adjusted only the Fabric loader requirements and description
in each bundled module's fabric.mod.json for Quilt Loader {LOADER}. All classes
and other upstream files are unchanged.
""".encode()


def artifacts() -> tuple[Path, Path]:
    props = project_properties(ROOT)
    if props["minecraft_version"] != MINECRAFT or props["fabric_api_version"] != API:
        raise ValueError("Quilt dependencies must be reviewed for this Minecraft and Fabric API version")
    version = props["mod_version"]
    return (ROOT / "build/libs" / f"fabricated-backpacks-{version}.jar",
            BUILD / "libs" / f"fabricated-backpacks-quilt-{version}.jar")


def read_archive(data: bytes) -> dict[str, bytes]:
    with ZipFile(BytesIO(data)) as jar:
        files = {item.filename: jar.read(item) for item in jar.infolist() if not item.is_dir()}
        if len(files) != sum(not item.is_dir() for item in jar.infolist()):
            raise ValueError("Duplicate JAR entry")
        return files


def archive(files: dict[str, bytes]) -> bytes:
    result = BytesIO()
    with ZipFile(result, "w") as jar:
        for name in sorted(files, key=lambda path: (path != "META-INF/MANIFEST.MF", path)):
            jar.writestr(ZipInfo(name), files[name], compress_type=ZIP_DEFLATED)
    return result.getvalue()


def loader_requirements(loader: Path) -> dict[str, str]:
    with ZipFile(loader) as jar:
        meta = json.loads(jar.read("quilt.mod.json"))["quilt_loader"]
    version = next(mod["version"] for mod in meta["provides"] if mod["id"] == "fabricloader")
    return {"quilt_loader": ">=" + LOADER, "fabricloader": ">=" + version}


def adapt_module(data: bytes, requirements: dict[str, str]) -> bytes:
    files = read_archive(data)
    info = json.loads(files[META])
    if info["license"] != "Apache-2.0" or not any(path.startswith("LICENSE") for path in files):
        raise ValueError(f"Unrecognized module license for {info['id']}")
    if info["depends"]["fabricloader"] != ">=0.20.0":
        raise ValueError(f"Unexpected loader constraint for {info['id']}")
    info["depends"].update(requirements)
    info["description"] = info.get("description", "") + " Loader metadata adapted for Quilt by Fabricated Backpacks."
    files[META] = json.dumps(info, indent=2).encode()
    files["META-INF/NOTICE-Fabricated-Backpacks.txt"] = NOTICE
    return archive(files)


def modules(files: dict[str, bytes], energy: dict[str, bytes]) -> dict:
    # Start with classes used by both our mod and the nested energy API. The renderer
    # backend, creative tab hooks and common item tags are discovered through data/events.
    refs = {name.decode() + ".class" for source in (files, energy)
            for path, data in source.items() if path.endswith(".class")
            for name in re.findall(rb"net/fabricmc/fabric/api/[\w$/]+", data)}
    api = maven(f"net.fabricmc.fabric-api:fabric-api:{API}", FABRIC_MAVEN)
    providers, available = {}, {}
    with ZipFile(api) as source:
        for nested in json.loads(source.read(META))["jars"]:
            path = nested["file"]
            data = source.read(path)
            with ZipFile(BytesIO(data)) as module:
                info = json.loads(module.read(META))
                available[info["id"]] = (path, data, info)
                for name in refs.intersection(module.namelist()):
                    providers[name] = info["id"]
    if missing := refs - providers.keys():
        raise ValueError(f"Fabric API classes unavailable for Quilt: {sorted(missing)}")
    selected = {}
    pending = set(providers.values()) | {"fabric-renderer-indigo", "fabric-creative-tab-api-v1", "fabric-convention-tags-v2"}
    while pending:
        name = pending.pop()
        selected[name] = available[name]
        for dep in selected[name][2]["depends"]:
            if dep.startswith("fabric-") and dep not in selected:
                pending.add(dep)
    return selected


def build() -> Path:
    fabric, quilt = artifacts()
    if not fabric.is_file():
        raise FileNotFoundError(f"Run the root Gradle jar task first. Missing {fabric}")
    files = read_archive(fabric.read_bytes())
    meta = json.loads(files[META])
    if (meta["id"] != "fabricated_backpacks" or meta["entrypoints"]["main"] != [PACKAGE + ".platform.FabricStartup"]
            or meta["depends"]["minecraft"].lstrip("=") != MINECRAFT or meta["depends"]["fabric-api"] != ">=" + API
            or fabric.name != f"fabricated-backpacks-{meta['version']}.jar"
            or "META-INF/LICENSE-fabricated-backpacks.txt" not in files
            or any("/gametest/" in name or "fabricated_backpacks_tests" in name for name in files)):
        raise ValueError(f"Expected the production Fabricated Backpacks JAR for Minecraft {MINECRAFT}")
    energy_path, = [nested["file"] for nested in meta["jars"]]
    energy = read_archive(files[energy_path])
    if (json.loads(energy[META])["id"] != "team_reborn_energy" or "LICENSE" not in energy
            or sha256(files[energy_path]).hexdigest() != "889afc438d3e4add5cfdac76517da7987a2c495e4731690a56f2c5dee775db59"):
        raise ValueError("Expected the original licensed Team Reborn Energy 5.0.0 JAR")
    loader = quilt_loader()
    requirements = loader_requirements(loader)
    selected = modules(files, energy)
    meta["entrypoints"]["main"] = [ENTRY + "::initialize"]
    del meta["depends"]["fabric-api"]
    meta["depends"].update(requirements)
    for name, (path, data, info) in sorted(selected.items()):
        files[path] = adapt_module(data, requirements)
        meta["jars"].append({"file": path})
        if info.get("environment", "*") != "client":
            meta["depends"][name] = "*"
    files["META-INF/NOTICE-Quilt.txt"] = NOTICE
    files[META] = json.dumps(meta, indent=2).encode()

    quilt.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=BUILD) as work:
        subprocess.run([java_home(ROOT) / "bin/javac", "--release", "25", "-proc:none", "-encoding", "UTF-8",
                        "-cp", os.pathsep.join(map(str, (loader, fabric))), "-d", work,
                        HERE / "QuiltBackpacks.java"], cwd=work, check=True)
        files[CLASS] = (Path(work) / CLASS).read_bytes()
        package = archive(files)
        verify(package, fabric, selected)
        pending = Path(work) / quilt.name
        pending.write_bytes(package)
        pending.replace(quilt)
    print(f"{quilt} ({len(selected)} Fabric API modules, SHA-256 {sha256(package).hexdigest()})")
    return quilt


def verify(package: bytes, fabric: Path, selected: dict) -> None:
    contents = read_archive(package)
    info = json.loads(contents[META])
    nested = {item["file"] for item in info["jars"]}
    if nested != {path for path in contents if path.endswith(".jar")} or len(nested) != len(selected) + 1:
        raise ValueError("Missing or undeclared nested dependency")
    with ZipFile(fabric) as original:
        added = contents.keys() - set(original.namelist())
        if added != {CLASS, "META-INF/NOTICE-Quilt.txt", *(path for path, _, _ in selected.values())}:
            raise ValueError("Unexpected Quilt distribution entries")
        for item in original.infolist():
            if item.filename != META and not item.is_dir() and contents[item.filename] != original.read(item):
                raise ValueError(f"Changed Fabric production entry: {item.filename}")
    for name, (path, raw, original) in selected.items():
        adapted = read_archive(contents[path])
        module = json.loads(adapted.pop(META))
        original_files = read_archive(raw)
        del original_files[META]
        if (module["id"] != name or module["version"] != original["version"]
                or adapted.pop("META-INF/NOTICE-Fabricated-Backpacks.txt") != NOTICE
                or adapted != original_files):
            raise ValueError(f"Unexpected modification in {name}")


if __name__ == "__main__":
    build()

