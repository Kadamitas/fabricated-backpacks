"""Original pixel data, deterministic PNG encoding and backpack geometry."""
from __future__ import annotations

import struct
import zlib

from .catalog import CONVERSIONS, MOD, SIDES, Tier, identity


# Each glyph is a deliberately drawn 9x9 pixel cluster. Frame, accent, and small
# indicators communicate progression without replacing the recognizable glyph.
GLYPHS = {
    "pickup": ("....H....", "....H....", "..H.H.H..", "...HHH...", "....H....", ".........", ".H.....H.", ".HHHHHHH.", "........."),
    "filter": ("HHHHHHHHH", ".HHHHHHH.", "..HHHHH..", "...HHH...", "....H....", "....H....", "...HH....", "...H.....", "........."),
    "magnet": ("RR.....HH", "RR.....HH", "RR.....HH", "HH.....HH", "HH.....HH", ".HH...HH.", "..HHHHH..", "...HHH...", "........."),
    "feeding": (".....G...", "....G....", ".RRR.RRR.", "RRRRRRRRR", "RRHHRRRRR", "RRHRRRRRR", ".RRRRRRR.", "..RR.RR..", "........."),
    "compacting": ("H.......H", ".H.....H.", "..H...H..", "...HHH...", "...HHH...", "...HHH...", "..H...H..", ".H.....H.", "H.......H"),
    "void": ("..PPPPP..", ".PP...PP.", "PP.PPP.PP", "P.P...P.P", "P.P.P.P.P", "P.P...P.P", "PP.PPP.PP", ".PP...PP.", "..PPPPP.."),
    "restock": ("......H..", ".....HHH.", "....HHHHH", "......H..", ".HHH..H..", ".H.H..H..", ".HHH..H..", ".HHHHHH..", "........."),
    "deposit": ("..HHHHH..", "..H...H..", "HHHH..H..", ".HHHH.H..", "HHHH..H..", "..H...H..", "..HHHHH..", ".........", "........."),
    "refill": ("..HHHH...", ".H...HH..", ".....HHH.", ".........", "...HHH...", "...H.H...", "..HH.HH..", "..HCCCH..", "..HHHHH.."),
    "inception": ("HHHHHHHHH", "H.......H", "H.HHHHH.H", "H.H...H.H", "H.H.H.H.H", "H.H...H.H", "H.HHHHH.H", "H.......H", "HHHHHHHHH"),
    "everlasting": ("....H....", ".HHHHHHH.", ".H.HHH.H.", ".H..H..H.", ".H.HHH.H.", "..H.H.H..", "..H...H..", "...H.H...", "....H...."),
    "smelting": ("HHHHHHHHH", "H.......H", "H.HHHHH.H", "H.H...H.H", "H.H.R.H.H", "H..RRR..H", "H.RRORR.H", "HHHHHHHHH", "........."),
    "smoking": ("...H.H...", "..H.H....", "...H.H...", ".........", ".HHHHHHH.", ".H.....H.", ".H.RRR.H.", ".HHHHHHH.", "........."),
    "blasting": ("HHHHHHHHH", "H.H.H.H.H", "HHHHHHHHH", "H.O...O.H", "H..ORO..H", "H...R...H", "H..ORO..H", "HHHHHHHHH", "........."),
    "crafting": ("HH.HH.HH.", "HH.HH.HH.", ".........", "HH.HH.HH.", "HH.HH.HH.", ".........", "HH.HH.HH.", "HH.HH.HH.", "........."),
    "stonecutter": ("...H.H...", "..HHHHH..", ".HHH.HHH.", "HHH...HHH", ".HHH.HHH.", "..HHHHH..", "...H.H...", "HHHHHHHHH", "........."),
    "jukebox": ("..HHHHH..", ".HKKKKKH.", "HKKKKKKKH", "HKKOOOKKH", "HKKOHOKKH", "HKKOOOKKH", "HKKKKKKKH", ".HKKKKKH.", "..HHHHH.."),
    "tool_swapper": ("HHHHH..H.", "..H.H.HH.", "..H..HHH.", "...HHHH..", "...HHH...", "..HH.HH..", ".HH...HH.", "HH.....HH", "........."),
    "tank": ("..HHHHH..", ".H.....H.", ".H.H...H.", ".H.H...H.", ".H.CCC.H.", ".HCCCCCH.", ".HCCCCCH.", ".HCCCCCH.", "..HHHHH.."),
    "battery": ("...HHH...", "..HHHHH..", "..H.H.H..", "..HHHHH..", "..H.H.H..", "..HGGGH..", "..HGGGH..", "..HHHHH..", "........."),
    "pump": ("HHH......", "..H......", "..HHHHH..", "..HCCCH..", "..HCCCH..", "..HHHHH..", "......H..", ".....HHH.", "......H.."),
    "xp_pump": ("....G....", "...GGG...", "....G....", ".........", "..GGGGG..", ".GGHHHGG.", ".GHGGGHG.", ".GGHHHGG.", "..GGGGG.."),
    "anvil": ("HHHHHHHHH", ".HHHHHHH.", "...HHH...", "...HHH...", "...HHH...", "..HHHHH..", ".HHHHHHH.", ".........", "........."),
    "smithing": ("..HHHHHH.", "..HHHHHH.", "..HHHHHH.", "....O....", "....O....", "...OO....", "..OO.....", ".OO......", "........."),
    "infinity": (".........", ".........", ".HH...HH.", "H..H.H..H", "H...H...H", "H..H.H..H", ".HH...HH.", ".........", "........."),
    "survival_infinity": ("....O....", ".........", ".HH...HH.", "H..H.H..H", "H...H...H", "H..H.H..H", ".HH...HH.", ".........", "....O...."),
    "alchemy": ("...HHH...", "....H....", "...H.H...", "...H.H...", "..H...H..", ".H.PPP.H.", "H.PPPPP.H", "HPPPPPPPH", ".HHHHHHH."),
    "mob_catcher": ("OO.....OO", "O.G...G.O", "..GGGGG..", "..GHHHG..", "..GHGHG..", "..GGGGG..", "...GGG...", "O.......O", "OO.....OO"),
}

