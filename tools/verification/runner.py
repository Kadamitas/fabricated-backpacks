"""Locate the configured Java toolchain and run one Gradle task group at a time."""
import os
from pathlib import Path
import re
import shutil
import subprocess

from .project import release_coordinates


def gradle_home():
    return Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")).expanduser()


def minecraft_jar(root):
    _, target = release_coordinates(root)
    return gradle_home() / "caches/fabric-loom" / target / "minecraft-client.jar"


def java_home(root, explicit=None):
    build = (root / "build.gradle").read_text(encoding="utf-8")
    version = re.search(r"toolchain\.languageVersion\s*=\s*JavaLanguageVersion\.of\((\d+)\)", build)
    if not version:
        raise ValueError("Could not determine the JDK from build.gradle")
    major = version[1]
    candidates = []
    if os.environ.get("JAVA_HOME"):
        candidates.append(Path(os.environ["JAVA_HOME"]))
    if compiler := shutil.which("javac"):
        candidates.append(Path(compiler).resolve().parents[1])
    candidates.extend(sorted((gradle_home() / "jdks").glob("*"), reverse=True))
    for home in ([Path(explicit)] if explicit else candidates):
        compiler = home / "bin" / ("javac.exe" if os.name == "nt" else "javac")
        if compiler.is_file() and (home / "release").is_file():
            if re.search(rf'^JAVA_VERSION="{major}[.+"]', (home / "release").read_text(), re.M):
                return home.resolve()
    raise ValueError(f"Set JAVA_HOME to a JDK {major} installation")


def run(root, *command, env=None):
    print("Running", *command, flush=True)
    subprocess.run(command, cwd=root, env=env, check=True)


def gradle(root, *args, java=None, log=None):
    env = os.environ.copy()
    env["JAVA_HOME"] = str(java_home(root, java))
    wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    command = (str(wrapper), "--console=plain", "--daemon", "--parallel", "--max-workers=24", *args)
    if log is None:
        run(root, *command, env=env)
        return
    log.parent.mkdir(parents=True, exist_ok=True)
    print("Running", *command, "log:", log, flush=True)
    with log.open("wb") as output:
        result = subprocess.run(command, cwd=root, env=env, stdout=output, stderr=subprocess.STDOUT)
    text = log.read_text(encoding="utf-8", errors="replace")
    if result.returncode:
        raise RuntimeError(f"Gradle failed, see {log}\n{text[-2500:]}")
    return text


def argfile(tokens):
    lines = []
    for token in tokens:
        if any(c in token for c in "\0\r\n"):
            raise ValueError("Unsupported Java argument")
        lines.append('"' + token.replace("\\", "\\\\").replace('"', '\\"') + '"\n')
    return "".join(lines)
