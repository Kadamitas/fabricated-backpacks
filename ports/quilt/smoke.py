"""Exercise the installed Quilt distribution in a fresh server or client."""
import argparse
from hashlib import sha1
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import mkdtemp
import time
from zipfile import ZipFile

from build import META, adapt_module, archive, build, loader_requirements
from dependencies import BUILD, FABRIC_MAVEN, GRADLE, HERE, LOADER, MINECRAFT, ROOT, digest, maven, quilt_loader, resolve

from verification.files import write_atomic
from verification.loaders import CAPTURES
from verification.reports import server_report
from verification.runner import argfile, java_home, minecraft_jar


def server_libraries() -> list[Path]:
    cache = GRADLE / f"caches/fabric-loom/{MINECRAFT}/minecraft-server.jar"
    server = resolve(cache if cache.is_file() else None, f"minecraft-server-{MINECRAFT}.jar",
                     "d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64",
                     "https://piston-data.mojang.com/v1/objects/33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c/server.jar")
    folder = BUILD / "server-libraries"
    folder.mkdir(parents=True, exist_ok=True)
    libraries = []
    with ZipFile(server) as source:
        for group in ("versions", "libraries"):
            for line in source.read(f"META-INF/{group}.list").decode().splitlines():
                expected, _, path = line.split("\t")
                target = folder / Path(path).name
                if not target.is_file() or digest(target) != expected:
                    target.write_bytes(source.read(f"META-INF/{group}/{path}"))
                    if digest(target) != expected:
                        raise ValueError(f"Bad server library: {path}")
                libraries.append(target)
    return libraries


def fixtures() -> bytes:
    files = {}
    for path in ("build/classes/java/gametest", "build/resources/gametest"):
        folder = ROOT / path
        if not folder.is_dir():
            raise FileNotFoundError("Run the root Gradle gametestClasses task before the Quilt server suite")
        files.update({file.relative_to(folder).as_posix(): file.read_bytes()
                      for file in folder.rglob("*") if file.is_file()})
    if json.loads(files[META])["id"] != "fabricated_backpacks_tests":
        raise ValueError("Unexpected test companion metadata")
    return archive(files)


def client_libraries() -> tuple[list[Path], Path, str]:
    client = minecraft_jar(ROOT)
    info = json.loads((client.parent / "mojang_minecraft_info.json").read_text(encoding="utf-8"))
    if info["id"] != MINECRAFT or digest(client) != "4508d006323f24fa02876310c192d739af56516eb259000ac50f0909a68c9a2d":
        raise ValueError("Expected the Loom 26.3 client JAR")
    assets = GRADLE / "caches/fabric-loom/assets"
    index = f"{MINECRAFT}-{info['assetIndex']['id']}"
    if not (assets / "indexes" / (index + ".json")).is_file():
        raise FileNotFoundError("Run Gradle configureClientLaunch to prepare the vanilla assets")
    libraries = [client]
    system = {"win32": "windows", "darwin": "osx"}.get(sys.platform, "linux")
    for lib in info["libraries"]:
        if "rules" in lib and {"action": "allow", "os": {"name": system}} not in lib["rules"]:
            continue
        group, artifact, version, *_ = lib["name"].split(":")
        file = lib["downloads"]["artifact"]
        # Gradle encodes the cache directory as an unpadded hexadecimal integer.
        path = (GRADLE / "caches/modules-2/files-2.1" / group / artifact / version
                / file["sha1"].lstrip("0") / Path(file["path"]).name)
        if not path.is_file() or sha1(path.read_bytes()).hexdigest() != file["sha1"]:
            raise ValueError(f"Run Gradle configureClientLaunch to resolve {lib['name']}")
        libraries.append(path)
    return libraries, assets, index


def client_fixture(folder: Path, installed: Path, classpath: list[Path]) -> bytes:
    sources = HERE.parent / "shared/src/serverGameTest/java/com/kadamitas/fabricatedbackpacks/gametest"
    classes = folder / "test-classes"
    classes.mkdir()
    modules = []
    with ZipFile(installed) as jar:
        for module in ("fabric-lifecycle-events-v1", "fabric-api-base"):
            name, = [path for path in jar.namelist() if "/" + module + "-" in path]
            target = folder / Path(name).name
            target.write_bytes(jar.read(name))
            modules.append(target)
    # Long Gradle cache paths routinely exceed the Windows command line limit.
    compiler = folder / "javac.args"
    compiler.write_text(argfile(["--release", "25", "-proc:none", "-encoding", "UTF-8", "-d", str(classes),
                                 "-cp", os.pathsep.join(map(str, [installed, *modules, *classpath])),
                                 str(sources / "MachineClient.java"), str(HERE / "QuiltClientSmoke.java")]), encoding="utf-8")
    subprocess.run([java_home(ROOT) / "bin/javac", "@" + str(compiler)], cwd=folder, check=True)
    files = {p.relative_to(classes).as_posix(): p.read_bytes() for p in classes.rglob("*.class")}
    files[META] = json.dumps({
        "schemaVersion": 1, "id": "fabricated_backpacks_client_probe", "version": "1.0.0",
        "environment": "client",
        "entrypoints": {"client": ["com.kadamitas.fabricatedbackpacks.gametest.QuiltClientSmoke::initialize"]},
        "depends": {"fabricated_backpacks": "*"}
    }).encode()
    return archive(files)


