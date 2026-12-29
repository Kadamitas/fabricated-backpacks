#!/usr/bin/env python3
"""Standalone resource/geometry/recipe regression checks; no game launch required.

python tools/test_assets.py --minecraft-jar <exact-target-client.jar>
The optional target JAR check reads official vanilla assets without copying them.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import re
import struct
import sys
import unittest
import zlib
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile

import generate_assets as assets


TARGET_JAR: Path | None = None


def element_points(parts):
    return [point for part in parts for side in assets.SIDES for point in assets.vertices(part, side)]


def point_bounds(points):
    return ([min(point[axis] for point in points) for axis in range(3)],
            [max(point[axis] for point in points) for axis in range(3)])


def inside_part(point, part, epsilon=2e-6):
    if "rotation" in part:
        rotation = {**part["rotation"], "angle": -part["rotation"]["angle"]}
        point = assets.rotated_vertex(point, rotation)
    return all(part["from"][axis] - epsilon <= point[axis] <= part["to"][axis] + epsilon for axis in range(3))


def decode_rgba_png(data: bytes) -> tuple[int, int, bytes]:
    """Independently validate and decode the generator's filter-0 RGBA PNG format."""
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("Invalid PNG signature")
    position, chunks = 8, []
    while position < len(data):
        if position + 12 > len(data):
            raise ValueError("Truncated PNG chunk")
        size = struct.unpack_from(">I", data, position)[0]
        end = position + 12 + size
        if end > len(data):
            raise ValueError("Truncated PNG payload")
        kind = data[position + 4:position + 8]
        payload = data[position + 8:end - 4]
        if struct.unpack_from(">I", data, end - 4)[0] != zlib.crc32(kind + payload):
            raise ValueError("Incorrect PNG chunk CRC")
        chunks.append((kind, payload))
        position = end
    if [kind for kind, _ in chunks] != [b"IHDR", b"IDAT", b"IEND"] or chunks[-1][1]:
        raise ValueError("Unexpected PNG chunk structure")
    width, height, depth, color, compression, filtering, interlace = struct.unpack(">IIBBBBB", chunks[0][1])
    if width <= 0 or height <= 0 or (depth, color, compression, filtering, interlace) != (8, 6, 0, 0, 0):
        raise ValueError("Unexpected PNG pixel format")
    decoder = zlib.decompressobj()
    raw = decoder.decompress(chunks[1][1]) + decoder.flush()
    if not decoder.eof or decoder.unused_data or decoder.unconsumed_tail:
        raise ValueError("Incomplete or concatenated PNG zlib stream")
    stride = width * 4 + 1
    if len(raw) != height * stride or any(raw[row * stride] != 0 for row in range(height)):
        raise ValueError("Unexpected PNG scanline size or filter")
    return width, height, b"".join(raw[row * stride + 1:(row + 1) * stride] for row in range(height))


