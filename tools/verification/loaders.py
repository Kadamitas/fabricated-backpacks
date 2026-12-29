"""Run real loader launches and collect only the four verified local builds."""
from pathlib import Path
import re
import shutil
import sys
import time
import tomllib
from zipfile import ZipFile

from .archive import MAX_JAR_BYTES, archive_names
from .clients import verify_jei, verify_walkthrough
from .files import check_fresh, object_json, read_object, require, sha256, write_atomic
from .project import inputs, project_properties, release_coordinates
from .reports import test_source_classes
from .runner import gradle, run
from .screenshots import audit_screenshot

MOD = "fabricated_backpacks"
LOADER_NAMES = ("fabric", "neoforge", "forge", "quilt")
CAPTURES = ("backpack", "steam", "engine-sides", "conduit", "connection")
CLIENT_PASS = "FABRICATED_BACKPACKS_MACHINE_CLIENT_PASS"
LICENSE = "META-INF/LICENSE-fabricated-backpacks.txt"


def artifact_name(loader, version):
    return f"fabricated-backpacks-{loader}-{version}.jar"


def port_path(root, loader, version):
    return root / "ports" / loader / "build/libs" / artifact_name(loader, version)


def audit_port(root, loader, started, fabric):
    version, target = release_coordinates(root)
    path = port_path(root, loader, version)
    check_fresh(path, started, MAX_JAR_BYTES)
    with ZipFile(path) as jar, ZipFile(root / fabric["path"]) as original:
        names = archive_names(jar, loader, test_source_classes(root))
        require(jar.read(LICENSE) == original.read(LICENSE), f"{loader} license mismatch")
        def resources(source):
            return {n for n in source.namelist() if n.startswith(("assets/", "data/")) and not n.endswith("/")}
        shared = resources(original)
        require(shared and shared == resources(jar), f"{loader} assets or data differ")
        require(all(jar.read(n) == original.read(n) for n in shared), f"{loader} resource content mismatch")
        if loader == "quilt":
            meta = object_json(jar.read("fabric.mod.json"), "Quilt entrypoint")
            require(meta["id"] == MOD and meta["version"] == version and meta["depends"]["minecraft"] == target
                    and "quilt_loader" in meta["depends"] and "fabric-api" not in meta["depends"]
                    and "META-INF/NOTICE-Quilt.txt" in names, "Wrong Quilt package")
            # The Quilt packager verifies every module against its pinned upstream bytes.
            require({entry["file"] for entry in meta["jars"]} == {n for n in names if n.endswith(".jar")},
                    "Undeclared or missing Quilt dependency")
        else:
            descriptor = "META-INF/" + ("neoforge." if loader == "neoforge" else "") + "mods.toml"
            meta = tomllib.loads(jar.read(descriptor).decode("utf-8"))
            mod, = meta["mods"]
            deps = {entry["modId"]: entry["versionRange"] for entry in meta["dependencies"][MOD]}
            expected = project_properties(root / "ports" / loader)[loader + "_version"]
            require(mod["modId"] == MOD and mod["version"] == version and meta["license"] == "MIT"
                    and deps["minecraft"] == f"[{target}]" and deps[loader] == f"[{expected},)",
                    f"Unexpected {loader} version or dependencies")
            require("fabric.mod.json" not in names and not any(n.endswith(".jar") for n in names),
                    f"Unexpected dependency in {loader}")
            for name in names:
                if name.endswith(".class"):
                    data = jar.read(name)
                    require(b"net/fabricmc/" not in data and b"team/reborn/" not in data,
                            f"Non-native API in {loader}: {name}")
        require("com/kadamitas/fabricatedbackpacks/FabricatedBackpacks.class" in names,
                f"Missing {loader} entry class")
    return {"path": path.relative_to(root).as_posix(), "sha256": sha256(path), "entries": len(names),
            "version": version, "minecraft": target, "shared_resources": len(shared)}


def native_checks(root, loader, clients):
    output = root / "build/verification"
    args = ("-p", "ports/" + loader)
    log = output / f"{loader}-server.log"
    report = gradle(root, *args, "build", "jar", "--rerun", "runGameTestServer", "--rerun", log=log)
    require("Fabricated Backpacks initialized with" in report, f"{loader} did not load")
    source = root / "ports/shared/src/serverGameTest/java/com/kadamitas/fabricatedbackpacks/gametest/MachineGameTests.java"
    names = re.findall(r'registry\.accept\(BackpackRegistry\.id\("([a-z0-9_]+)"\)', source.read_text(encoding="utf-8"))
    # The game includes minecraft:always_pass in both native environments.
    require(names and f"All {len(names) + 1} required tests passed" in report, f"Incomplete {loader} GameTests. See {log}")
    checks = {"mod_server_tests": len(names), "scenarios": names, "server_log": log.relative_to(root).as_posix()}
    if clients:
        start = time.time()
        jei = ("-PwithJei=true",) if loader == "neoforge" else ()
        log = output / f"{loader}-client.log"
        report = gradle(root, *args, "runClient", "--rerun", "-PclientSmoke=true", *jei, log=log)
        require(CLIENT_PASS in report and (not jei or "Starting JEI GUI" in report),
                f"Missing {loader} client checks. See {log}")
        folder = root / "ports" / loader / "build/client-smoke/screenshots"
        checks["screenshots"] = [audit_screenshot(root, folder / f"{name}.png", start) for name in CAPTURES]
        checks["client_log"] = log.relative_to(root).as_posix()
    return checks


