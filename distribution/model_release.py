"""Audit already-built 1.21.1 visual release jars against the current backpack models."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tomllib
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))

from verify_compatibility import MINECRAFT_VERSION, MOD_VERSION, audit_jar
from verify_evidence import archive_names, require, sha256, write_atomic

MOD = "fabricated_backpacks"
NATIVE = {"forge": "ForgeStartup", "neoforge": "NeoForgeStartup"}


def properties(folder):
    return dict(line.split("=", 1) for line in (folder / "gradle.properties").read_text().splitlines()
                if "=" in line and not line.startswith("#"))


def loader_info(jar, loader):
    if loader in ("fabric", "quilt"):
        deps = json.loads(jar.read("fabric.mod.json"))["depends"]
        key = "fabricloader" if loader == "fabric" else "quilt_loader"
        return deps[key].removeprefix(">="), "fabric-api" in deps
    return properties(ROOT / "ports" / loader)[loader + "_version"], False


def audit_native(path, loader):
    with ZipFile(path) as jar:
        names = archive_names(jar, path.name)
        desc = "META-INF/" + ("neoforge." if loader == "neoforge" else "") + "mods.toml"
        meta = tomllib.loads(jar.read(desc).decode("utf8"))
        mod, = meta["mods"]
        deps = {item["modId"]: item["versionRange"] for item in meta["dependencies"][MOD]}
        expected, _ = loader_info(jar, loader)
        require(mod["modId"] == MOD and mod["version"] == MOD_VERSION and meta["license"] == "MIT"
                and deps["minecraft"] == f"[{MINECRAFT_VERSION}]" and deps[loader] == f"[{expected},)",
                f"Unexpected {loader} metadata")
        require("fabric.mod.json" not in names and not any(n.endswith(".jar") for n in names),
                f"Unexpected dependency in {loader}")
        require("com/kadamitas/fabricatedbackpacks/platform/" + NATIVE[loader] + ".class" in names,
                f"Missing {loader} entrypoint")
        for name in names:
            if name.endswith(".class"):
                data = jar.read(name)
                require(data[:4] == b"\xca\xfe\xba\xbe" and int.from_bytes(data[6:8], "big") <= 65,
                        f"Unsupported Java bytecode in {name}")
                require(b"net/fabricmc/" not in data and b"team/reborn/" not in data,
                        f"Non-native API in {name}")
    return {"path": path.relative_to(ROOT).as_posix(), "sha256": sha256(path), "entries": len(names)}


def check_artifacts(loaders):
    props = properties(ROOT)
    require(props["mod_version"] == MOD_VERSION and props["minecraft_version"] == MINECRAFT_VERSION,
            "Unexpected 1.21.1 release coordinates")
    subprocess.run([sys.executable, "tools/generate_assets.py", "--check"], cwd=ROOT, check=True)
    fabric = ROOT / "build/libs" / f"fabricated-backpacks-{MOD_VERSION}.jar"
    archives = {"fabric": audit_jar(fabric, 0)}
    for loader in loaders:
        if loader == "fabric":
            continue
        path = ROOT / "ports" / loader / "build/libs" / f"fabricated-backpacks-{loader}-{MOD_VERSION}.jar"
        if loader == "quilt":
            archives[loader] = audit_jar(path, 0)
            with ZipFile(fabric) as original, ZipFile(path) as jar:
                require(jar.namelist() == original.namelist() and
                        all(jar.read(n) == original.read(n) for n in jar.namelist() if n != "fabric.mod.json"),
                        "Quilt classes or resources differ from the remapped Fabric build")
                require(loader_info(jar, loader) == ("0.30.2", True), "Unexpected Quilt requirements")
        else:
            archives[loader] = audit_native(path, loader)
    return MOD_VERSION, MINECRAFT_VERSION, archives


def model_report(jar):
    """Compare all six placed and carried models and the active textures with the source tree."""
    base = "assets/fabricated_backpacks/"
    hashes = {}

    def checked(path):
        name = base + path
        data = jar.read(name)
        require(data == (ROOT / "src/main/resources" / name).read_bytes(), f"Stale asset {name}")
        hashes[name] = hashlib.sha256(data).hexdigest()
        return data

    def texture(resource):
        namespace, path = resource.split(":")
        require(namespace == "fabricated_backpacks", f"Unexpected material {resource}")
        checked(f"textures/{path}.png")

    checked("asset_manifest.json")
    checked("icon.png")
    profile = json.loads(checked("backpack_profiles.json"))
    tiers = profile["tiers"]
    require(len(tiers) == len({tier["id"] for tier in tiers}) == 6, "Expected six distinct tiers")
    for source in profile["material_textures"].values():
        texture(source)
    for tier in tiers:
        name = tier["id"]
        checked(f"models/item/{name}.json")
        checked(f"blockstates/{name}.json")
        texture(tier["fittings_texture"])
        models = {}
        for variant in ("closed", "body", "open"):
            model = json.loads(checked(f"models/block/{name}_{variant}.json"))
            for source in set(model["textures"].values()):
                texture(source)
            parts = {element["name"]: element for element in model["elements"]}
            require(parts and len(parts) == len(model["elements"]), f"Duplicate or missing parts in {name}")
            models[variant] = parts
        whole = models["closed"]
        fixed = models["body"].keys()
        moving = set(tier["flap_parts"])
        require(moving and moving.isdisjoint(fixed) and fixed | moving == whole.keys(),
                f"{name} flap and body do not cover the original model")
        require(whole.keys() == models["open"].keys() == {p["name"] for p in tier["parts"]},
                f"{name} worn and placed part sets differ")
        for part in tier["parts"]:
            source = whole[part["name"]]
            require(source["from"] == part["from"] and source["to"] == part["to"],
                    f"Mismatched geometry in {name}, {part['name']}")
    digest = hashlib.sha256(json.dumps(hashes, sort_keys=True).encode()).hexdigest()
    return {"tiers": len(tiers), "files": len(hashes), "sha256": digest}


def bundle(output, version, game, archives):
    prefix = "fabricated-backpacks-" + version
    sources = ROOT / "build/libs" / f"{prefix}-sources.jar"
    with ZipFile(sources) as jar:
        require(jar.testzip() is None and any(n.endswith("/FabricatedBackpacks.java") for n in jar.namelist()),
                "Missing or invalid Fabric source archive")
    files = {sources: None}
    reports = {}
    for loader, archive in archives.items():
        path = ROOT / archive["path"]
        with ZipFile(path) as jar:
            loader_version, external_api = loader_info(jar, loader)
            reports[loader] = model_report(jar)
            require(reports[loader] == reports["fabric"], f"Different model assets in {loader}")
        files[path] = {
            "schema": 1, "scope": "model-and-archive", "passed": True,
            "artifact": {"loader": loader, "minecraft": game, "version": version, "sha256": archive["sha256"]},
            "loader_version": loader_version, "requires_fabric_api": external_api,
            "model": reports[loader], "archive": {"entries": archive["entries"]},
        }
        smoke = ROOT / "ports/quilt/build/verification.json"
        if loader == "quilt" and smoke.is_file():
            check = json.loads(smoke.read_bytes())
            if check.get("sha256") == archive["sha256"]:
                require(check["passed"] is True and check["side"] == "server"
                        and check["minecraft"] == game and check["version"] == version
                        and check["quilt_loader"] == loader_version and check["mod_server_tests"] > 0
                        and len(set(check["tiers"])) == 6, "Invalid Quilt smoke report")
                files[path]["server_tests"] = check["mod_server_tests"]
    dest = output / version
    dest.mkdir(parents=True, exist_ok=True)
    require({p.name for p in dest.glob("*.jar")} <= {p.name for p in files}, f"Unexpected JAR in {dest}")
    sums = []
    for source, report in files.items():
        target = dest / source.name
        expected = report["artifact"]["sha256"] if report else sha256(source)
        shutil.copyfile(source, target)
        require(sha256(target) == expected, f"Copy failed for {target.name}")
        line = f"{expected}  {target.name}\n"
        (dest / (target.name + ".sha256")).write_text(line, encoding="ascii", newline="\n")
        sums.append(line)
        if report:
            write_atomic(dest / (target.name + ".release.json"), report)
    (dest / "SHA256SUMS").write_text("".join(sorted(sums)), encoding="ascii", newline="\n")
    print(f"Verified {version} on {', '.join(archives)} with {reports['fabric']['files']} model resources per loader in {dest}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--existing", action="store_true", required=True,
                        help="Use remapJar, remapSourcesJar and loader packages built in this checkout")
    parser.add_argument("--output", type=Path, default=ROOT / "release")
    parser.add_argument("--loaders", nargs="+", choices=("fabric", "quilt", *NATIVE),
                        default=("fabric", "quilt", *NATIVE), help="Verify Fabric and the selected extra loaders")
    args = parser.parse_args()
    bundle(args.output.resolve(), *check_artifacts(args.loaders))