def rgb(value: str | int) -> tuple[int, int, int, int]:
    number = int(value, 16) if isinstance(value, str) else value
    return (number >> 16 & 255, number >> 8 & 255, number & 255, 255)


def stored_zlib(data: bytes) -> bytes:
    """Encode an RFC 1950 stream with deterministic RFC 1951 stored blocks.

    Compression libraries may choose different matches or Huffman trees across
    platforms. Stored blocks specify every output byte and remain valid PNG IDAT
    data. A zero-length input still needs one final block.
    """
    result = bytearray(b"\x78\x01")  # DEFLATE, 32 KiB window, no dictionary, valid FCHECK.
    for start in range(0, max(1, len(data)), 65535):
        block = data[start:start + 65535]
        size = len(block)
        result.append(int(start + size == len(data)))  # BFINAL; BTYPE=00 and zero padding.
        result.extend(struct.pack("<HH", size, size ^ 0xffff))
        result.extend(block)

    # Python integers do not overflow; reducing these sums at the end is exact.
    low, high = 1, 0
    for value in data:
        low += value
        high += low
    result.extend(struct.pack(">I", (high % 65521) << 16 | low % 65521))
    return bytes(result)


class Raster:
    def __init__(self, width: int, height: int, color=(0, 0, 0, 0)):
        self.width, self.height = width, height
        self.pixels = [color] * (width * height)

    def put(self, x: int, y: int, color):
        if 0 <= x < self.width and 0 <= y < self.height:
            self.pixels[y * self.width + x] = rgb(color) if isinstance(color, (str, int)) else color

    def at(self, x: int, y: int):
        return self.pixels[max(0, min(y, self.height - 1)) * self.width + max(0, min(x, self.width - 1))]

    def rect(self, x0, y0, x1, y1, color):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.put(x, y, color)

    def line(self, x0, y0, x1, y1, color):
        count = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(count + 1):
            self.put(round(x0 + (x1 - x0) * i / count), round(y0 + (y1 - y0) * i / count), color)

    def paste(self, source: Raster, x0: int, y0: int, scale=1):
        for y in range(source.height):
            for x in range(source.width):
                color = source.at(x, y)
                if color[3]:
                    self.rect(x0 + x * scale, y0 + y * scale, x0 + (x + 1) * scale, y0 + (y + 1) * scale, color)

    def png(self) -> bytes:
        def chunk(kind, contents):
            return struct.pack(">I", len(contents)) + kind + contents + struct.pack(">I", zlib.crc32(kind + contents))
        rows = b"".join(b"\0" + bytes(channel for pixel in self.pixels[y * self.width:(y + 1) * self.width] for channel in pixel)
                        for y in range(self.height))
        return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", self.width, self.height, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", stored_zlib(rows)) + chunk(b"IEND", b""))


