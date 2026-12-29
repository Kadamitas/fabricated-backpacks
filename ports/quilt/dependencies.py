"""Resolve pinned Quilt inputs from the Gradle cache or their upstream repositories."""
from hashlib import sha256
import os
from pathlib import Path
import shutil
from tempfile import TemporaryDirectory
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUILD = HERE / "build"
GRADLE = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")).resolve()
MINECRAFT = "26.4.1"
API = "0.170.1+26.4.1"
LOADER = "0.30.2"
QUILT_MAVEN = "https://maven.quiltmc.org/repository/release/"
FABRIC_MAVEN = "https://maven.fabricmc.net/"

# Includes the libraries requested by quilt_installer.json for dedicated servers.
DIGESTS = {
    "fabric-api": "f12968c58ba86ada3840f3cab59db7e695974498b7aa85f7b8c759201a1f977b",
    "quilt-loader": "273033b1e92793e87f4800b02c6f3d8a89e14cbb71a8087a1f008837f24ab945",
    "quilt-config": "891fe9eb45fa8bd83e27925264e75e9b2e592d3ead7e494af9638d3006c51e27",
    "quilt-json5": "c07d781820af7dc304de7c7fda9c4dd9c479851d451b1cb473851d6af226ac37",
    "sponge-mixin": "1f0ae44db7295f8626f33b1dc0ad7f043d8954a8d6847247875fcc5dfcecc934",
    "asm": "ed825d10ab1399c8c0cb669e688cf0c8c82629b4c8399b58352b68e92ca10fcb",
    "asm-analysis": "dede75a21306b65974ecd8f87114ff6970f09fb794157a4ca09ab25c888c2bfc",
    "asm-commons": "6d0abefb7cbf972ea16edb37ec14835372505063a45f976ab7ea889ed9497895",
    "asm-tree": "3dfb0d5b6a106cd40b5b250e39935fbf2f927f4477546a5369a3ac609cf0506b",
    "asm-util": "1bb99d091fba2597dc6d51193e9bbcf0d8447e7ed96bd8f0198b18152f09655c",
    "fabric-gametest-api-v1": "d548d039b5a8ba6f3398506425bb2b11d1a3e5dda32ec2e6a6279d15677c0bea",
}


def digest(path: Path) -> str:
    return sha256(path.read_bytes()).hexdigest()


def resolve(cached: Path | None, filename: str, expected: str, url: str) -> Path:
    if cached and digest(cached) == expected:
        return cached
    output = BUILD / "downloads" / filename
    if output.is_file() and digest(output) == expected:
        return output
    output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as temp:
        pending = Path(temp) / filename
        with urlopen(url, timeout=60) as response, pending.open("wb") as tmp:
            shutil.copyfileobj(response, tmp)
        if digest(pending) != expected:
            raise ValueError(f"SHA-256 mismatch for {url}")
        pending.replace(output)
    return output


def maven(coordinate: str, url: str) -> Path:
    group, artifact, version = coordinate.split(":")
    filename = f"{artifact}-{version}.jar"
    folder = GRADLE / "caches/modules-2/files-2.1" / group / artifact / version
    cached = next(folder.glob(f"*/{filename}"), None)
    remote = f"{url}{group.replace('.', '/')}/{artifact}/{version}/{filename}"
    return resolve(cached, filename, DIGESTS[artifact], remote)


def quilt_loader() -> Path:
    return maven(f"org.quiltmc:quilt-loader:{LOADER}", QUILT_MAVEN)
