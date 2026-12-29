"""Build and audit a visual release. This report covers packaged assets and loader metadata."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))

from verification.archive import audit_jar
from verification.files import require, sha256, write_atomic
from verification.loaders import LOADER_NAMES, audit_port
from verification.project import project_properties, release_coordinates
from verification.runner import gradle, minecraft_jar, run


def check_artifacts(existing):
    version, game = release_coordinates(ROOT)
    run(ROOT, sys.executable, "tools/generate_assets.py", "--check")
    if not existing:
        gradle(ROOT, "jar", "sourcesJar")
        run(ROOT, sys.executable, "ports/quilt/build.py")
        for loader in ("forge", "neoforge"):
            gradle(ROOT, "-p", f"ports/{loader}", "jar")
    run(ROOT, sys.executable, "tools/test_assets.py", "--minecraft-jar", str(minecraft_jar(ROOT)))
    # Gradle may reuse unchanged outputs. Compare the packaged bytes to regenerated
    # assets below instead of assuming a recent timestamp proves the contents match.
    fabric = audit_jar(ROOT, 0, version, game)
    archives = {"fabric": fabric}
    for loader in LOADER_NAMES:
        if loader != "fabric":
            archives[loader] = audit_port(ROOT, loader, 0, fabric)
    return version, game, archives


def loader_info(jar, loader):
    if loader in ("fabric", "quilt"):
        deps = json.loads(jar.read("fabric.mod.json"))["depends"]
        key = "fabricloader" if loader == "fabric" else "quilt_loader"
        return deps[key].removeprefix(">="), "fabric-api" in deps
    return project_properties(ROOT / "ports" / loader)[loader + "_version"], False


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
    parser.add_argument("--existing", action="store_true", help="Check jars already built in this checkout")
    parser.add_argument("--output", type=Path, default=ROOT / "release")
    args = parser.parse_args()
    bundle(args.output.resolve(), *check_artifacts(args.existing))