FONT = {
    "A": "010101111101101", "B": "110101110101110", "C": "011100100100011", "D": "110101101101110",
    "E": "111100110100111", "F": "111100110100100", "G": "011100101101011", "H": "101101111101101",
    "I": "111010010010111", "J": "001001001101010", "K": "101101110101101", "L": "100100100100111",
    "M": "101111111101101", "N": "101111111111101", "O": "010101101101010", "P": "110101110100100",
    "Q": "010101101111011", "R": "110101110101101", "S": "011100010001110", "T": "111010010010010",
    "U": "101101101101111", "V": "101101101101010", "W": "101101111111101", "X": "101101010101101",
    "Y": "101101010010010", "Z": "111001010100111", "0": "111101101101111", "1": "010110010010111",
    "2": "110001010100111", "3": "110001010001110", "4": "101101111001001", "5": "111100110001110",
    "6": "011100111101111", "7": "111001010010010", "8": "111101111101111", "9": "111101111001110",
    "-": "000000111000000", "+": "000010111010000", ".": "000000000000010", "/": "001001010100100",
    ":": "000010000010000", " ": "000000000000000",
}


def lettering(image: Raster, label: str, x: int, y: int, color="D6D6D6", scale=1):
    for letter in label.upper():
        for index, on in enumerate(FONT.get(letter, FONT[" "])):
            if on == "1":
                dx, dy = index % 3, index // 3
                image.rect(x + dx * scale, y + dy * scale, x + (dx + 1) * scale, y + (dy + 1) * scale, color)
        x += 4 * scale


def item_icon(item: str) -> Raster:
    image = Raster(16, 16)
    family, advanced, automatic = identity(item)
    border = "C9A663" if advanced else "87959D"
    if item.startswith("stack_"):
        border = "C38454" if "downgrade" in item else "7BC6CA"
    if item in ("infinity_upgrade", "stack_upgrade_omega_tier"):
        border = "C39DEA"
    image.rect(3, 1, 13, 15, "293039")
    image.rect(1, 3, 15, 13, "293039")
    image.rect(2, 3, 14, 13, border)
    image.rect(3, 2, 13, 14, border)
    image.rect(3, 4, 13, 12, "273A43")
    image.rect(4, 3, 12, 13, "273A43")
    image.line(4, 2, 11, 2, "EDF0D7" if advanced else "C2D6D2")
    image.line(4, 13, 11, 13, "6C583D" if advanced else "4B5964")
    image.put(2, 5, "C38B59")
    image.put(13, 10, "C38B59")
    colors = {"H": "D5E7D9", "O": "F0BE55", "C": "5DC2D3", "P": "B48BDF", "G": "8CCB65", "R": "E97B59", "K": "141D27"}
    if item == "upgrade_base":
        image.line(4, 7, 7, 4, "B78054")
        image.line(7, 4, 11, 8, "E6C38D")
        image.line(11, 8, 8, 11, "B78054")
        image.line(8, 11, 4, 7, "B78054")
        image.rect(6, 6, 9, 9, "D5E7D9")
    elif item.endswith("_conversion"):
        match = next(c for c in CONVERSIONS if c[2] == item)
        lettering(image, "S" if match[0] == 0 else str(match[0]), 4, 4, "E0D6AA")
        lettering(image, str(match[1]), 9, 4, "D5E7D9")
        image.line(4, 11, 10, 11, "79CBC1")
        image.line(8, 9, 10, 11, "79CBC1")
        image.line(8, 13, 10, 11, "79CBC1")
    elif item.startswith("stack_"):
        downgrade = "downgrade" in item
        if "omega" in item:
            pattern = GLYPHS["infinity"]
            for y, row in enumerate(pattern):
                for x, value in enumerate(row):
                    if value != ".":
                        image.put(x + 4, y + 3, "D3ACF5")
            image.put(7, 3, "FFFFFF")
        else:
            label = "S" if "starter" in item else item[-1]
            lettering(image, label, 8, 5, "E8D6AA" if downgrade else "D5E7D9")
            image.line(4, 5, 4, 11, "EAA779" if downgrade else "79CBC1")
            point, back = (11, 9) if downgrade else (5, 7)
            image.line(2, back, 4, point, "EAA779" if downgrade else "79CBC1")
            image.line(6, back, 4, point, "EAA779" if downgrade else "79CBC1")
    else:
        if family not in GLYPHS:
            raise ValueError(f"No original icon glyph for {item} ({family})")
        for y, row in enumerate(GLYPHS[family]):
            for x, value in enumerate(row):
                if value != ".":
                    image.put(x + 4, y + 3, colors[value])
    if advanced:
        image.rect(11, 1, 14, 4, "594234")
        image.put(12, 1, "FFF1AC")
        image.rect(11, 2, 14, 3, "F4CC58")
        image.put(12, 3, "BE9039")
    if automatic:
        image.rect(10, 10, 14, 14, "1B4854")
        image.line(11, 11, 13, 11, "87E3D6")
        image.line(13, 11, 13, 13, "87E3D6")
        image.put(11, 13, "87E3D6")
        image.put(10, 12, "87E3D6")
    return image


