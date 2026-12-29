"""Validate complete PNG framing, dimensions and scanlines before accepting a capture."""
from pathlib import Path, PurePosixPath, PureWindowsPath
import re
import struct
import zlib

from .files import read_fresh, require, sha256


def relative_screenshot(root: Path, value: object) -> Path:
    require(isinstance(value, str) and bool(value.strip()), "Screenshot path must be a nonempty project-relative string")
    normalized = value.replace("\\", "/")
    require(not PureWindowsPath(value).drive and not PurePosixPath(normalized).is_absolute()
            and all(part not in ("", ".", "..") for part in normalized.split("/")),
            f"Unsafe screenshot path: {value}")
    path = (root / normalized).resolve()
    require(path.is_relative_to(root.resolve()), f"Screenshot leaves the project: {value}")
    return path


def png_dimensions(data: bytes, context: str) -> tuple[int, int]:
    """Validate complete PNG framing and bounded scanline data; every acceptance capture is PNG."""
    require(data.startswith(b"\x89PNG\r\n\x1a\n"), f"Screenshot must be a complete PNG: {context}")
    offset, header, palette = 8, None, None
    seen_data, ended_data, ended = False, False, False
    compressed = bytearray()
    while offset < len(data):
        require(offset + 12 <= len(data), f"Truncated PNG chunk: {context}")
        length = struct.unpack_from(">I", data, offset)[0]
        kind = data[offset + 4:offset + 8]
        require(re.fullmatch(b"[A-Za-z]{4}", kind) is not None and not kind[2] & 32,
                f"Invalid PNG chunk type: {context}")
        end = offset + 12 + length
        require(end <= len(data), f"Truncated PNG chunk data: {context}")
        content = data[offset + 8:offset + 8 + length]
        checksum = struct.unpack_from(">I", data, offset + 8 + length)[0]
        require(zlib.crc32(kind + content) == checksum, f"PNG chunk CRC mismatch: {context}")
        require(header is not None or kind == b"IHDR", f"PNG must begin with IHDR: {context}")
        if kind == b"IHDR":
            require(header is None and offset == 8 and length == 13, f"Invalid/duplicate PNG header: {context}")
            header = struct.unpack(">IIBBBBB", content)
            width, height, depth, color, compression, filtering, interlace = header
            allowed = {0: (1, 2, 4, 8, 16), 2: (8, 16), 3: (1, 2, 4, 8), 4: (8, 16), 6: (8, 16)}
            require(0 < width <= 16_384 and 0 < height <= 16_384 and color in allowed and depth in allowed[color]
                    and compression == filtering == 0 and interlace in (0, 1), f"Unsupported/invalid PNG header: {context}")
        elif kind == b"PLTE":
            require(not seen_data and palette is None and 0 < length <= 768 and length % 3 == 0,
                    f"Invalid PNG palette: {context}")
            palette = length // 3
            require(header[3] not in (0, 4) and (header[3] != 3 or palette <= 1 << header[2]), f"Invalid PNG palette size: {context}")
        elif kind == b"IDAT":
            require(not ended_data, f"Nonconsecutive PNG image data: {context}")
            seen_data = True
            compressed.extend(content)
        elif kind == b"IEND":
            require(length == 0 and seen_data and end == len(data), f"Invalid PNG end or trailing data: {context}")
            ended = True
            offset = end
            break
        elif not kind[0] & 32:
            raise ValueError(f"Unknown critical PNG chunk in {context}")
        if seen_data and kind != b"IDAT":
            ended_data = True
        offset = end
    require(header is not None and ended and bool(compressed), f"PNG lacks complete image data/end: {context}")
    width, height, depth, color, compression, filtering, interlace = header
    require(color != 3 or palette is not None, f"Indexed PNG has no palette: {context}")
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[color]
    passes = ((0, 0, 1, 1),) if interlace == 0 else (
        (0, 0, 8, 8), (4, 0, 8, 8), (0, 4, 4, 8), (2, 0, 4, 4),
        (0, 2, 2, 4), (1, 0, 2, 2), (0, 1, 1, 2))
    rows = []
    for left, top, across, down in passes:
        columns = max(0, (width - left + across - 1) // across)
        count = max(0, (height - top + down - 1) // down)
        if columns and count:
            rows.append((count, (columns * depth * channels + 7) // 8))
    expected = sum(count * (length + 1) for count, length in rows)
    require(0 < expected <= 128 * 1024 * 1024, f"PNG decompression exceeds the evidence limit: {context}")
    decoder = zlib.decompressobj()
    try:
        pixels = decoder.decompress(bytes(compressed), expected + 1)
    except zlib.error as failure:
        raise ValueError(f"Invalid PNG compressed image data: {context}") from failure
    require(len(pixels) == expected and decoder.eof and not decoder.unconsumed_tail and not decoder.unused_data,
            f"Truncated, excess, or incomplete PNG scanline data: {context}")
    cursor = 0
    for count, length in rows:
        for row in range(count):
            require(pixels[cursor] <= 4, f"Invalid PNG row filter: {context}")
            cursor += length + 1
    return width, height


def audit_screenshot(root: Path, path: Path, started: float) -> dict:
    width, height = png_dimensions(read_fresh(path, started), path.name)
    return {"path": path.relative_to(root).as_posix(), "sha256": sha256(path), "width": width, "height": height}