class PngEncodingTest(unittest.TestCase):
    def test_stored_zlib_has_exact_portable_vectors(self):
        self.assertEqual(bytes.fromhex("78 01 01 00 00 ff ff 00 00 00 01"), assets.stored_zlib(b""))
        self.assertEqual(bytes.fromhex("78 01 01 05 00 fa ff 68 65 6c 6c 6f 06 2c 02 15"),
                         assets.stored_zlib(b"hello"))

    def test_stored_zlib_block_boundaries_and_checksums(self):
        for size in (0, 1, 255, 256, 65534, 65535, 65536, 131069, 131070, 131071, 200000):
            for pattern in (bytes(range(256)), b"\xff"):
                with self.subTest(size=size, pattern=len(pattern)):
                    data = (pattern * (size // len(pattern) + 1))[:size]
                    encoded = assets.stored_zlib(data)
                    self.assertEqual(b"\x78\x01", encoded[:2])
                    self.assertEqual(0, int.from_bytes(encoded[:2], "big") % 31)
                    self.assertEqual(zlib.adler32(data), struct.unpack(">I", encoded[-4:])[0])
                    position, decoded, sizes = 2, bytearray(), []
                    while True:
                        header = encoded[position]
                        self.assertIn(header, (0, 1), "Only BFINAL may be set in a byte-aligned stored-block header")
                        length, complement = struct.unpack_from("<HH", encoded, position + 1)
                        self.assertEqual(0xffff, length ^ complement)
                        position += 5
                        self.assertLessEqual(position + length, len(encoded) - 4)
                        decoded.extend(encoded[position:position + length])
                        sizes.append(length)
                        position += length
                        if header:
                            break
                    self.assertEqual(len(encoded) - 4, position, "Exactly one final block precedes the checksum")
                    self.assertEqual([min(65535, size - start) for start in range(0, max(1, size), 65535)], sizes)
                    self.assertEqual(data, bytes(decoded))
                    self.assertEqual(data, zlib.decompress(encoded), "The independent platform decoder accepts the stream")
                    self.assertEqual(size + 6 + 5 * max(1, math.ceil(size / 65535)), len(encoded))

    def test_png_preserves_dimensions_rgba_and_scanlines_across_blocks(self):
        for width, height in ((1, 1), (16, 16), (257, 64)):
            with self.subTest(width=width, height=height):
                raster = assets.Raster(width, height)
                raster.pixels = [(i % 256, i * 7 % 256, i * 17 % 256, i * 13 % 256)
                                 for i in range(width * height)]
                expected = bytes(channel for pixel in raster.pixels for channel in pixel)
                self.assertEqual((width, height, expected), decode_rgba_png(raster.png()))


    def test_png_never_calls_a_platform_compressor(self):
        raster = assets.Raster(16, 16, (31, 79, 127, 191))
        expected = raster.png()
        with patch.object(assets.zlib, "compress", side_effect=AssertionError("Platform compressor used")), \
                patch.object(assets.zlib, "compressobj", side_effect=AssertionError("Platform compressor used")):
            self.assertEqual(expected, raster.png())


class AssetGenerationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.outputs, cls.rasters, cls.models = assets.generate()
        cls.upgrades = assets.read_upgrade_ids()
        cls.items = {tier.item for tier in assets.TIERS} | set(cls.upgrades) | {"upgrade_base"} | {row[2] for row in assets.CONVERSIONS} | set(assets.automation.ITEMS)
        cls.recipes = {**assets.generate_recipes(cls.upgrades), **assets.automation.recipes(assets)}

    def test_two_generations_are_byte_identical(self):
        another, _, _ = assets.generate()
        self.assertEqual(self.outputs.keys(), another.keys())
        for path, data in self.outputs.items():
            with self.subTest(path=path):
                self.assertEqual(data, another[path])

    def test_checked_in_resources_are_current(self):
        for path, expected in self.outputs.items():
            with self.subTest(path=path):
                target = assets.ROOT / path
                self.assertTrue(target.is_file(), f"Missing generated output: {path}")
                self.assertEqual(expected, target.read_bytes(), f"Stale generated output: {path}")

    def test_every_generated_png_roundtrips_to_its_exact_rgba_pixels(self):
        for path, raster in self.rasters.items():
            with self.subTest(path=path):
                expected = bytes(channel for pixel in raster.pixels for channel in pixel)
                self.assertEqual((raster.width, raster.height, expected), decode_rgba_png(self.outputs[path]))

    def test_every_json_is_valid_and_owned(self):
        for path, content in self.outputs.items():
            with self.subTest(path=path):
                self.assertTrue(path.startswith(assets.ASSET + "/") or path.startswith(assets.DATA + "/")
                                or path == "src/main/resources/data/minecraft/tags/item/piglin_safe_armor.json"
                                or path == "src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json"
                                or path == assets.PROJECT_ICON)
                if path.endswith(".json"):
                    self.assertIsInstance(json.loads(content), dict)

    def test_registry_resources_exactly_cover_catalog(self):
        self.assertEqual(76, len(self.items))
        definitions = {Path(path).stem for path in self.outputs if path.startswith(assets.ASSET + "/models/item/")}
        self.assertEqual(self.items, definitions)
        self.assertFalse(any(path.startswith(assets.ASSET + "/items/") for path in self.outputs),
                         "Newer item-definition files are not valid 1.21.1 model entrypoints")
        for item in self.items:
            self.assertFalse((assets.ROOT / assets.ASSET / "items" / f"{item}.json").exists(),
                             "Retired generated definitions must not remain in the shipped resources")
        manifest = json.loads(self.outputs[assets.ASSET + "/asset_manifest.json"])
        self.assertEqual("1.21.1", manifest["minecraft_version"])
        lang = json.loads(self.outputs[assets.ASSET + "/lang/en_us.json"])
        for item in self.items:
            self.assertTrue(lang[f"item.{assets.MOD}.{item}"].strip())
            if item not in {tier.item for tier in assets.TIERS}:
                self.assertTrue(lang[f"tooltip.{assets.MOD}.{item}"].strip())
        tag_labels = {"backpacks": "Backpacks", "conduits": "Conduits",
                      "stack_conversions": "Stack Upgrade Conversions", "upgrades": "Backpack Upgrades"}
        item_tag_prefix = assets.DATA + "/tags/item/"
        generated_tags = {path.removeprefix(item_tag_prefix).removesuffix(".json").replace("/", ".")
                          for path in self.outputs if path.startswith(item_tag_prefix)}
        self.assertEqual(set(tag_labels), generated_tags, "Every generated item tag needs a native display name")
        for tag, label in tag_labels.items():
            self.assertEqual(label, lang[f"tag.item.{assets.MOD}.{tag}"])
        capture_exclusions = json.loads(self.outputs[assets.DATA + "/tags/entity_type/unsupported_capture.json"])
        self.assertEqual({"replace": False, "values": [{"id": "cobblemon:pokemon", "required": False}]},
                         capture_exclusions, "Externally stored Pokemon cannot be captured; absent Cobblemon must remain optional")

    def test_model_face_closure_uvs_bounds_and_named_parts(self):
        required = {"body_floor", "body_left", "body_right", "body_back", "body_front", "front_pocket",
                    "side_pocket_left_body", "side_pocket_right_body", "pocket_panel", "bedroll",
                    "flap_top", "flap_lip", "strap_left_long", "strap_right_long", "handle_top"}
        for path, model in self.models.items():
            names = set()
            with self.subTest(model=path):
                for element in model["elements"]:
                    self.assertNotIn(element["name"], names)
                    names.add(element["name"])
                    self.assertEqual(set(assets.SIDES), set(element["faces"]))
                    for i in range(3):
                        self.assertLess(element["from"][i], element["to"][i])
                    for side, face in element["faces"].items():
                        self.assertNotIn("cullface", face, "Sculpted internal faces must not cull against adjacent blocks")
                        self.assertEqual(4, len(face["uv"]))
                        self.assertTrue(all(math.isfinite(v) and 0 <= v <= 16 for v in face["uv"]))
                        self.assertLess(face["uv"][0], face["uv"][2])
                        self.assertLess(face["uv"][1], face["uv"][3])
                        self.assertIn(face.get("tintindex", -1), {-1, 0, 1})
                        resource = model["textures"][face["texture"].removeprefix("#")]
                        self.assertIn(f'{assets.ASSET}/textures/{resource.split(":")[1]}.png', self.outputs)
                        for vertex in assets.vertices(element, side):
                            self.assertTrue(all(math.isfinite(v) and -16 <= v <= 32 for v in vertex))
                    if "rotation" in element:
                        self.assertIn(element["rotation"]["axis"], {"x", "y", "z"})
                        self.assertIn(element["rotation"]["angle"], {-45, -22.5, 0, 22.5, 45})
                if any(path.endswith(f"/{tier.item}_{suffix}.json") for tier in assets.TIERS for suffix in ("closed", "open", "body")):
                    expected = required - {"flap_top", "flap_lip", "handle_top", "bedroll"} if path.endswith("_body.json") else required
                    self.assertTrue(expected.issubset(names))

    def test_all_blockstates_and_item_color_layers(self):
        for tier in assets.TIERS:
            with self.subTest(tier=tier.item):
                state = json.loads(self.outputs[f"{assets.ASSET}/blockstates/{tier.item}.json"])["variants"]
                self.assertEqual(8, len(state))
                for facing, rotation in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
                    for opened in (False, True):
                        variant = state[f"facing={facing},open={str(opened).lower()}"]
                        self.assertEqual(rotation, variant["y"])
                        self.assertTrue(variant["model"].endswith("_body"))
                        self.assertIn(f'{assets.ASSET}/models/{variant["model"].split(":")[1]}.json', self.models)
                model = json.loads(self.outputs[f"{assets.ASSET}/models/item/{tier.item}.json"])
                self.assertEqual(f"{assets.MOD}:block/{tier.item}_closed", model["parent"])
                parent = self.models[f"{assets.ASSET}/models/block/{tier.item}_closed.json"]
                tints = {face.get("tintindex", -1) for element in parent["elements"] for face in element["faces"].values()}
                self.assertTrue({0, 1}.issubset(tints), "Both native item-color layers remain present")
                self.assertNotIn(f"{assets.ASSET}/items/{tier.item}.json", self.outputs)

    def test_textures_have_explicit_dimensions_and_alpha(self):
        for path, raster in self.rasters.items():
            with self.subTest(texture=path):
                expected = 512 if path == assets.PROJECT_ICON else 128 if path.endswith("/icon.png") else 64 if "/entity/" in path else 16
                self.assertEqual((expected, expected), (raster.width, raster.height))
                self.assertEqual((expected, expected), struct.unpack(">II", raster.png()[16:24]))
                self.assertTrue(all(pixel[3] in {0, 255} for pixel in raster.pixels))
                if "/block/" in path or "/entity/" in path:
                    self.assertTrue(all(pixel[3] == 255 for pixel in raster.pixels))
                if "/textures/item/" in path:
                    self.assertEqual(0, raster.at(0, 0)[3])
                    occupied = sum(pixel[3] == 255 for pixel in raster.pixels)
                    if path.endswith("/conduit_wrench.png"):
                        self.assertGreater(occupied, 35)
                        self.assertLess(occupied, 100)
                    else:
                        self.assertGreater(occupied, 130)
                        self.assertLess(occupied, 230)

    def test_project_icon_is_original_model_branding_with_safe_pixel_clusters(self):
        icon = self.rasters[assets.PROJECT_ICON]
        self.assertEqual((512, 512), (icon.width, icon.height))
        self.assertTrue(all(pixel[3] == 255 for pixel in icon.pixels))
        self.assertGreater(len(set(icon.pixels)), 35)
        self.assertNotEqual(self.outputs[assets.PROJECT_ICON], self.outputs[f"{assets.ASSET}/icon.png"])
        for y in range(0, 512, 4):
            for x in range(0, 512, 4):
                self.assertTrue(all(icon.at(x + dx, y + dy) == icon.at(x, y) for dy in range(4) for dx in range(4)))
        corner = icon.at(0, 0)
        self.assertLess(corner[0], corner[1])
        self.assertLess(corner[0], corner[2])
        warm = sum(pixel[0] > pixel[1] * 1.15 and pixel[1] > pixel[2] * 1.15 for pixel in icon.pixels)
        self.assertGreater(warm, 512 * 512 * .2, "The production leather/fittings must remain the dominant foreground")
        self.assertLess(warm, 512 * 512 * .7, "The silhouette must leave breathing room on its dark teal field")
        manifest = json.loads(self.outputs[f"{assets.ASSET}/asset_manifest.json"])
        self.assertEqual({assets.PROJECT_ICON: hashlib.sha256(self.outputs[assets.PROJECT_ICON]).hexdigest()}, manifest["project_artifacts"])

    def test_icons_are_distinct_and_glyphs_fit_the_drawing_grid(self):
        icons = [data for path, data in self.outputs.items() if "/textures/item/" in path]
        self.assertEqual(66, len(icons))
        self.assertEqual(66, len({hashlib.sha256(data).hexdigest() for data in icons}))
        for name, glyph in assets.GLYPHS.items():
            with self.subTest(glyph=name):
                self.assertEqual(9, len(glyph))
                self.assertTrue(all(len(row) == 9 for row in glyph))

    def test_upgrade_progression_and_creative_exclusions(self):
        craftable = {value["result"]["id"].split(":")[1] for value in self.recipes.values() if "result" in value}
        self.assertEqual(self.items - {"infinity_upgrade", "stack_upgrade_omega_tier"}, craftable)
        for source, target, conversion in assets.CONVERSIONS:
            recipe = self.recipes[f"{conversion}_apply"]
            self.assertEqual([assets.ingredient(f"{assets.MOD}:{assets.stack_id(source)}"), assets.ingredient(f"{assets.MOD}:{conversion}")], recipe["ingredients"])
            self.assertEqual(f"{assets.MOD}:{assets.stack_id(target)}", recipe["result"]["id"])

    def test_backpack_tier_recipes_and_loot_preserve_storage_ownership(self):
        for tier in assets.TIERS[1:]:
            recipe = self.recipes[tier.item]
            self.assertEqual(f"{assets.MOD}:backpack_smithing" if tier.material == "netherite" else f"{assets.MOD}:backpack_upgrade", recipe["type"])
        netherite = self.recipes["netherite_backpack"]
        self.assertEqual("minecraft:netherite_upgrade_smithing_template", netherite["template"]["item"])
        self.assertEqual(f"{assets.MOD}:diamond_backpack", netherite["base"]["item"])
        self.assertEqual("minecraft:netherite_ingot", netherite["addition"]["item"])
        for tier in assets.TIERS:
            table = json.loads(self.outputs[f"{assets.DATA}/loot_table/blocks/{tier.item}.json"])
            self.assertEqual([], table["pools"])
        base = self.recipes["backpack"]
        flattened = "".join(base["pattern"])
        self.assertEqual(4, flattened.count("L"))
        self.assertEqual(4, flattened.count("S"))
        self.assertEqual(1, flattened.count("C"))
        self.assertEqual(4, "".join(self.recipes["iron_backpack_from_copper"]["pattern"]).count("I"))
        self.assertEqual({"type": f"{assets.MOD}:dye_backpack"}, self.recipes["dye_backpack"])

    def test_worn_profile_matches_production_cuboids_and_atlas_bounds(self):
        profile = json.loads(self.outputs[f"{assets.ASSET}/backpack_profiles.json"])
        self.assertEqual([64, 64], profile["atlas_size"])
        for tier in profile["tiers"]:
            model = self.models[f'{assets.ASSET}/models/block/{tier["id"]}_closed.json']
            self.assertEqual([part["name"] for part in model["elements"]], [part["name"] for part in tier["parts"]])
            for part, element in zip(tier["parts"], model["elements"]):
                self.assertEqual(element["from"], part["from"])
                self.assertEqual(element["to"], part["to"])
                width, height, depth = [part["to"][i] - part["from"][i] for i in range(3)]
                self.assertLessEqual(2 * (width + depth), 64, "CubeListBuilder unwrapped UV width")
                self.assertLessEqual(height + depth, 64, "CubeListBuilder unwrapped UV height")
                self.assertIn(part["texture"], profile["material_tints"])

    def test_worn_profile_fits_a_torso_with_armor_clearance(self):
        profile = json.loads(self.outputs[f"{assets.ASSET}/backpack_profiles.json"])
        transform = profile["wear_transform"]
        translate, scale = transform["translation_pixels"], transform["scale"]
        offset = profile["source_to_player_body"]["offset"]
        self.assertEqual([.90, 1.00, .70], scale)
        self.assertEqual([0, 0, .70], translate)
        self.assertEqual(1, transform["armor_clearance_pixels"])
        for tier in profile["tiers"]:
            with self.subTest(tier=tier["id"]):
                points = [[translate[axis] + (offset[axis] - point[axis]) * scale[axis] for axis in range(3)]
                          for point in element_points(tier["parts"])]
                low, high = point_bounds(points)
                self.assertAlmostEqual(-low[0], high[0], msg="Side pockets remain centered on the torso")
                self.assertGreaterEqual(high[0] - low[0], 12.5, "Side pouches must contribute a visible silhouette")
                self.assertLessEqual(high[0] - low[0], 13.25, "Keep the pouches inside the full shoulder width")
                self.assertGreaterEqual(low[1], -2, "Bedroll rises no more than two pixels past the shoulders")
                self.assertLessEqual(low[1], -1, "The bedroll must be visible over the shoulder line")
                self.assertGreaterEqual(high[1], 13, "The bag covers the back to the upper hips")
                self.assertLessEqual(high[1], 13.75, "Do not extend toward the knees")
                self.assertLessEqual(high[2], 10.5, "Front pocket depth remains bounded")
                for armored, back_plane in ((False, 2), (True, 3)):
                    clearance = low[2] + (transform["armor_clearance_pixels"] if armored else 0) - back_plane
                    self.assertGreater(clearance, 0, "The straps must not intersect the torso or chestplate")
                    self.assertLessEqual(clearance, .3, "Do not let the pack float away from the back")
                core = [part for part in tier["parts"] if part["name"].startswith("body_") or part["name"] == "flap_top"]
                core_low, core_high = point_bounds(element_points(core))
                self.assertGreaterEqual((core_high[0] - core_low[0]) * scale[0], 9.4)
                self.assertGreaterEqual((core_high[1] - core_low[1]) * scale[1], 11.25)

    def test_side_pouches_are_mirrored_attached_and_clear_the_moving_lid(self):
        for tier in assets.TIERS:
            with self.subTest(tier=tier.item):
                parts = {part["name"]: part for part in assets.backpack_elements(tier, False)}
                pocket_names = {f"side_pocket_{side}_{piece}" for side in ("left", "right")
                                for piece in ("body", "cap", "strap", "clasp", "welt")}
                self.assertTrue(pocket_names.issubset(parts))
                for piece in ("body", "cap", "strap", "clasp", "welt"):
                    left, right = parts[f"side_pocket_left_{piece}"], parts[f"side_pocket_right_{piece}"]
                    self.assertEqual([16 - left["to"][0], *left["from"][1:]], right["from"])
                    self.assertEqual([16 - left["from"][0], *left["to"][1:]], right["to"])
                    self.assertEqual(left["faces"], right["faces"])
                    self.assertNotIn("rotation", left)
                    expected_tint = 0 if piece == "body" else -1 if piece == "clasp" else 1
                    self.assertTrue(all(face.get("tintindex", -1) == expected_tint for face in left["faces"].values()))
                for side in ("left", "right"):
                    pocket, wall = parts[f"side_pocket_{side}_body"], parts[f"body_{side}"]
                    self.assertEqual(min(pocket["to"][0], wall["to"][0]), max(pocket["from"][0], wall["from"][0]),
                                     "The pouch must sit flush against the shell")
                    self.assertGreaterEqual(pocket["from"][1], wall["from"][1])
                    self.assertLessEqual(pocket["to"][2], wall["to"][2])
                    self.assertGreaterEqual(pocket["to"][1] - pocket["from"][1], 4)
                    self.assertGreaterEqual(pocket["to"][2] - pocket["from"][2], 4)
                top = max(parts[name]["to"][1] for name in pocket_names)
                moving = assets.flap_parts(tier)
                self.assertFalse(pocket_names & set(moving), "Side pouch lids do not move with the main lid")
                for progress in (0, .25, .5, .75, 1):
                    angle = 45 * progress * progress * (3 - 2 * progress)
                    lid = [{**parts[name], "rotation": {"origin": [8, 11.25, 11.75], "axis": "x", "angle": angle}}
                           for name in moving]
                    for piece in lid:
                        low, high = point_bounds(element_points([piece]))
                        if low[0] < 3 or high[0] > 13:
                            self.assertGreaterEqual(low[1], top, "The moving lid must clear both side caps")

    def test_deeper_front_pouch_keeps_its_flap_and_tier_fittings_attached(self):
        for tier in assets.TIERS:
            with self.subTest(tier=tier.item):
                parts = {part["name"]: part for part in assets.backpack_elements(tier, False)}
                pocket = parts["front_pocket"]
                panel = parts["pocket_panel"]
                self.assertEqual(pocket["to"][2], parts["body_front"]["from"][2])
                self.assertEqual(panel["to"][2], pocket["from"][2])
                self.assertGreaterEqual(parts["body_front"]["from"][2] - panel["from"][2], 3)
                self.assertEqual(pocket["to"][1], parts["pocket_flap"]["from"][1])
                self.assertGreater(parts["pocket_flap"]["to"][2], pocket["from"][2])
                for name in ("pocket_latch", tier.material + "_pocket_edge", "pocket_left_guard", "pocket_right_guard"):
                    if name in parts:
                        low, high = point_bounds(element_points([parts[name]]))
                        self.assertLess(low[2], panel["from"][2], f"{name} must remain visible in front of the leather")
                        self.assertGreaterEqual(high[2], panel["from"][2], f"{name} must remain attached")

    def test_exterior_display_anchor_clears_all_tier_decorations(self):
        path = assets.ROOT / "src/client/java/com/kadamitas/fabricatedbackpacks/client/render/BackpackDisplayState.java"
        source = path.read_text(encoding="utf-8")
        def pixels(name):
            match = re.search(rf"private static final float {name} = ([0-9.]+)F / 16F;", source)
            self.assertIsNotNone(match, f"Missing actual display constant {name}")
            return float(match.group(1))
        center_y, mount_z, size = pixels("POCKET_Y"), pixels("POCKET_FRONT"), pixels("DISPLAY_SIZE")
        display_low = [8 - size / 2, center_y - size / 2]
        display_high = [8 + size / 2, center_y + size / 2]
        for tier in assets.TIERS:
            with self.subTest(tier=tier.item):
                parts = assets.backpack_elements(tier, False)
                pocket = next(part for part in parts if part["name"] == "pocket_panel")
                for axis in (0, 1):
                    self.assertGreater(display_low[axis], pocket["from"][axis])
                    self.assertLess(display_high[axis], pocket["to"][axis])
                fronts = []
                for part in parts:
                    low, high = point_bounds(element_points([part]))
                    if all(low[axis] < display_high[axis] and high[axis] > display_low[axis] for axis in (0, 1)):
                        fronts.append(low[2])
                gap = min(fronts) - mount_z
                self.assertGreaterEqual(gap, .05 - 1e-6, "The default icon must clear every overlapping fitting")
                self.assertLessEqual(pocket["from"][2] - mount_z, .55 + 1e-6, "Keep the icon close to the pocket")

    def test_gold_extends_piglin_safety_without_replacing_other_armor(self):
        tag = json.loads(self.outputs["src/main/resources/data/minecraft/tags/item/piglin_safe_armor.json"])
        self.assertEqual({"replace": False, "values": ["fabricated_backpacks:gold_backpack"]}, tag)

    def test_metal_automation_blocks_extend_pickaxe_speed_without_harvest_requirements(self):
        path = "src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json"
        tag = json.loads(self.outputs[path])
        self.assertEqual({"replace": False, "values": ["fabricated_backpacks:conduit_bundle",
                                                       "fabricated_backpacks:steam_engine"]}, tag)
        for block in tag["values"]:
            self.assertIn(f"{assets.ASSET}/blockstates/{block.split(':', 1)[1]}.json", self.outputs)
        # This contribution selects mining speed, not any needs_*_tool harvest tier.
        self.assertEqual({path}, {name for name in self.outputs if "/data/minecraft/tags/block/" in name})
        if TARGET_JAR is not None:
            with ZipFile(TARGET_JAR) as jar:
                self.assertIn("data/minecraft/tags/block/mineable/pickaxe.json", jar.namelist())

    def test_utility_tool_rules_are_manual_and_resolve_native_resources(self):
        rules = {Path(path).stem: json.loads(data) for path, data in self.outputs.items() if "/backpack_tools/" in path}
        self.assertEqual({"shearing", "tilling", "flattening"}, set(rules))
        for name, rule in rules.items():
            with self.subTest(rule=name):
                self.assertTrue(rule["manual_only"])
                self.assertFalse(rule["require_correct_tool"])
                self.assertTrue(rule["items"])
                self.assertTrue(rule.get("blocks") or rule.get("entities"))
                self.assertEqual(100 if name == "shearing" else 10, rule["priority"])
                self.assertTrue(all(re.fullmatch(r"#?minecraft:[a-z0-9_/]+", value)
                                    for key in ("items", "blocks", "entities") for value in rule.get(key, [])))
        self.assertEqual(["minecraft:sheep", "minecraft:mooshroom", "minecraft:snow_golem"], rules["shearing"]["entities"])
        if TARGET_JAR is not None:
            with ZipFile(TARGET_JAR) as jar:
                names = set(jar.namelist())
                for rule in rules.values():
                    for item in rule["items"]:
                        resource = item.split(":", 1)[1]
                        path = f"data/minecraft/tags/item/{resource}.json" if item.startswith("#") else f"assets/minecraft/models/item/{resource}.json"
                        self.assertIn(path, names)
                    for block in rule.get("blocks", []):
                        self.assertIn(f"assets/minecraft/blockstates/{block.split(':', 1)[1]}.json", names)

    def test_static_body_and_animated_flap_exactly_partition_the_source(self):
        profile = json.loads(self.outputs[f"{assets.ASSET}/backpack_profiles.json"])
        hinge = profile["flap_hinge"]
        self.assertEqual({"origin": [8, 11.25, 11.75], "axis": "x", "closed_angle": 0, "open_angle": 45, "duration_ticks": 8}, hinge)
        for tier in profile["tiers"]:
            full = self.models[f'{assets.ASSET}/models/block/{tier["id"]}_closed.json']
            opened = self.models[f'{assets.ASSET}/models/block/{tier["id"]}_open.json']
            body = self.models[f'{assets.ASSET}/models/block/{tier["id"]}_body.json']
            full_parts = {part["name"]: part for part in full["elements"]}
            body_parts = {part["name"]: part for part in body["elements"]}
            moving = set(tier["flap_parts"])
            self.assertEqual(len(moving), len(tier["flap_parts"]))
            self.assertEqual(set(full_parts), set(body_parts) | moving)
            self.assertFalse(set(body_parts) & moving, "A moving flap must not also render in the chunk model")
            for name, part in body_parts.items():
                self.assertEqual(full_parts[name], part)
            for part in opened["elements"]:
                if part["name"] in moving:
                    self.assertEqual(hinge["origin"], part["rotation"]["origin"])
                    self.assertEqual(hinge["open_angle"], part["rotation"]["angle"])
            for progress in (0, .25, .5, .75, 1):
                angle = hinge["open_angle"] * progress * progress * (3 - 2 * progress)
                for name in moving:
                    part = {**full_parts[name], "rotation": {"origin": hinge["origin"], "axis": "x", "angle": angle}}
                    for side in assets.SIDES:
                        self.assertTrue(all(-16 <= coordinate <= 32 for point in assets.vertices(part, side) for coordinate in point))

    def test_offline_renders_are_nonempty_bounded_and_color_separated(self):
        # These checks detect broken geometry/render input; they do not replace
        # inspecting the image or testing the models in an actual game client.
        for tier in assets.TIERS:
            model = self.models[f"{assets.ASSET}/models/block/{tier.item}_closed.json"]
            standard = assets.render_model(model, self.rasters, size=72)
            dyed = assets.render_model(model, self.rasters, size=72, body=0x54839C, trim=0xDBC99B)
            self.assertNotEqual(standard.png(), dyed.png())
            occupied = sum(pixel != assets.rgb("202C36") for pixel in standard.pixels)
            self.assertGreater(occupied, 800)
            self.assertLess(occupied, 72 * 72 * .8)
            for x in range(72):
                self.assertEqual(assets.rgb("202C36"), standard.at(x, 0))
                self.assertEqual(assets.rgb("202C36"), standard.at(x, 71))

    def test_automation_profiles_partition_static_and_moving_geometry_exactly(self):
        profile = json.loads(self.outputs[f"{assets.ASSET}/steam_engine_profiles.json"])
        self.assertEqual(1, profile["schema"])
        self.assertEqual("radians", profile["phase_units"])
        self.assertEqual([64, 64], profile["atlas_size"])
        self.assertEqual({"body", "wheel", "rod", "piston"}, set(profile["groups"]))
        full = self.models[f"{assets.ASSET}/models/block/steam_engine.json"]
        body = self.models[f"{assets.ASSET}/models/block/steam_engine_body.json"]
        names = [part["name"] for group in profile["groups"].values() for part in group]
        self.assertEqual(len(names), len(set(names)))
        self.assertEqual(set(names), {part["name"] for part in full["elements"]})
        self.assertEqual({part["name"] for part in profile["groups"]["body"]}, {part["name"] for part in body["elements"]})
        self.assertFalse({part["name"] for part in body["elements"]} &
                         {part["name"] for group in ("wheel", "rod", "piston") for part in profile["groups"][group]})
        for group in profile["groups"].values():
            for part in group:
                size = [part["to"][i] - part["from"][i] for i in range(3)]
                self.assertLessEqual(2 * (size[0] + size[2]), 64)
                self.assertLessEqual(size[1] + size[2], 64)
                self.assertIn(part["texture"], profile["material_textures"])
        states = json.loads(self.outputs[f"{assets.ASSET}/blockstates/steam_engine.json"])["variants"]
        self.assertEqual(8, len(states))
        for facing, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active in ("false", "true"):
                self.assertEqual({"model": f"{assets.MOD}:block/steam_engine_body", "y": angle}, states[f"facing={facing},active={active}"])
        for block in ("conduit_bundle", "steam_engine"):
            self.assertEqual([], json.loads(self.outputs[f"{assets.DATA}/loot_table/blocks/{block}.json"])["pools"])

    def test_engine_cylinder_is_octagonal_and_wheel_chimney_have_real_openings(self):
        groups = assets.automation.engine_parts(assets)
        boiler = [part for part in groups["body"] if part["name"].startswith("boiler_") and not part["name"].startswith("boiler_foot")]
        self.assertEqual(6, len(boiler))
        tangent = 3 * math.tan(math.pi / 8)
        for iy in range(-12, 13):
            for iz in range(-12, 13):
                y, z = iy / 4, iz / 4
                expected = abs(y) <= 3 and abs(z) <= 3 and abs(y) + abs(z) <= 3 + tangent
                self.assertEqual(expected, any(inside_part((4.8, 7.25 + y, 10.25 + z), part) for part in boiler), (y, z))
        for sector in range(8):
            angle = math.radians(22.5 + sector * 45)
            point = (2.5 * math.cos(angle), 2.5 * math.sin(angle), 0)
            self.assertFalse(any(inside_part(point, part) for part in groups["wheel"]), "Spoked wheel sector must remain genuinely open")
        self.assertFalse(any(inside_part((4, 14, 10.5), part) for part in groups["body"]), "Chimney is made of four walls around an open center")
        body = {part["name"]: part for part in groups["body"]}
        self.assertLess(body["output_socket"]["from"][1], body["plinth_cap"]["to"][1], "Output socket must attach to the plinth")
        self.assertTrue(inside_part((6.6, 8.4, 7.4), body["steam_pipe_to_boiler"]))
        self.assertTrue(any(inside_part((6.6, 8.4, 7.4), part) for part in boiler), "Steam pipe must penetrate the boiler")

    def test_engine_linkage_stays_connected_and_inside_its_block_through_a_full_turn(self):
        groups = assets.automation.engine_parts(assets)
        minimum_slider, maximum_slider = math.inf, -math.inf
        for degrees in range(0, 361, 5):
            angle = math.radians(degrees)
            pin_x, pin_y, slider, rod_angle = assets.automation.linkage(angle)
            self.assertAlmostEqual(assets.automation.ROD_LENGTH, math.hypot(pin_x - slider, pin_y - assets.automation.WHEEL_CENTER[1]), places=10)
            self.assertAlmostEqual(pin_x, slider + assets.automation.ROD_LENGTH * math.cos(rod_angle), places=10)
            self.assertAlmostEqual(pin_y, assets.automation.WHEEL_CENTER[1] + assets.automation.ROD_LENGTH * math.sin(rod_angle), places=10)
            self.assertGreaterEqual(slider - 3, 1.5 - 1e-8, "Retracted shaft stays inside the working cylinder's rear cap")
            self.assertLessEqual(slider - 3, 4.5, "Extended shaft still penetrates the working cylinder")
            minimum_slider, maximum_slider = min(minimum_slider, slider), max(maximum_slider, slider)
            model = assets.automation.engine_model(assets, groups, angle)
            low, high = point_bounds(element_points(model["elements"]))
            self.assertTrue(all(value >= -1e-6 for value in low), (degrees, low))
            self.assertTrue(all(value <= 16 + 1e-6 for value in high), (degrees, high))
            actual = {part["name"]: part for part in model["elements"]}
            # Independently compose the wheel's local element rotation, then
            # the engine phase, and compare with the production review model.
            for part in groups["wheel"]:
                for face in assets.SIDES:
                    expected = [assets.rotated_vertex(point, {"origin": [0, 0, 0], "axis": "z", "angle": degrees})
                                for point in assets.vertices(part, face)]
                    expected = [[point[i] + assets.automation.WHEEL_CENTER[i] for i in range(3)] for point in expected]
                    for wanted, observed in zip(expected, assets.vertices(actual[part["name"]], face)):
                        for first, second in zip(wanted, observed): self.assertAlmostEqual(first, second, places=5)
        self.assertAlmostEqual(4.5, minimum_slider)
        self.assertAlmostEqual(7.0, maximum_slider)

    def test_conduit_types_and_public_mode_materials_are_distinct(self):
        hashes = set()
        for kind in assets.automation.KINDS:
            model = self.models[f"{assets.ASSET}/models/item/{kind}_conduit.json"]
            self.assertEqual({"pipe", "collar_north", "collar_south"}, {part["name"] for part in model["elements"]})
            parts = {part["name"]: part for part in model["elements"]}
            pipe, north, south = (parts[name] for name in ("pipe", "collar_north", "collar_south"))
            self.assertEqual([6.75, 6.75], pipe["from"][:2])
            self.assertEqual([9.25, 9.25], pipe["to"][:2])
            self.assertLess(north["from"][2], pipe["from"][2])
            self.assertLess(pipe["from"][2], north["to"][2], "The pipe remains physically inside its north collar")
            self.assertLess(south["from"][2], pipe["to"][2], "The pipe remains physically inside its south collar")
            self.assertLess(pipe["to"][2], south["to"][2])
            self.assertEqual(([6.25, 6.25, 0], [9.75, 9.75, 16]), point_bounds(element_points(model["elements"])))
            for index, first in enumerate(model["elements"]):
                for second in model["elements"][index + 1:]:
                    for axis in range(3):
                        for a in (first["from"][axis], first["to"][axis]):
                            for b in (second["from"][axis], second["to"][axis]):
                                if a != b: continue
                                area = math.prod(max(0, min(first["to"][other], second["to"][other])
                                                     - max(first["from"][other], second["from"][other]))
                                                 for other in range(3) if other != axis)
                                self.assertEqual(0, area, "No overlapping coplanar faces may fight in the held item")
            for hand in ("firstperson_righthand", "firstperson_lefthand"):
                transform = model["display"][hand]
                self.assertTrue(all(.35 <= value <= .5 for value in transform["scale"]))
                yaw = math.radians(transform["rotation"][1])
                # Both hand poses show the long axis diagonally, rather than pointing its cap at the camera.
                self.assertGreater(abs(math.sin(yaw)) * 16 * transform["scale"][0], 4)
                self.assertGreater(abs(math.cos(yaw)) * 16 * transform["scale"][2], 4)
            for role in ("tube", "collar", "endpoint", "endpoint_insert", "endpoint_extract", "endpoint_both"):
                data = self.outputs[f"{assets.ASSET}/textures/block/automation/{kind}_{role}.png"]
                digest = hashlib.sha256(data).hexdigest()
                self.assertNotIn(digest, hashes, (kind, role))
                hashes.add(digest)
        manifest = json.loads(self.outputs[f"{assets.ASSET}/asset_manifest.json"])
        self.assertEqual(list(assets.automation.ITEMS), manifest["automation_items"])
        self.assertIn("tools/generate_automation_assets.py", manifest["inputs"])
        self.assertIn("tools/assets/automation_strings.json", manifest["inputs"])

    def test_recipe_ingredients_and_parents_exist_in_exact_target(self):
        if TARGET_JAR is None:
            self.skipTest("Pass --minecraft-jar for exact-target vanilla-resource validation")
        with ZipFile(TARGET_JAR) as jar:
            names = set(jar.namelist())
            version = json.loads(jar.read("version.json"))
            self.assertEqual("1.21.1", version["id"])
            for recipe_id, recipe in self.recipes.items():
                ingredients = list(recipe.get("key", {}).values()) + recipe.get("ingredients", [])
                ingredients.extend(recipe[key] for key in ("template", "base", "addition") if key in recipe)
                for ingredient in ingredients:
                    with self.subTest(recipe=recipe_id, ingredient=ingredient):
                        self.assertIsInstance(ingredient, dict)
                        self.assertIn(set(ingredient), ({"item"}, {"tag"}))
                        kind = next(iter(ingredient))
                        namespace, item = ingredient[kind].split(":")
                        if namespace == "minecraft":
                            location = f"assets/minecraft/models/item/{item}.json" if kind == "item" else f"data/minecraft/tags/item/{item}.json"
                            self.assertIn(location, names)
                        else:
                            self.assertEqual(assets.MOD, namespace)
                            self.assertIn(item, self.items)
            self.assertIn("assets/minecraft/models/item/generated.json", names)
            self.assertIn("assets/minecraft/models/item/handheld.json", names)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft-jar", type=Path)
    arguments, unittest_arguments = parser.parse_known_args()
    TARGET_JAR = arguments.minecraft_jar
    unittest.main(argv=[sys.argv[0], *unittest_arguments], verbosity=2)