def leather_texture(kind: str) -> Raster:
    image = Raster(16, 16)
    base = {"leather_body": 222, "leather_trim": 239, "leather_lining": 99, "leather_pocket": 222}[kind]
    for y in range(16):
        for x in range(16):
            # Sparse hand-positioned grain, with no seeded/random state.
            change = -9 if (x * 7 + y * 11) % 37 == 0 else 4 if (x * 13 + y * 3) % 41 == 0 else 0
            value = max(0, min(base + change, 255))
            image.put(x, y, (value, value, value, 255))
    if kind == "leather_pocket":
        # A folded leather edge and alternating stitches stay visible under the bag dye.
        image.rect(0, 0, 16, 1, "969696")
        image.rect(0, 1, 1, 15, "B1B1B1")
        image.rect(15, 1, 16, 15, "B1B1B1")
        image.rect(0, 15, 16, 16, "A4A4A4")
        for point in range(2, 14, 3):
            for x, y, dx, dy in ((point, 13, 1, 0), (2, point, 0, 1), (13, point, 0, 1)):
                image.put(x, y, "A1A1A1")
                image.put(x + dx, y + dy, "FFFFFF")
    if kind == "leather_trim":
        for point in range(1, 16, 4):
            image.put(3, point, "FFFFFF")
            image.put(12, point, "FFFFFF")
    return image


def fitting_texture(tier: Tier) -> Raster:
    image = Raster(16, 16, rgb(tier.palette[2]))
    image.rect(0, 0, 16, 2, tier.palette[3])
    image.rect(0, 0, 2, 16, tier.palette[1])
    image.rect(0, 14, 16, 16, tier.palette[0])
    image.rect(14, 2, 16, 14, tier.palette[1])
    image.rect(2, 12, 14, 14, tier.palette[1])
    image.line(3, 3, 10, 3, tier.palette[3])
    image.line(3, 4, 6, 4, tier.palette[3])
    return image


def cuboid(name, start, end, texture="body", tint=0, overrides=None, rotation=None):
    faces = {side: {"uv": [0, 0, 16, 16], "texture": f"#{texture}"} for side in SIDES}
    if tint is not None:
        for face in faces.values():
            face["tintindex"] = tint
    for side, (override_texture, override_tint) in (overrides or {}).items():
        faces[side]["texture"] = f"#{override_texture}"
        faces[side].pop("tintindex", None)
        if override_tint is not None:
            faces[side]["tintindex"] = override_tint
    element = {"name": name, "from": list(start), "to": list(end), "faces": faces}
    if rotation:
        element["rotation"] = rotation
    return element


