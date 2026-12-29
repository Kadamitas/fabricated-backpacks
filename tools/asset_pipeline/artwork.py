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
    """Low-contrast grain on the hide, stronger creases on folds and hand-sewn edges."""
    image = Raster(16, 16)
    if kind == "leather_canvas":
        # Undyed flax stays warm even when the leather is dyed blue or black.
        colors = ("956239", "B8804D", "D9A060", "EBBD79", "FFD997")
        for y, stripe in enumerate((2, 3, 4, 3, 3, 3, 3, 3, 2, 2, 2, 2, 2, 1, 1, 0)):
            for x in range(16):
                stitch = 1 if (x + y * 3) % 13 == 2 else -1 if (x - y * 2) % 17 == 0 else 0
                image.put(x, y, colors[max(0, min(4, stripe + stitch))])
        return image

    def shade(x, y, level):
        image.put(x, y, (level, level, level, 255))

    for y in range(16):
        for x in range(16):
            grain = ((x * 3 + (x // 2) * 7 + y * 13 + (y // 3) * 5) % 23)
            grain = -12 if grain < 2 else 8 if grain < 5 else 0
            if kind == "leather_lining":
                value = 76 + 12 * ((x + y // 2) % 3 == 0)
            elif kind == "leather_trim":
                value = (199, 247, 229, 217, 211, 219, 227, 222, 217, 215, 214, 202, 202, 197, 186, 148)[y]
            else:
                value = (204, 233, 244, 232, 231, 225, 223, 223, 218, 214, 212, 201, 202, 196, 175, 151)[y]
                if x in (0, 15):
                    value -= 23
            shade(x, y, value + grain)
    if kind == "leather_pocket":
        for x in range(16):
            shade(x, 0, 163)
            shade(x, 1, 188)
            shade(x, 2, 240)
            shade(x, 15, 110)
        for x in (0, 15):
            for y in range(16):
                shade(x, y, 139)
        for x in (1, 14):
            for y in (3, 6, 9, 12):
                shade(x, y, 255)
                shade(x, y + 1, 245)
                shade(x, y + 2, 138)
        for x in (3, 6, 9, 12):
            shade(x, 13, 255)
            shade(x + 1, 13, 246)
            shade(x, 14, 131)
    return image


def fitting_texture(tier: Tier) -> Raster:
    shadow, edge, face, light = tier.palette
    image = Raster(16, 16, rgb(face))
    # A single glint across the bevel, with a darker lower edge and a polished center.
    image.rect(0, 0, 16, 2, light)
    image.rect(0, 13, 16, 16, edge)
    image.rect(0, 15, 16, 16, shadow)
    image.rect(0, 2, 1, 14, edge)
    image.rect(14, 1, 16, 14, edge)
    for x, y, length in ((2, 2, 6), (2, 3, 4), (2, 4, 2), (11, 8, 2), (10, 9, 2)):
        image.rect(x, y, x + length, y + 1, light)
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
    """One cut pattern for the carried item, the placed shell and the wearable mesh."""
    parts = []
    hinge = {"origin": [8, 11.25, 11.75], "axis": "x", "angle": 45, "rescale": False} if opened else None
    tints = {"body": 0, "pocket": 0, "lining": 0, "trim": 1, "canvas": None, "fittings": None}

    def add(name, start, end, material="body", *, move=False, inside=None, rotation=None):
        overrides = {inside: ("lining", 0)} if inside else None
        parts.append(cuboid(name, start, end, material, tints[material],
                            overrides=overrides, rotation=hinge if move else rotation))

    def pair(name, start, end, material, **options):
        add(name.format("left"), start, end, material, **options)
        add(name.format("right"), (16 - end[0], *start[1:]), (16 - start[0], *end[1:]), material, **options)

    # Hollow main compartment. The recessed back and raised welt leave room for the shoulder straps.
    add("body_floor", (3, .625, 5), (13, 2, 12), inside="up")
    add("body_left", (3, 2, 5), (4, 10.875, 12), inside="east")
    add("body_right", (12, 2, 5), (13, 10.875, 12), inside="west")
    add("body_back", (4, 2, 11), (12, 10.875, 12), inside="north")
    add("body_front", (4, 2, 5), (12, 10.5, 6), inside="south")
    add("base_welt_front", (2.875, .25, 4.75), (13.125, 1.375, 12.125), "trim")
    add("base_welt_back", (3.5, 0, 5.25), (12.5, .25, 11.5), "trim")
    pair("body_{}_binding", (2.875, 1.375, 4.75), (3.625, 10.625, 5.625), "trim")
    pair("strap_{}_upper", (4, 9, 12), (5.625, 10.75, 13), "trim")
    pair("strap_{}_long", (4, 3, 12.5), (5.625, 9, 13.125), "trim")
    pair("strap_{}_lower", (4, 1.625, 12), (5.625, 3, 13), "trim")
    pair("strap_{}_adjuster", (3.875, 3.375, 13.125), (5.75, 4.25, 13.375), "fittings")
    pair("strap_{}_keeper", (4.375, 3.875, 13.375), (5.25, 5.25, 13.5), "trim")
    # Folded gussets and a contrasting bound rim. Leave the center free for the live item display.
    add("front_pocket", (4, 1.625, 2.25), (12, 6.5, 5), "body")
    add("pocket_panel", (4.375, 1.875, 1.875), (11.625, 6.25, 2.25), "pocket")
    add("pocket_flap", (3.875, 6.5, 2), (12.125, 7.25, 5), "trim")
    add("pocket_fold", (4.25, 5.875, 1.625), (11.75, 6.75, 2), "trim")
    add("pocket_latch", (7.375, 5.75, 1.5), (8.625, 6.875, 1.875), "fittings")
    add("pocket_welt", (4.25, 1.25, 1.875), (11.75, 1.875, 4.875), "trim")
    pair("pocket_{}_stud", (4.625, 6.125, 1.5), (5.125, 6.5, 1.625), "fittings")
    pair("side_pocket_{}_body", (1.25, 2, 5.5), (3, 6.5, 11), "pocket")
    pair("side_pocket_{}_cap", (1, 6.5, 5.375), (3, 7.375, 11.125), "trim")
    pair("side_pocket_{}_fold", (1.375, 7.375, 5.875), (3, 7.75, 10.625), "body")
    pair("side_pocket_{}_strap", (1, 3.25, 7.625), (1.25, 6.5, 8.875), "trim")
    pair("side_pocket_{}_clasp", (.75, 4.75, 7.5), (1, 5.625, 9), "fittings")
    pair("side_pocket_{}_welt", (1.125, 1.5, 5.625), (3, 2, 10.875), "trim")
    pair("side_pocket_{}_strap_tip", (.875, 3.375, 8), (1, 3.875, 8.5), "fittings")
    pair("handle_{}", (6, 11.75, 10.125), (6.75, 13.5, 11), "trim", move=True)
    add("handle_top", (6, 13.5, 10.125), (10, 14.25, 11), "trim", move=True)
    # The saddler's flap narrows toward the tip. Both brass frames follow the small release hinge.
    add("flap_top", (2.75, 10.625, 4.375), (13.25, 11.875, 12.125), move=True)
    add("flap_lip", (2.875, 9, 3.875), (13.125, 11.375, 4.375), "pocket", move=True)
    add("flap_hem", (3.375, 8.5, 3.75), (12.625, 9.25, 4.5), "trim", move=True)
    add("flap_point", (6.625, 8, 3.625), (9.375, 9, 4.5), "trim", move=True)
    add("flap_seal", (7.5, 8.5, 3.375), (8.5, 9.5, 3.75), "fittings", move=True)
    pair("flap_tab_{}", (4.25, 7.75, 3.5), (5.75, 11.875, 3.875), "trim", move=True)
    for label, a, b in (
            ("tongue", (4.875, 9, 3), (5.125, 10, 3.25)),
            ("top", (4, 9.75, 3.125), (6, 10.125, 3.625)),
            ("bottom", (4, 8.375, 3.125), (6, 8.75, 3.625)),
            ("left", (4, 8.75, 3.125), (4.375, 9.75, 3.625)),
            ("right", (5.625, 8.75, 3.125), (6, 9.75, 3.625))):
        pair("buckle_{}_" + label, a, b, "fittings", move=True)

    # A rolled flax blanket with stepped ends, recessed cores and two continuous tie-downs.
    # It sits forward of the carry handle and lifts with the lid, leaving the mouth unobstructed.
    add("bedroll", (2, 12.375, 4), (14, 14.625, 7.5), "canvas", move=True)
    add("bedroll_crown", (2, 14.625, 4.625), (14, 15.25, 6.875), "canvas", move=True)
    add("bedroll_base", (2, 11.875, 4.625), (14, 12.375, 6.875), "canvas", move=True)
    pair("roll_{}_fold", (1.75, 12.625, 4.75), (2, 14.375, 6.75), "trim", move=True)
    pair("roll_{}_core", (1.625, 13, 5.125), (1.75, 14, 6.25), "canvas", move=True)
    pair("tie_{}_front", (4.25, 11.875, 3.75), (5.75, 14.875, 4.625), "trim", move=True)
    pair("tie_{}_top", (4.25, 14.875, 4.375), (5.75, 15.5, 7.125), "trim", move=True)
    pair("tie_{}_rear", (4.25, 11.875, 6.875), (5.75, 14.875, 7.75), "trim", move=True)
    pair("tie_{}_stud", (4.75, 13.125, 3.625), (5.25, 13.625, 3.75), "fittings", move=True)

    # Tier hardware grows from small heel caps to full corner guards.
    if tier.material != "leather":
        pair("corner_{}_front", (2.75, .875, 4.5), (3.875, 2.75, 5.25), "fittings")
        pair("corner_{}_back", (2.75, .875, 11.75), (3.875, 2.75, 12.25), "fittings")
    if tier.material in ("iron", "gold", "diamond", "netherite"):
        pair("side_clip_{}", (2.625, 8.125, 5.625), (3, 9.125, 7.25), "fittings")
        pair("pocket_{}_guard", (4, 1.5, 1.625), (5.125, 2.5, 2.375), "fittings")
    if tier.material in ("gold", "diamond", "netherite"):
        add(tier.material + "_pocket_edge", (5.125, 1.5, 1.75), (10.875, 2, 1.875), "fittings")
    if tier.material in ("diamond", "netherite"):
        pair("flap_{}_guard", (2.625, 9.25, 3.625), (3.5, 11, 4.5), "fittings", move=True)
        pair("side_{}_guard", (.875, 6.5, 5.25), (1.5, 7.25, 6), "fittings")
    if tier.material == "netherite":
        pair("netherite_{}_band", (1, 1.625, 5.5), (1.5, 2.25, 11), "fittings")
        add("netherite_flap_guard", (6, 10.75, 3.625), (10, 11.125, 3.875), "fittings", move=True)
    return parts


DISPLAY = {
    "gui": {"rotation": [24, 152, 0], "translation": [0, 0, 0], "scale": [.84, .84, .84]},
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
            "pocket": f"{MOD}:block/leather_pocket", "canvas": f"{MOD}:block/leather_canvas",
            "fittings": f"{MOD}:block/fittings/{tier.material}",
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


def entity_atlas(texture: Raster) -> Raster:
    image = Raster(64, 64)
    for y in range(64):
        for x in range(64):
            image.put(x, y, texture.at(x % 16, y % 16))
    return image
