"""Package the remapped 1.21.1 build for Quilt's Fabric entrypoint adapter."""
from hashlib import sha256
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUILD = HERE / "build"
GAME = "1.21.1"
LOADER = "0.30.2"
API = "0.116.15+1.21.1"
META = "fabric.mod.json"
PROPS = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text().splitlines()
             if "=" in line and not line.startswith("#"))
VERSION = PROPS["mod_version"]


def digest(path: Path) -> str:
    return sha256(path.read_bytes()).hexdigest()


def build() -> Path:
    fabric = ROOT / "build/libs" / f"fabricated-backpacks-{VERSION}.jar"
    target = BUILD / "libs" / f"fabricated-backpacks-quilt-{VERSION}.jar"
    if not fabric.is_file():
        raise FileNotFoundError(f"Run the root remapJar task first. Missing {fabric}")
    target.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(fabric) as source, TemporaryDirectory(dir=BUILD) as temp:
        meta = json.loads(source.read(META))
        if (meta["id"] != "fabricated_backpacks" or meta["version"] != VERSION
                or meta["depends"]["minecraft"] != GAME or meta["depends"]["fabric-api"] != ">=" + API
                or meta["jars"] != [{"file": "META-INF/jars/energy-4.1.0.jar"}]
                or "META-INF/LICENSE-fabricated-backpacks.txt" not in source.namelist()
                or any("/gametest/" in entry for entry in source.namelist())):
            raise ValueError("Unexpected production Fabric JAR or dependencies")
        # 1.21.1 already targets intermediary and Quilt provides the required
        # Fabric loader API. Retain the entrypoints, mappings and mixin metadata.
        meta["depends"]["quilt_loader"] = ">=" + LOADER
        pending = Path(temp) / target.name
        with ZipFile(pending, "w") as output:
            for name in source.namelist():
                data = json.dumps(meta, indent=2).encode() if name == META else source.read(name)
                output.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)
        with ZipFile(pending) as packaged:
            if (packaged.namelist() != source.namelist() or json.loads(packaged.read(META)) != meta
                    or any(packaged.read(name) != source.read(name) for name in source.namelist() if name != META)):
                raise ValueError("Unexpected change to the remapped classes or resources")
        pending.replace(target)
    print(f"Packaged {target.name} ({digest(target)})", flush=True)
    return target


if __name__ == "__main__":
    build()
