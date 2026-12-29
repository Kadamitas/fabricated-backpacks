#!/usr/bin/env python3
"""Run the two real Minecraft clients prepared by Loom in isolated directories."""
import argparse
from contextlib import ExitStack
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import uuid

from verification.files import canonical_uuid, object_json, require, sha256, write_atomic
from verification.multiplayer import PROFILES, fields, validate_session
from verification.project import ROOT, release_coordinates
from verification.runner import argfile, gradle

BASE = ROOT / ".codex-local/client-evidence"
FLAGS = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def read(path):
    return object_json(path.read_bytes(), str(path))


def snapshot(paths):
    result = {}
    for path in sorted(paths):
        if path.is_dir():
            result[str(path)] = {p.relative_to(path).as_posix(): sha256(p) for p in path.rglob("*") if p.is_file()}
        elif path.is_file():
            result[str(path)] = sha256(path)
        else:
            require(path.suffix != ".jar", f"Missing runtime library {path}")
            result[str(path)] = None
    return result


def prepare(args, launch):
    gradle(ROOT, "prepareMultiplayerClients", f"-PmultiplayerRunId={args.run_id}",
           f"-PmultiplayerScenario={args.scenario}", java=args.java_home)
    loom = read(launch / "loom.json")
    files = {launch / "loom.json", ROOT / "src/gametest/resources"}
    for role, profile in PROFILES.items():
        cmd = loom["commands"][role]
        program = cmd["program"]
        require(program.count("--username") == 1 and program[program.index("--username") + 1] == profile,
                f"Unexpected {role} profile")
        jvm = cmd["jvm"]
        prefix = "-Dfabric.dli.config="
        config, = (token for token in jvm if token.startswith(prefix))
        source = re.sub(r"@@([0-9a-fA-F]{4})", lambda m: chr(int(m[1], 16)), config[len(prefix):])
        local = launch / f"{role}-dev-launch.cfg"
        shutil.copyfile(source, local)
        encoded = re.sub(r" |(?<=@)@", lambda m: f"@@{ord(m[0]):04x}", str(local))
        jvm[jvm.index(config)] = prefix + encoded
        jvm.extend(["-classpath", os.pathsep.join(cmd["classpath"])])
        files.update(map(Path, cmd["classpath"]))
        files.update((local, Path(cmd["java"])))
        directory = launch / role
        directory.mkdir()
        # The project's Fabric test configuration accepts the EULA for these test worlds.
        (directory / "eula.txt").write_text("eula=true\n", encoding="utf-8")
        for suffix, tail in (("", [cmd["main"], *program]), ("-probe", ["-version"])):
            path = launch / f"{role}{suffix}.args"
            path.write_text(argfile([*jvm, *tail]), encoding="utf-8", newline="\n")
            files.add(path)
    write_atomic(launch / "launch.json", {"run_id": args.run_id, "scope": args.scenario,
                                          "files": snapshot(files)})


def validate(args, launch):
    manifest = read(launch / "launch.json")
    fields(manifest, run_id=args.run_id, scope=args.scenario)
    require(snapshot(set(map(Path, manifest["files"]))) == manifest["files"], "Prepared runtime changed. Prepare a fresh run.")
    loom = read(launch / "loom.json")
    version, target = release_coordinates(ROOT)
    fields(loom, schema=3, run_id=args.run_id, scope=args.scenario, project=str(ROOT),
           mod_version=version, minecraft_version=target)
    for role in PROFILES:
        cmd = loom["commands"][role]
        tokens = cmd["jvm"]
        for key, expected in (("clientScenario", f"multiplayer_{role}"), ("multiplayerScope", args.scenario),
                              ("multiplayerRunId", args.run_id)):
            require(f"-Dfabricated.backpacks.{key}={expected}" in tokens, f"Incorrect {key} for {role}")
        require((launch / role).resolve() == launch / role, "Invalid multiplayer directory")
        require(not (launch / f"{role}-process.json").exists(), "This run was already started")
        with (launch / f"{role}-probe.log").open("wb") as log:
            subprocess.run([cmd["java"], "@" + str(launch / f"{role}-probe.args")], cwd=launch / role,
                           stdout=log, stderr=subprocess.STDOUT, check=True, timeout=60, creationflags=FLAGS)
    return loom["commands"]


