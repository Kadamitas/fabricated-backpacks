"""Keep focused automation runs separate from full client and installed-JAR acceptance."""
from pathlib import Path

from .files import positive_pid, read_object, require
from .multiplayer import validate_session
from .screenshots import audit_screenshot, relative_screenshot


def verify_walkthrough(root: Path, started: float) -> dict:
    client = root / ".codex-local/client-evidence"
    output = root / "build/verification"
    full = read_object(client / "full-pass.json", started)
    restart = read_object(client / "restart-pass.json", started)
    require(full.get("passed") is True and restart.get("passed") is True, "Client acceptance did not finish successfully")
    full_pid = positive_pid(full.get("pid"), "full client")
    writer = positive_pid(restart.get("writer_pid"), "restart writer")
    reader = positive_pid(restart.get("reader_pid"), "restart reader")
    require(full_pid == writer and reader != writer, "Restart was not a separate JVM for the tested world")
    require(isinstance(full.get("checks"), list) and full["checks"]
            and all(isinstance(check, str) and check.strip() for check in full["checks"]), "Full client acceptance has no specific checks")
    for directory in ("full-screenshots", "restart-screenshots"):
        screenshots = sorted((client / directory).glob("*.png"))
        require(bool(screenshots), f"Missing client screenshots: {directory}")
        for screenshot in screenshots:
            audit_screenshot(root, screenshot, started)
    record = read_object(output / "multiplayer.json", started)
    require(record["scope"] == "full", "Full multiplayer run required")
    multiplayer = validate_session(root, record, started)
    return {"full": full, "restart": restart, "multiplayer": multiplayer}


def verify_clients(root: Path, started: float, artifact: dict) -> dict:
    result = verify_walkthrough(root, started)
    manual = read_object(root / "build/verification/manual.json", started)
    require(manual.get("passed") is True and manual.get("artifact_sha256") == artifact["sha256"],
            "Manual installed-JAR acceptance is missing or for another binary")
    observations = manual.get("observations")
    require(isinstance(observations, list) and bool(observations)
            and all(isinstance(value, str) and value.strip() for value in observations), "Manual acceptance needs specific observations")
    screenshots = manual.get("screenshots")
    require(isinstance(screenshots, list) and bool(screenshots), "Manual acceptance needs screenshots")
    resolved = [relative_screenshot(root, value) for value in screenshots]
    require(len(set(resolved)) == len(resolved), "Manual acceptance repeats a screenshot")
    manual["verified_screenshots"] = [audit_screenshot(root, path, started) for path in resolved]
    return {**result, "manual": manual}


def _receipt(root, started, name, scope="automation"):
    client = root / ".codex-local/client-evidence"
    data = read_object(client / f"{name}-pass.json", started)
    require(data.get("scope") == scope and data.get("passed") is True,
            f"{name} did not pass in the requested scope")
    require(type(data.get("recorded_at")) is int and data["recorded_at"] >= int(started * 1000),
            f"{name} receipt predates this run")
    checks = data.get("checks")
    require(isinstance(checks, list) and checks and all(isinstance(c, str) and c.strip() for c in checks),
            f"Missing {name} observations")
    screenshots = sorted((client / f"{name}-screenshots").glob("*.png"))
    require(screenshots, f"No {name} screenshots")
    data["screenshots"] = [audit_screenshot(root, path, started) for path in screenshots]
    return data

def verify_jei(root: Path, started: float) -> dict:
    from .project import project_properties
    adapter = _receipt(root, started, "automation-jei", "automation_jei")
    require(adapter.get("jei_version") == project_properties(root)["jei_version"], "Wrong JEI version")
    return adapter


def verify_machines(root: Path, started: float, jei: bool, multiplayer: bool) -> dict:
    native = _receipt(root, started, "automation")
    restart = _receipt(root, started, "automation-restart")
    writer = positive_pid(native.get("pid"), "machine client")
    require(positive_pid(restart.get("writer_pid"), "machine writer") == writer and
            positive_pid(restart.get("reader_pid"), "machine reader") != writer,
            "Restart must read this run's world in another JVM")
    result = {"automation": native, "restart": restart}
    if jei:
        result["jei"] = verify_jei(root, started)
    if multiplayer:
        gate = read_object(root / "build/verification/multiplayer-automation.json", started)
        require(gate["scope"] == "automation", "Machine multiplayer run required")
        result["multiplayer"] = validate_session(root, gate, started)
    return result
