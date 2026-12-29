"""Package a verified four-loader build, keeping the automated and manual scopes distinct."""
from pathlib import Path
import argparse
import shutil
import sys
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "tools"))

from verify_evidence import verify
from verification.clients import verify_jei, verify_walkthrough
from verification.files import read_object, require, sha256, write_atomic
from verification.loaders import CAPTURES, LOADER_NAMES, artifact_name, audit_port
from verification.project import ROOT, release_coordinates
from verification.screenshots import audit_screenshot


def release_checks(root):
    version, game = release_coordinates(root)
    record = verify(root)
    started = record["started"]
    matrix = read_object(root / "build/verification/loaders.json", started)
    require(matrix["passed"] is True and matrix["clients"] is True
            and matrix["run_id"] == record["run_id"] and matrix["version"] == version
            and matrix["minecraft"] == game, "Run all loader and client checks on this build first")
    clients = verify_walkthrough(root, started)
    clients["jei"] = verify_jei(root, started)
    walkthrough = matrix["checks"]["fabric"]["clients"]
    require(all(walkthrough[key] == value for key, value in clients.items()),
            "Client evidence changed after the loader checks")
    for image in walkthrough["new_player"].values():
        require(audit_screenshot(root, root / image["path"], started) == image, "Walkthrough screenshot changed")
    summaries = {}
    for loader in LOADER_NAMES:
        checks = matrix["checks"][loader]
        jar = record["artifact"] if loader == "fabric" else audit_port(root, loader, started, record["artifact"])
        require(jar["sha256"] == matrix["artifacts"][loader]["sha256"], f"Changed {loader} JAR")
        if loader == "quilt":
            for side in ("server", "client"):
                require(checks[side]["sha256"] == jar["sha256"], "Wrong installed Quilt JAR")
            folder = root / checks["client"]["directory"] / "screenshots"
            for name in CAPTURES:
                capture = audit_screenshot(root, folder / f"{name}.png", started)
                require(capture["sha256"] == checks["client"]["screenshots"][name], "Quilt screenshot changed")
            tests = checks["server"]["mod_server_tests"]
        else:
            tests = checks["mod_server_tests"]
            if loader != "fabric":
                images = checks["screenshots"]
                require({Path(image["path"]).stem for image in images} == set(CAPTURES),
                        f"Missing {loader} client captures")
                for image in images:
                    require(audit_screenshot(root, root / image["path"], started) == image,
                            f"Changed {loader} screenshot")
        require(tests > 0, f"No {loader} server tests")
        summaries[loader] = {
            "schema": 1, "scope": "release-automated", "run_id": record["run_id"],
            "verified_at": matrix["verified_at"], "passed": True,
            "artifact": {"loader": loader, "version": version, "minecraft": game, "sha256": jar["sha256"]},
            "server_tests": tests,
            "loader_client": {"passed": True, "scenario": "full" if loader == "fabric" else "machines"},
            "shared_gameplay": {"loader": "fabric", "unit_tests": record["unit_tests"],
                                "machine_tests": len(record["machine_tests"])},
            "client": {"loader": "fabric", "manual": None,
                       **{key: {"passed": item["passed"]} for key, item in clients.items()}},
        }
    return version, summaries


def bundle(root, destination):
    version, receipts = release_checks(root)
    prefix = "fabricated-backpacks-" + version
    files = {}
    for loader, report in receipts.items():
        source = root / "build/loaders" / version / artifact_name(loader, version)
        require(sha256(source) == report["artifact"]["sha256"], f"Changed {loader} copy")
        files[prefix + ".jar" if loader == "fabric" else source.name] = (source, report)
    sources = root / "build/libs" / (prefix + "-sources.jar")
    with ZipFile(sources) as jar:
        require(jar.testzip() is None and any(n.endswith("/FabricatedBackpacks.java") for n in jar.namelist()),
                "Invalid Fabric sources archive")
    files[sources.name] = (sources, None)
    folder = destination / version
    folder.mkdir(parents=True, exist_ok=True)
    require({p.name for p in folder.glob("*.jar")} <= files.keys(), "Unexpected JAR in release folder")
    lines = []
    for name, (source, report) in files.items():
        target = folder / name
        shutil.copyfile(source, target)
        digest = sha256(target)
        require(digest == (report["artifact"]["sha256"] if report else sha256(source)), "Copy failed")
        line = f"{digest}  {name}\n"
        (folder / (name + ".sha256")).write_text(line, encoding="ascii", newline="\n")
        if report:
            write_atomic(folder / (name + ".release.json"), report)
        lines.append(line)
    (folder / "SHA256SUMS").write_text("".join(lines), encoding="ascii", newline="\n")
    print(f"Verified {version} on {', '.join(receipts)}. Release folder: {folder}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", type=Path, default=ROOT)
    parser.add_argument("--output", type=Path, default=ROOT / "release")
    options = parser.parse_args()
    bundle(options.project.resolve(), options.output.resolve())