def backpack_elements(tier: Tier, opened: bool):
    parts = []
    def add(name, start, end, texture="body", tint=0, **kwargs):
        parts.append(cuboid(name, start, end, texture, tint, **kwargs))
    # Hollow leather shell: interior faces and floor remain opaque and complete.
    add("body_floor", (3, .5, 5), (13, 2, 12), overrides={"up": ("lining", 0)})
    add("body_left", (3, 2, 5), (4, 11, 12), overrides={"east": ("lining", 0)})
    add("body_right", (12, 2, 5), (13, 11, 12), overrides={"west": ("lining", 0)})
    add("body_back", (4, 2, 11), (12, 11, 12), overrides={"north": ("lining", 0)})
    add("body_front", (4, 2, 5), (12, 10.5, 6), overrides={"south": ("lining", 0)})
    add("base_welt_front", (2.875, .5, 4.875), (13.125, 1.25, 5.375), "trim", 1)
    add("base_welt_back", (2.875, .5, 11.625), (13.125, 1.25, 12.125), "trim", 1)
    add("base_welt_left", (2.875, .5, 5.375), (3.375, 1.25, 11.625), "trim", 1)
    add("base_welt_right", (12.625, .5, 5.375), (13.125, 1.25, 11.625), "trim", 1)
    add("front_pocket", (4, 2.125, 2), (12, 6.625, 5.125), overrides={"north": ("pocket", 0)})
    add("pocket_flap", (3.75, 6.625, 1.75), (12.25, 7.375, 5.125), "trim", 1)
    add("pocket_latch", (7.375, 5.75, 1.625), (8.625, 7.375, 2), "fittings", None)
    # Attached lower side pouches give the pack a readable rear/side silhouette.
    # Their caps stay below the moving lid; mirroring preserves torso centering.
    for side in ("left", "right"):
        for name, start, end, texture, tint in (
                ("body", (1, 2.125, 5.75), (3.25, 6.625, 10.75), "body", 0),
                ("cap", (.875, 6.625, 5.5), (3.25, 7.25, 11), "trim", 1),
                ("strap", (.875, 3.125, 7.625), (1.125, 7, 8.875), "trim", 1),
                ("clasp", (.75, 4.875, 7.375), (1, 5.625, 9.125), "fittings", None),
                ("welt", (.875, 2.125, 5.625), (3.25, 2.625, 10.875), "trim", 1)):
            if side == "right":
                start, end = (16 - end[0], *start[1:]), (16 - start[0], *end[1:])
            outward = "west" if side == "left" else "east"
            add(f"side_pocket_{side}_{name}", start, end, texture, tint,
                overrides={outward: ("pocket", 0)} if name == "body" else None)
    # Shoulder straps form a real gap against the rear shell.
    for side, x in (("left", 4), ("right", 10.5)):
        add(f"strap_{side}_upper", (x, 9.5, 11.875), (x + 1.5, 11, 13), "trim", 1)
        add(f"strap_{side}_long", (x, 3.5, 12.375), (x + 1.5, 9.5, 13), "trim", 1)
        add(f"strap_{side}_lower", (x, 2, 11.875), (x + 1.5, 3.5, 13), "trim", 1)
        add(f"strap_{side}_adjuster", (x - .125, 3.5, 12.875), (x + 1.625, 4.375, 13.125), "fittings", None)
    add("handle_left", (6, 11, 10.5), (6.75, 13.5, 11.25), "trim", 1)
    add("handle_right", (9.25, 11, 10.5), (10, 13.5, 11.25), "trim", 1)
    add("handle_top", (6.75, 12.75, 10.5), (9.25, 13.5, 11.25), "trim", 1)
    hinge = {"origin": [8, 11.25, 11.75], "axis": "x", "angle": 45, "rescale": False} if opened else None
    add("flap_top", (2.75, 10.75, 4.5), (13.25, 12.125, 12.25), rotation=hinge)
    add("flap_lip", (3, 9.125, 4.25), (13, 10.75, 5.25), "trim", 1, rotation=hinge)
    for side, x in (("left", 5), ("right", 9.5)):
        add(f"flap_tab_{side}", (x, 8.25, 4), (x + 1.5, 11.375, 4.5), "trim", 1, rotation=hinge)
        # Frames and tongues travel with the leather tabs.
        for label, a, b in (
                ("tongue", (x + .625, 9.27, 3.625), (x + .875, 10, 3.86)),
                ("top", (x - .125, 9.75, 3.75), (x + 1.625, 10.125, 4.125)),
                ("bottom", (x - .125, 8.625, 3.75), (x + 1.625, 9, 4.125)),
                ("left", (x - .125, 9, 3.75), (x + .25, 9.75, 4.125)),
                ("right", (x + 1.25, 9, 3.75), (x + 1.625, 9.75, 4.125))):
            add(f"buckle_{side}_{label}", a, b, "fittings", None, rotation=hinge)
    # Progression alters real geometry in addition to the material palette.
    if tier.material != "leather":
        for side, x in (("left", 3), ("right", 12)):
            add(f"corner_{side}_front", (x, 1.25, 4.75), (x + 1, 3, 5.25), "fittings", None)
            add(f"corner_{side}_back", (x, 1.25, 11.75), (x + 1, 3, 12.25), "fittings", None)
    if tier.material in ("iron", "gold", "diamond", "netherite"):
        add("side_clip_left", (2.75, 6.125, 7.125), (3.25, 8.125, 9.125), "fittings", None)
        add("side_clip_right", (12.75, 6.125, 7.125), (13.25, 8.125, 9.125), "fittings", None)
    if tier.material == "gold":
        add("gold_pocket_edge", (4, 2.125, 1.75), (12, 2.625, 2.125), "fittings", None)
    if tier.material == "diamond":
        add("diamond_pocket_seal", (7.375, 3.75, 1.5), (8.625, 5, 2), "fittings", None,
            rotation={"origin": [8, 4.375, 1.75], "axis": "z", "angle": 45, "rescale": False})
    if tier.material == "netherite":
        add("netherite_pocket_guard", (4, 2.125, 1.625), (12, 2.875, 2.125), "fittings", None)
        add("netherite_flap_guard", (3, 11.75, 4.375), (13, 12.25, 5.375), "fittings", None, rotation=hinge)
        add("netherite_side_guard_left", (.75, 2, 7.875), (1.25, 4.375, 8.625), "fittings", None)
        add("netherite_side_guard_right", (14.75, 2, 7.875), (15.25, 4.375, 8.625), "fittings", None)
    return parts


