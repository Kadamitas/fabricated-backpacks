"""Read each target from the checkout being checked, including synthetic test trees."""
from pathlib import Path
import re

from .files import require, sha256

ROOT = Path(__file__).resolve().parents[2]
VERSION_PATTERN = re.compile(
    r"[0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?(?:\+[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?"
)
MINECRAFT_VERSION_PATTERN = re.compile(r"[0-9]+(?:\.[0-9]+){1,2}(?:[-+][0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?")


def project_properties(root: Path) -> dict[str, str]:
    path = root / "gradle.properties"
    require(path.is_file(), "Missing gradle.properties")
    properties: dict[str, str] = {}
    for number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        require("=" in line, f"Malformed gradle.properties line {number}")
        key, value = (part.strip() for part in line.split("=", 1))
        require(re.fullmatch(r"[A-Za-z0-9_.-]+", key) is not None and bool(value),
                f"Malformed gradle.properties line {number}")
        require(key not in properties, f"Duplicate gradle.properties key: {key}")
        properties[key] = value
    return properties


def release_coordinates(root: Path) -> tuple[str, str]:
    properties = project_properties(root)
    version = properties.get("mod_version")
    minecraft = properties.get("minecraft_version")
    require(isinstance(version, str) and VERSION_PATTERN.fullmatch(version) is not None,
            "Missing or invalid mod_version in gradle.properties")
    require(isinstance(minecraft, str) and MINECRAFT_VERSION_PATTERN.fullmatch(minecraft) is not None,
            "Missing or invalid minecraft_version in gradle.properties")
    require(version.endswith(f"+mc{minecraft}"),
            "mod_version must identify the configured Minecraft target")
    return version, minecraft


def inputs(root: Path) -> dict[str, str]:
    required = ("build.gradle", "settings.gradle", "gradle.properties", "gradlew", "gradlew.bat", "LICENSE", ".gitattributes", ".gitignore")
    files = [root / name for name in required]
    for path in files:
        require(path.is_file(), f"Missing required source/build input: {path.name}")
    files.extend(root / name for name in ("README.md", "CHANGELOG.md") if (root / name).is_file())
    for directory in ("src", "gradle", "tools", ".github"):
        files.extend(path for path in (root / directory).rglob("*")
                     if path.is_file() and "__pycache__" not in path.parts and path.suffix not in (".pyc", ".pyo"))
    ports = root / "ports"
    files.extend(path for path in ports.glob("*") if path.is_file())
    for platform in ("quilt", "shared", "neoforge", "forge"):
        folder = ports / platform
        files.extend(path for path in folder.glob("*") if path.is_file())
        files.extend(path for path in (folder / "src").rglob("*") if path.is_file())
    for path in files:
        require(not path.is_symlink() and path.resolve().is_relative_to(root.resolve()), f"Input leaves the project: {path}")
    return {path.relative_to(root).as_posix(): sha256(path) for path in sorted(set(files))}
