#!/usr/bin/env python3
"""Run the current checkout's checks or verify reports produced by individual commands."""
import argparse
import math
import sys
import time
import uuid
from pathlib import Path

from verification.archive import audit_jar
from verification.clients import verify_clients, verify_machines
from verification.files import canonical_uuid, object_json, require, write_atomic
from verification.project import ROOT, inputs, release_coordinates
from verification.reports import server_report, unit_report

RECEIPTS = {"unit-and-server": "automated.json", "machines": "machines.json", "release": "release.json"}


def begin(root: Path) -> None:
    output = root / "build/verification"
    for filename in (*RECEIPTS.values(), "start.json", "loaders.json"):
        (output / filename).unlink(missing_ok=True)
    snapshot = inputs(root)
    run = {"schema": 1, "run_id": str(uuid.uuid4()), "started": time.time(), "inputs": snapshot}
    write_atomic(output / "start.json", run)
    print(f"Started {run['run_id']} with {len(snapshot)} input files", flush=True)


def verify(root: Path, scope="unit-and-server", *, jei=False, multiplayer=False) -> dict:
    run = object_json((root / "build/verification/start.json").read_bytes(), "verification start")
    require(run.get("schema") == 1 and scope in RECEIPTS, "Unknown verification format or scope")
    canonical_uuid(run.get("run_id"), "verification start")
    started = run.get("started")
    require(type(started) in (int, float) and math.isfinite(started) and 0 < started <= time.time(),
            "Invalid verification start time")
    require(inputs(root) == run.get("inputs"), "Source/build inputs changed after verification began")
    artifact = audit_jar(root, started, *release_coordinates(root))
    result = {**unit_report(root, started), **server_report(root, started), "artifact": artifact}
    if scope == "release":
        result["client"] = verify_clients(root, started, artifact)
    elif scope == "machines":
        require(result["machine_tests"], "No machine GameTests ran")
        result["client"] = verify_machines(root, started, jei, multiplayer)
    return {**run, **result, "scope": scope, "verified_at": time.time(), "passed": True}


def check(root: Path, scope: str, **options) -> dict:
    target = root / "build/verification" / RECEIPTS[scope]
    target.unlink(missing_ok=True)
    report = verify(root, scope, **options)
    write_atomic(target, report)
    print(f"{report['unit_tests']} unit cases, {report['mod_server_tests']} mod GameTests, "
          f"{len(report['machine_tests'])} steam and conduit scenarios")
    print(f"{scope} passed. Report at {target}")
    print("JAR SHA-256", report["artifact"]["sha256"])
    return report


def execute(root: Path, scope: str, *, jei=False, multiplayer=False) -> dict:
    from verification.runner import gradle, minecraft_jar, run
    begin(root)
    run(root, sys.executable, "tools/generate_assets.py", "--check")
    gradle(root, "--no-build-cache", "--rerun-tasks", "test", "runGameTest", "build")
    run(root, sys.executable, "tools/test_assets.py", "--minecraft-jar", str(minecraft_jar(root)))
    if scope == "machines":
        for scenario in ("automation", "automation_restart"):
            gradle(root, "runClientGameTest", "--rerun", f"-PclientScenario={scenario}")
        if jei:
            gradle(root, "runClientGameTest", "--rerun", "-PclientScenario=automation_jei", "-PwithJei=true")
        if multiplayer:
            run(root, sys.executable, "tools/multiplayer.py", "--scenario", "automation")
    return check(root, scope, jei=jei, multiplayer=multiplayer)


def main(argv=None, *, root=ROOT) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="mode", required=True)
    modes.add_parser("begin", help="start a fresh verification record for manual commands")
    modes.add_parser("run", help="run unit, server, build and resource checks")
    machines = modes.add_parser("machines", help="also run a real machine client and separate-JVM restart")
    machines.add_argument("--jei", action="store_true", help="also run the pinned JEI drag-and-drop scenario")
    machines.add_argument("--multiplayer", action="store_true", help="also run two local TCP clients")
    loaders = modes.add_parser("loaders", help="build, run and verify all four mod loaders")
    loaders.add_argument("--clients", action="store_true", help="also run the UI, restart, JEI and two-player checks")
    audit = modes.add_parser("check", help="verify existing results against the current record")
    audit.add_argument("--release", action="store_true", help="require full client, multiplayer and installed-JAR evidence")
    args = parser.parse_args(argv)
    try:
        if args.mode == "begin":
            begin(root)
        elif args.mode == "loaders":
            from verification.loaders import collect
            collect(root, execute(root, "unit-and-server"), args.clients)
        elif args.mode == "check":
            check(root, "release" if args.release else "unit-and-server")
        else:
            execute(root, "machines" if args.mode == "machines" else "unit-and-server",
                    jei=getattr(args, "jei", False), multiplayer=getattr(args, "multiplayer", False))
    except Exception as error:
        print(f"Verification rejected ({type(error).__name__}): {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