def stop(process):
    if process.poll() is None:
        process.terminate()
        try:
            process.wait(timeout=10)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()


def play(args, launch, evidence, commands):
    processes = {}
    started = time.time()
    deadline = time.monotonic() + args.timeout

    def start(role, resources):
        cmd = commands[role]
        log = resources.enter_context((launch / f"{role}.log").open("xb"))
        proc = subprocess.Popen([cmd["java"], "@" + str(launch / f"{role}.args")], cwd=launch / role,
                                env={**os.environ, **cmd["environment"]}, stdout=log, stderr=subprocess.STDOUT,
                                creationflags=FLAGS)
        resources.callback(stop, proc)
        processes[role] = proc
        write_atomic(launch / f"{role}-process.json", {"run_id": args.run_id, "scope": args.scenario,
                                                       "role": role, "pid": proc.pid})
        print(f"Started {role} PID {proc.pid}", flush=True)

    def wait_for_clients():
        for role, proc in processes.items():
            failure = evidence / f"{role}-failure.json"
            if failure.is_file():
                raise RuntimeError(f"{role} reported {read(failure)['failure']}")
            if proc.poll() not in (None, 0):
                raise RuntimeError(f"{role} exited with {proc.returncode}. Inspect {launch / (role + '.log')}")
        if time.monotonic() > deadline:
            raise TimeoutError(f"Multiplayer timed out. Inspect {launch}")
        time.sleep(0.2)

    with ExitStack() as resources:
        start("host", resources)
        while not (evidence / "ready.json").is_file():
            require(processes["host"].poll() is None, "Host exited before opening its TCP listener")
            wait_for_clients()
        ready = read(evidence / "ready.json")
        fields(ready, run_id=args.run_id, phase="ready", scope=args.scenario, role="host", pid=processes["host"].pid)
        require(type(ready["port"]) is int and 1 <= ready["port"] <= 65535, "Invalid host port")
        start("guest", resources)
        while any(proc.poll() is None for proc in processes.values()):
            wait_for_clients()
    result = {"run_id": args.run_id, "scope": args.scenario, "evidence_dir": str(evidence), "passed": True,
              "completed_at": datetime.now(timezone.utc).isoformat(), "launch_manifest": str(launch / "launch.json")}
    for role, proc in processes.items():
        result[f"{role}_pid"] = proc.pid
        result[f"{role}_exit"] = proc.returncode
    return validate_session(ROOT, result, started)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scenario", choices=("full", "automation"), default="full")
    parser.add_argument("--run-id", default=str(uuid.uuid4()))
    parser.add_argument("--timeout", type=int, default=900)
    parser.add_argument("--java-home")
    parser.add_argument("--prepare-only", action="store_true")
    parser.add_argument("--skip-prepare", action="store_true")
    args = parser.parse_args()
    name = "multiplayer-automation" if args.scenario == "automation" else "multiplayer"
    gate = ROOT / f"build/verification/{name}.json"
    if not args.prepare_only:
        gate.unlink(missing_ok=True)
    run_id = canonical_uuid(args.run_id, "multiplayer")
    require(120 <= args.timeout <= 3600, "Timeout must be between 120 and 3600 seconds")
    launch = BASE / f"multiplayer-launch-{run_id}"
    evidence = BASE / f"multiplayer-{run_id}"
    require(launch.resolve() == launch and not evidence.exists(), "A fresh, isolated multiplayer directory is required")
    if not args.skip_prepare:
        require(not launch.exists(), "Choose a new UUID or use --skip-prepare for an unused launch")
        prepare(args, launch)
    commands = validate(args, launch)
    print(f"Prepared {args.scenario} in {launch}", flush=True)
    if args.prepare_only:
        return
    result = play(args, launch, evidence, commands)
    write_atomic(launch / "multiplayer-result.json", result)
    write_atomic(gate, result)
    print("Multiplayer passed", gate)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        sys.exit(f"Multiplayer verification failed: {error}")