def quilt_checks(root, clients):
    results = {}
    for side in ("server", "client") if clients else ("server",):
        started = time.time()
        run(root, sys.executable, "ports/quilt/smoke.py", *(["--client"] if side == "client" else []))
        receipt = read_object(root / f"build/verification/quilt-{side}.json", started)
        version, target = release_coordinates(root)
        require(receipt["side"] == side and receipt["minecraft"] == target
                and receipt["sha256"] == sha256(port_path(root, "quilt", version)),
                "The installed Quilt JAR differs from the build")
        if side == "client":
            folder = (root / receipt["directory"]).resolve()
            require(folder.is_relative_to((root / "ports/quilt/build").resolve()), "Unexpected Quilt test directory")
            for name in CAPTURES:
                capture = audit_screenshot(root, folder / "screenshots" / f"{name}.png", started)
                require(capture["sha256"] == receipt["screenshots"][name], "Quilt screenshot changed")
        results[side] = receipt
    return results


def fabric_clients(root, started, run_id):
    output = root / "build/verification"
    log = output / "new-player.log"
    report = gradle(root, "runClientGameTest", "--rerun", "-PclientScenario=new_player", log=log)
    require("FABRICATED_BACKPACKS_NEW_PLAYER_PASS" in report and "FABRICATED_BACKPACKS_QA_PACKS_PASS" in report,
            f"Player walkthrough or generated test packs failed. See {log}")
    folder = root / "build/run/clientGameTest/screenshots"
    destination = output / "new-player" / run_id
    destination.mkdir(parents=True, exist_ok=True)
    captures = {}
    for path in sorted(folder.glob("*.png")):
        name = path.stem.partition("_")[2]
        require(name and name not in captures, f"Unexpected or repeated walkthrough image {path.name}")
        copy = destination / path.name
        shutil.copy2(path, copy)
        captures[name] = audit_screenshot(root, copy, started)
    require({"first-open", "quick-guide", "small-smelting", "small-jukebox", "small-refill", "check-sharing",
             "small-tank", "pump-held-bags", "item-groups", "liquid-groups", "trash-liquid", "pick-liquid",
             "pump-water", "ready-network", "empty-saved-spot", "move-items", "organize-items",
             "first-upgrade", "pump-options"} <= captures.keys(),
            "Missing first-use or narrow layout captures")
    for scenario in ("full", "restart", "automation_jei"):
        options = ("-PwithJei=true",) if scenario == "automation_jei" else ()
        gradle(root, "runClientGameTest", "--rerun", f"-PclientScenario={scenario}", *options,
               log=output / f"fabric-{scenario}.log")
    run(root, sys.executable, "tools/multiplayer.py", "--scenario", "full")
    return {"new_player": captures, **verify_walkthrough(root, started), "jei": verify_jei(root, started)}


def collect(root, report, clients):
    """Build a matching set of test artifacts. This is separate from manual release approval."""
    version, target = release_coordinates(root)
    started = report["started"]
    artifacts = {"fabric": report["artifact"]}
    checks = {"fabric": {key: report[key] for key in ("unit_tests", "mod_server_tests", "machine_tests")}}
    if clients:
        checks["fabric"]["clients"] = fabric_clients(root, started, report["run_id"])
    checks["quilt"] = quilt_checks(root, clients)
    require(checks["quilt"]["server"]["mod_server_tests"] == report["mod_server_tests"],
            "Quilt and Fabric did not run the same server suite")
    for loader in ("neoforge", "forge"):
        checks[loader] = native_checks(root, loader, clients)
    for loader in ("neoforge", "forge", "quilt"):
        artifacts[loader] = audit_port(root, loader, started, artifacts["fabric"])
    require(inputs(root) == report["inputs"], "Source/build inputs changed during the loader checks")
    folder = root / "build/loaders" / version
    folder.mkdir(parents=True, exist_ok=True)
    lines = []
    for loader in LOADER_NAMES:
        artifact = artifacts[loader]
        path = folder / artifact_name(loader, version)
        shutil.copyfile(root / artifact["path"], path)
        require(sha256(path) == artifact["sha256"], f"Artifact changed during collection: {path}")
        artifact["collected"] = path.relative_to(root).as_posix()
        lines.append(f"{artifact['sha256']}  {path.name}\n")
    (folder / "SHA256SUMS").write_text("".join(lines), encoding="ascii", newline="\n")
    write_atomic(root / "build/verification/loaders.json", {
        "run_id": report["run_id"], "minecraft": target, "version": version, "verified_at": time.time(),
        "clients": clients, "passed": True, "artifacts": artifacts, "checks": checks,
    })
    print(f"All four loaders passed. Test builds and SHA256SUMS are in {folder}")
