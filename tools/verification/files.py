"""Strict, bounded readers for local evidence and atomic receipt writes."""
import hashlib
import json
import os
from pathlib import Path
import re
import uuid

MAX_EVIDENCE_BYTES = 64 * 1024 * 1024


def require(condition: bool, message: str) -> None:
    if not condition:
        raise ValueError(message)


def sha256(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def object_json(data: bytes | str, context: str) -> dict:
    def unique(pairs: list[tuple[str, object]]) -> dict:
        result = {}
        for key, value in pairs:
            require(key not in result, f"Duplicate JSON key {key!r} in {context}")
            result[key] = value
        return result

    def constant(value: str) -> None:
        raise ValueError(f"Non-finite JSON number {value} in {context}")

    result = json.loads(data, object_pairs_hook=unique, parse_constant=constant)
    require(isinstance(result, dict), f"Expected a JSON object in {context}")
    return result


def positive_pid(value: object, context: str) -> int:
    require(type(value) is int and value > 0, f"Invalid process ID in {context}")
    return value


def canonical_uuid(value: object, context: str) -> str:
    require(isinstance(value, str) and str(uuid.UUID(value)) == value, f"Invalid canonical run/profile UUID in {context}")
    return value


def check_fresh(path: Path, started: float, limit: int = MAX_EVIDENCE_BYTES) -> None:
    require(path.is_file(), f"Missing evidence: {path}")
    status = path.stat()
    require(status.st_mtime_ns >= int(started * 1_000_000_000), f"Evidence predates this verification run: {path}")
    require(0 < status.st_size <= limit, f"Empty or oversized evidence: {path}")


def read_fresh(path: Path, started: float) -> bytes:
    check_fresh(path, started)
    return path.read_bytes()


def read_object(path: Path, started: float) -> dict:
    return object_json(read_fresh(path, started), str(path))


def write_atomic(path: Path, record: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_name("." + path.name + "." + str(uuid.uuid4()) + ".tmp")
    with temporary.open("x", encoding="utf-8") as stream:
        json.dump(record, stream, indent=2, allow_nan=False)
        stream.write("\n")
    os.replace(temporary, path)
