"""Run one isolated Quilt server GameTest against the installed production JAR."""
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import mkdtemp
import time
from xml.etree import ElementTree
from zipfile import ZipFile

from build import API, BUILD, GAME, HERE, LOADER, META, ROOT, VERSION, build, digest
from dependencies import FABRIC_MAVEN, GRADLE, QUILT_MAVEN, maven, quilt_loader, resolve

SERVER_SHA256 = "e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb"
SERVER_URL = "https://piston-data.mojang.com/v1/objects/59353fb40c36d304f2035d51e7d6e6baa98dc05c/server.jar"
TIERS = ["backpack", "copper_backpack", "iron_backpack", "gold_backpack", "diamond_backpack", "netherite_backpack"]


def server_libraries() -> list[Path]:
    cache = GRADLE / "caches/fabric-loom" / GAME / "minecraft-server.jar"
    server = resolve(cache if cache.is_file() else None, cache.name, SERVER_SHA256, SERVER_URL)
    folder = BUILD / "server-libraries"
    folder.mkdir(parents=True, exist_ok=True)
    jars = []
    with ZipFile(server) as source:
        for group in ("versions", "libraries"):
            for line in source.read(f"META-INF/{group}.list").decode().splitlines():
                expected, _, path = line.split("\t")
                dest = folder / Path(path).name
                if not dest.is_file() or digest(dest) != expected:
                    dest.write_bytes(source.read(f"META-INF/{group}/{path}"))
                    if digest(dest) != expected:
                        raise ValueError(f"Unexpected server library hash: {path}")
                jars.append(dest)
    return jars


def java_args(path: Path, options: list) -> str:
    # Passing the classpath directly exceeds the Windows command line limit.
    path.write_text("".join('"' + str(arg).replace("\\", "/") + '"\n' for arg in options), encoding="utf-8")
    return "@" + str(path)


def add_fixture(folder: Path, installed: Path, loader: Path) -> None:
    classes = folder / "test-classes"
    classes.mkdir()
    cache = GRADLE / "caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-common-intermediary"
    game = next(cache.glob(f"{GAME}-*/minecraft-common-intermediary-{GAME}-*.jar"), None)
    if game is None:
        raise FileNotFoundError("Run the root remapJar task to populate the 1.21.1 intermediary cache")
    javac = Path(os.environ["JAVA_HOME"]) / "bin/javac"
    args = java_args(folder / "javac.args", [
        "--release", "21", "-proc:none", "-encoding", "UTF-8", "-d", classes, "-classpath",
        os.pathsep.join(map(str, [game, installed, loader])), HERE / "QuiltBagTest.java"])
    subprocess.run([javac, args], check=True, cwd=folder)
    fixture = "com.kadamitas.fabricatedbackpacks.quilt.QuiltBagTest"
    metadata = {
        "schemaVersion": 1, "id": "fabricated_backpacks_quilt_tests", "version": "1.0.0",
        "environment": "server", "entrypoints": {"fabric-gametest": [fixture]},
        "depends": {"fabricated_backpacks": VERSION, "fabric-gametest-api-v1": "*"},
    }
    structure = "data/fabricated_backpacks_tests/structure/platform.nbt"
    with ZipFile(installed.parent / "backpack-tests.jar", "w") as tests:
        tests.writestr(META, json.dumps(metadata))
        entry = fixture.replace(".", "/") + ".class"
        tests.write(classes / entry, entry)
        tests.write(ROOT / "src/gametest/resources" / structure, structure)


def run() -> None:
    receipt = BUILD / "verification.json"
    receipt.unlink(missing_ok=True)
    quilt = build()
    loader = quilt_loader()
    with ZipFile(loader) as archive:
        config = json.loads(archive.read("quilt_installer.json"))
    libraries = config["libraries"]
    runtime = [loader] + [maven(lib["name"], lib["url"]) for lib in libraries["common"] + libraries["server"]]
    runtime += [maven(f"org.quiltmc:hashed:{GAME}", QUILT_MAVEN),
                maven(f"net.fabricmc:intermediary:{GAME}", FABRIC_MAVEN), *server_libraries()]
    folder = Path(mkdtemp(prefix="server-", dir=BUILD))
    mods = folder / "mods"
    mods.mkdir()
    installed = mods / quilt.name
    shutil.copy2(quilt, installed)
    for artifact in (f"fabric-api:{API}", "fabric-gametest-api-v1:2.0.5+6fc22b9919"):
        dep = maven("net.fabricmc.fabric-api:" + artifact, FABRIC_MAVEN)
        shutil.copy2(dep, mods / dep.name)
    add_fixture(folder, installed, loader)

    report = folder / "gametest-results.xml"
    log = folder / "console.log"
    (folder / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\n", encoding="ascii")
    java = Path(os.environ["JAVA_HOME"]) / "bin/java"
    launch = java_args(folder / "launch.args", [
        "-Xmx2G", "-XX:ActiveProcessorCount=4", "-Djava.awt.headless=true", "-Dfabric-api.gametest",
        f"-Dfabric-api.gametest.report-file={report}", "-cp", os.pathsep.join(map(str, runtime)),
        config["mainClass"]["server"], "nogui"])
    print(f"Quilt dedicated server log: {log}", flush=True)
    started = time.time()
    with log.open("wb") as console:
        result = subprocess.run([java, launch], cwd=folder, stdout=console,
                                stderr=subprocess.STDOUT, timeout=300)
    output = log.read_text(encoding="utf-8", errors="replace")
    if (result.returncode or not report.is_file()
            or f"Loading Minecraft {GAME} with Quilt Loader {LOADER}" not in output
            or output.count("Fabricated Backpacks initialized with") != 1
            or any(output.count("QUILT_LID_PASS " + tier) != 1 for tier in TIERS)
            or digest(installed) != digest(quilt)):
        raise RuntimeError(f"Quilt failed (exit {result.returncode}). Inspect {log}\n{output[-1500:]}")
    tests = list(ElementTree.parse(report).iter("testcase"))
    if len(tests) != 1 or list(tests[0]) or "placedlids" not in tests[0].get("name", "").lower():
        raise RuntimeError(f"Unexpected GameTest results: {report}")
    summary = {"passed": True, "version": VERSION, "minecraft": GAME, "side": "server",
               "quilt_loader": LOADER, "fabric_api": API, "sha256": digest(installed),
               "mod_server_tests": len(tests), "tiers": TIERS, "started": started,
               "directory": folder.relative_to(ROOT).as_posix()}
    receipt.write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Verified all six placed backpack tiers and both lid states. See {receipt}")


if __name__ == "__main__":
    run()