def run(client: bool = False) -> None:
    side = "client" if client else "server"
    receipt = ROOT / "build/verification" / f"quilt-{side}.json"
    receipt.unlink(missing_ok=True)
    quilt = build()
    loader = quilt_loader()
    with ZipFile(loader) as jar:
        launcher = json.loads(jar.read("quilt_installer.json"))
    libraries = launcher["libraries"]
    classpath = [loader] + [maven(dep["name"], dep["url"]) for dep in libraries["common"] + libraries[side]]
    run_dir = Path(mkdtemp(prefix=side + "-", dir=BUILD))
    mods = run_dir / "mods"
    mods.mkdir()
    installed = mods / quilt.name
    shutil.copy2(quilt, installed)
    if client:
        game, assets, index = client_libraries()
        classpath += game
        companion = client_fixture(run_dir, installed, classpath)
        jvm = ["-Dfabricated.backpacks.clientSmoke=true", "--enable-native-access=ALL-UNNAMED"]
        args = ["--version", MINECRAFT, "--accessToken", "offline", "--username", "BackpackTest",
                "--gameDir", str(run_dir), "--assetsDir", str(assets), "--assetIndex", index,
                "--width", "1280", "--height", "800"]
    else:
        classpath += server_libraries()
        (run_dir / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\n", encoding="ascii")
        api = maven("net.fabricmc.fabric-api:fabric-gametest-api-v1:4.0.32+3434d6d95d", FABRIC_MAVEN)
        (mods / api.name).write_bytes(adapt_module(api.read_bytes(), loader_requirements(loader)))
        companion = fixtures()
        report = run_dir / "gametest-results.xml"
        jvm = ["-Djava.awt.headless=true", "-Dfabric-api.gametest", f"-Dfabric-api.gametest.report-file={report}"]
        args = ["nogui"]
    (mods / "backpack-tests.jar").write_bytes(companion)
    launch = run_dir / "launch.args"
    launch.write_text(argfile(["-Xmx3G", *jvm, "-cp", os.pathsep.join(map(str, classpath)),
                               launcher["mainClass"][side], *args]), encoding="utf-8")
    log = run_dir / "console.log"
    print(f"Quilt {side} log: {log}", flush=True)
    started = time.time()
    with log.open("wb") as console:
        result = subprocess.run([java_home(ROOT) / "bin/java", "@" + str(launch)], cwd=run_dir,
                                stdout=console, stderr=subprocess.STDOUT, timeout=600)
    output = log.read_text(encoding="utf-8", errors="replace")
    if (result.returncode or f"Loading Minecraft {MINECRAFT} with Quilt Loader {LOADER}" not in output
            or output.count(f"Loading Fabricated Backpacks on Quilt for Minecraft {MINECRAFT}") != 1
            or output.count("Fabricated Backpacks initialized with") != 1):
        raise RuntimeError(f"Quilt {side} failed (exit {result.returncode}). Inspect {log}\n{output[-3000:]}")
    if client:
        if "FABRICATED_BACKPACKS_MACHINE_CLIENT_PASS" not in output:
            raise RuntimeError(f"Client tests did not finish. Inspect {log}")
        checks = {"screenshots": {name: digest(run_dir / "screenshots" / f"{name}.png")
                                  for name in CAPTURES}}
        print("Quilt client passed the machine and backpack checks")
    else:
        checks = server_report(ROOT, started, report)
        print(f"{checks['mod_server_tests']} backpack GameTests passed on Quilt "
              f"including {len(checks['machine_tests'])} steam engine and conduit tests. Report: {report}")
    result = {"minecraft": MINECRAFT, "quilt_loader": LOADER, "sha256": digest(installed),
              "directory": run_dir.relative_to(ROOT).as_posix(), "side": side, "started": started, **checks}
    write_atomic(run_dir / "verification.json", result)
    write_atomic(receipt, result)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--client", action="store_true", help="Test real screens instead of the headless server")
    run(parser.parse_args().client)
