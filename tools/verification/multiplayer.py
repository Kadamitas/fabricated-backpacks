"""Verify that both reports describe the same launched clients, physical machine and transfer."""
from ipaddress import ip_address
from pathlib import Path
import re

from .files import canonical_uuid, positive_pid, read_object, require
from .screenshots import audit_screenshot

PROFILES = {"host": "BackpackHost", "guest": "BackpackGuest"}
HOST = """ready host-pass automation-ready automation-engine-enabled automation-conduit-ready
automation-filter-observer-ready automation-filter-viewer-synced automation-guest-out-of-range
automation-sides-ready automation-sides-out-of-range automation-mining-ready automation-mining-target-confirmed
automation-mining-energy-resumed automation-host-pass""".split()
GUEST = """guest-connected guest-pass automation-guest-engine-open automation-guest-observed-work
automation-guest-conduit-changed automation-guest-filter-edited automation-guest-menu-revoked
automation-guest-sides-changed automation-guest-sides-revoked automation-guest-mining-aimed
automation-guest-mined-fluid automation-guest-mining-complete""".split()


def fields(record, **expected):
    for key, value in expected.items():
        actual = record.get(key)
        require(type(actual) is type(value) and actual == value,
                f"{record.get('phase', 'session')} expected {key}={value}, got {actual}")


def validate_session(root: Path, record: dict, started: float) -> dict:
    run_id = canonical_uuid(record["run_id"], "multiplayer session")
    scope = record["scope"]
    require(scope in ("automation", "full"), "Invalid multiplayer scope")
    fields(record, host_exit=0, guest_exit=0, passed=True)
    pids = {role: positive_pid(record[f"{role}_pid"], role) for role in PROFILES}
    require(pids["host"] != pids["guest"], "Clients must run in distinct processes")
    directory = root / ".codex-local/client-evidence" / f"multiplayer-{run_id}"
    require(directory.resolve() == directory == Path(record["evidence_dir"]).resolve(),
            "Multiplayer evidence is outside its exact run directory")

    def phase(name, role):
        data = read_object(directory / f"{name}.json", started)
        fields(data, run_id=run_id, scope=scope, phase=name, role=role, pid=pids[role])
        require(type(data.get("recorded_at")) is int and data["recorded_at"] >= int(started * 1000),
                f"Stale multiplayer phase {name}")
        return data

    ready = phase("ready", "host")
    host, guest = phase("host-pass", "host"), phase("guest-pass", "guest")
    fields(host, guest_pid=pids["guest"])
    fields(guest, host_pid=pids["host"])
    host_id = canonical_uuid(ready["host_uuid"], "host profile")
    guest_id = canonical_uuid(guest["guest_uuid"], "guest profile")
    require(host_id != guest_id, "Multiplayer clients used the same profile")
    require(type(ready["port"]) is int and 1 <= ready["port"] <= 65535, "Missing TCP listener")

    if scope == "full":
        require(host.get("stored_emeralds") == 19 and all(
            isinstance(report.get("channels"), str) and report["channels"].strip() for report in (host, guest)),
            "Multiplayer final inventory/audio assertions are incomplete")
        names = ("host-sees-shared-19.png", "guest-inserts-19.png", "guest-sharing-revoked.png")
        return {**record, "screenshots": [audit_screenshot(root, directory / name, started) for name in names]}

    require({path.stem for path in directory.glob("*.json")} == set(HOST + GUEST), "Unexpected multiplayer phases")
    phases = {name: phase(name, role) for role, names in (("host", HOST), ("guest", GUEST)) for name in names}
    fields(phases["guest-connected"], guest_uuid=guest_id, guest_name=PROFILES["guest"])
    fields(ready, host_name=PROFILES["host"])
    captures = set()
    for data, count, required in ((host, 5, "host-live-conduit-filter-viewer-sync.png"),
                                  (guest, 6, "guest-conduit-filter-registry-picker.png")):
        fields(data, passed=True, transport="tcp", tcp_port=ready["port"], host_pid=pids["host"], guest_pid=pids["guest"],
               host_uuid=host_id, guest_uuid=guest_id, host_name=PROFILES["host"], guest_name=PROFILES["guest"])
        require(ip_address(data["tcp_address"]).is_loopback, "Expected local multiplayer")
        require(len(data["checks"]) == 8 and data["checks"] == host["checks"]
                and "guest registry-picker filter edit synchronizes the host's already-open physical-face menu" in data["checks"],
                "Missing multiplayer checks")
        names = data["screenshots"]
        require(len(names) == len(set(names)) == count and required in names, "Missing multiplayer captures")
        for name in names:
            require(re.fullmatch(r"[a-z0-9-]+\.png", name) and name not in captures, "Invalid multiplayer capture")
            audit_screenshot(root, directory / name, started)
            captures.add(name)

    observer = phases["automation-filter-observer-ready"]
    fields(observer, kind="item", face="east", initial_filter_mode="OFF", initial_entries=0)
    ghost = dict(kind="item", face="east", mode="ALLOW", ghost_slot=0, ghost_id="minecraft:cobblestone")
    fields(phases["automation-guest-filter-edited"], **ghost, interaction="mouse_registry_picker",
           query=ghost["ghost_id"], same_menu=True, menu_id=observer["guest_menu_id"])
    fields(phases["automation-filter-viewer-synced"], **ghost, host_menu_id=observer["host_menu_id"],
           guest_menu_id=observer["guest_menu_id"], same_host_menu=True, same_guest_menu=True,
           same_physical_entity=True, unchanged_policies=11, cursors_unchanged=True)
    fields(phases["automation-guest-mined-fluid"], interaction="survival_left_mouse", mask_before=7,
           mask_after=5, client_identity_retained=True)
    resumed = phases["automation-mining-energy-resumed"]
    fields(resumed, mask_before=7, mask_after=5, removed_kind="fluid", server_identity_retained=True,
           host_identity_retained=True, guest_identity_retained=True, drop_deltas={"item": 0, "fluid": 1, "energy": 0})
    delivered = resumed["sink_energy_after_fe"] - resumed["sink_energy_before_fe"]
    require(delivered == resumed["delivered_after_removal_fe"] > 0, "Energy did not resume after strand removal")
    return {**record, "check_count": len(host["checks"]), "phase_count": len(phases),
            "screenshot_count": len(captures), "delivered_after_removal_fe": delivered}