DISPLAY = {
    "gui": {"rotation": [24, 152, 0], "translation": [0, 1, 0], "scale": [.88, .88, .88]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2.5, 0], "scale": [.55, .55, .55]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [.82, .82, .82]},
    "thirdperson_righthand": {"rotation": [75, 0, 0], "translation": [0, 2.25, 1.5], "scale": [.55, .55, .55]},
    "thirdperson_lefthand": {"rotation": [75, 0, 0], "translation": [0, 2.25, 1.5], "scale": [.55, .55, .55]},
    "firstperson_righthand": {"rotation": [0, 155, 0], "translation": [1.25, 1.5, .5], "scale": [.7, .7, .7]},
    "firstperson_lefthand": {"rotation": [0, 205, 0], "translation": [1.25, 1.5, .5], "scale": [.7, .7, .7]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
}


def backpack_model(tier: Tier, opened: bool):
    return {
        "ambientocclusion": True,
        "textures": {
            "particle": f"{MOD}:block/leather_body", "body": f"{MOD}:block/leather_body",
            "trim": f"{MOD}:block/leather_trim", "lining": f"{MOD}:block/leather_lining",
            "pocket": f"{MOD}:block/leather_pocket", "fittings": f"{MOD}:block/fittings/{tier.material}",
        },
        "elements": backpack_elements(tier, opened),
        "display": DISPLAY,
    }


def flap_parts(tier: Tier):
    return [part["name"] for part in backpack_elements(tier, True)
            if part.get("rotation", {}).get("axis") == "x"
            and part["rotation"]["origin"] == [8, 11.25, 11.75]]


def body_model(tier: Tier):
    model = backpack_model(tier, False)
    moving = set(flap_parts(tier))
    model["elements"] = [part for part in model["elements"] if part["name"] not in moving]
    return model


def logo() -> Raster:
    image = Raster(32, 32)
    image.rect(7, 1, 25, 31, "203E43")
    image.rect(3, 5, 29, 27, "203E43")
    image.rect(1, 9, 31, 23, "203E43")
    image.rect(4, 8, 28, 25, "31575A")
    image.rect(7, 5, 25, 28, "31575A")
    image.rect(13, 4, 19, 6, "EFBC76")
    image.rect(11, 6, 13, 10, "C1874D")
    image.rect(19, 6, 21, 10, "C1874D")
    image.rect(8, 10, 24, 26, "513930")
    image.rect(7, 10, 23, 25, "AD693F")
    image.rect(9, 9, 22, 23, "CD8C51")
    image.rect(7, 8, 24, 12, "EDB373")
    image.rect(8, 11, 23, 14, "754D38")
    image.rect(10, 17, 22, 24, "784C37")
    image.rect(11, 17, 21, 22, "CD8C51")
    image.rect(10, 16, 22, 18, "E7A35E")
    for x in (10, 19):
        image.rect(x, 10, x + 2, 16, "593C32")
        image.rect(x - 1, 12, x + 3, 15, "F6D78C")
        image.rect(x, 13, x + 2, 14, "754D38")
    image.rect(15, 16, 17, 19, "F6D78C")
    for x in (12, 15, 18):
        image.put(x, 21, "F4D29A")
    big = Raster(128, 128)
    big.paste(image, 0, 0, 4)
    return big


def entity_atlas(texture: Raster) -> Raster:
    image = Raster(64, 64)
    for y in range(64):
        for x in range(64):
            image.put(x, y, texture.at(x % 16, y % 16))
    return image
