"""One output registry shared by backpack and automation content."""
import hashlib
import json
from pathlib import Path

from . import automation
from .artwork import (Raster, backpack_elements, backpack_model, body_model, entity_atlas,
                      fitting_texture, flap_parts, item_icon, leather_texture)
from .catalog import (ASSET, BODY_COLOR, CONVERSIONS, CREATIVE_ONLY, DATA, DOMAIN, LANGUAGES, MOD,
                      PROJECT_ICON, ROOT, TIERS, TRIM_COLOR, generate_recipes, read_upgrade_ids, translations)
from .render import project_icon

MANIFEST = f"{ASSET}/asset_manifest.json"


class Pack:
    def __init__(self):
        self.outputs = {}
        self.rasters = {}
        self.models = {}

    def _add(self, path, data):
        if path in self.outputs:
            raise ValueError(f"Duplicate resource {path}")
        if path != PROJECT_ICON and not path.startswith(("src/main/resources/assets/", "src/main/resources/data/")):
            raise ValueError(f"Unexpected output {path}")
        if not (ROOT / path).resolve().is_relative_to(ROOT) or ".." in Path(path).parts:
            raise ValueError(f"Unsafe output {path}")
        self.outputs[path] = data

    def json(self, path, value):
        self._add(path, (json.dumps(value, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode())

    def model(self, path, value):
        self.json(path, value)
        self.models[path] = value

    def png(self, path, image):
        self._add(path, image.png())
        self.rasters[path] = image

    def empty_loot(self, block):
        # Block code owns physical drops. A second loot drop would duplicate them.
        self.json(f"{DATA}/loot_table/blocks/{block}.json", {"type": "minecraft:block", "pools": []})

    def item(self, name, **extra):
        model = {"type": "minecraft:model", "model": f"{MOD}:item/{name}", **extra}
        self.json(f"{ASSET}/items/{name}.json", {"model": model})


def backpacks(pack):
    for name in ("body", "trim", "lining", "pocket", "canvas"):
        image = leather_texture(f"leather_{name}")
        pack.png(f"{ASSET}/textures/block/leather_{name}.png", image)
        pack.png(f"{ASSET}/textures/entity/backpack/{name}.png", entity_atlas(image))
    for tier in TIERS:
        image = fitting_texture(tier)
        pack.png(f"{ASSET}/textures/block/fittings/{tier.material}.png", image)
        pack.png(f"{ASSET}/textures/entity/backpack/{tier.material}_fittings.png", entity_atlas(image))
        for suffix, model in (("closed", backpack_model(tier, False)), ("open", backpack_model(tier, True)),
                              ("body", body_model(tier))):
            pack.model(f"{ASSET}/models/block/{tier.item}_{suffix}.json", model)
        pack.json(f"{ASSET}/blockstates/{tier.item}.json", {"variants": {
            f"facing={face},open={opened}": {"model": f"{MOD}:block/{tier.item}_body", "y": angle, "uvlock": False}
            for face, angle in (("north", 0), ("east", 90), ("south", 180), ("west", 270))
            for opened in ("false", "true")}})
        pack.json(f"{ASSET}/models/item/{tier.item}.json", {"parent": f"{MOD}:block/{tier.item}_closed"})
        pack.item(tier.item, tints=[{"type": "minecraft:custom_model_data", "index": index, "default": color}
                                    for index, color in enumerate((BODY_COLOR, TRIM_COLOR))])
        pack.empty_loot(tier.item)


def rules(pack, upgrades):
    utility_tools = {
        "shearing": {"items": ["minecraft:shears"], "entities": ["minecraft:sheep", "minecraft:mooshroom", "minecraft:snow_golem"], "priority": 100},
        "tilling": {"items": ["#minecraft:hoes"], "blocks": ["minecraft:dirt", "minecraft:grass_block", "minecraft:dirt_path", "minecraft:coarse_dirt", "minecraft:rooted_dirt"], "priority": 10},
        "flattening": {"items": ["#minecraft:shovels"], "blocks": ["minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt", "minecraft:podzol", "minecraft:mycelium", "minecraft:rooted_dirt"], "priority": 10},
    }
    for name, rule in utility_tools.items():
        pack.json(f"{DATA}/backpack_tools/{name}.json", {**rule, "manual_only": True, "require_correct_tool": False})
    pack.json(f"{DATA}/tags/item/backpacks.json", {"replace": False, "values": [f"{MOD}:{tier.item}" for tier in TIERS]})
    pack.json(f"{DATA}/tags/item/upgrades.json", {"replace": False, "values": [f"{MOD}:{item}" for item in upgrades]})
    pack.json(f"{DATA}/tags/item/stack_conversions.json", {"replace": False, "values": [f"{MOD}:{item}" for _, _, item in CONVERSIONS]})
    pack.json(f"{DATA}/tags/block/backpacks.json", {"replace": False, "values": [f"{MOD}:{tier.item}" for tier in TIERS]})
    pack.json("src/main/resources/data/minecraft/tags/item/piglin_safe_armor.json",
             {"replace": False, "values": [f"{MOD}:gold_backpack"]})
    pack.json(f"{ASSET}/lang/en_us.json", translations(upgrades))


def gui(pack):
    for name, item in (("upgrades", "upgrade_base"), ("recipes", "crafting_upgrade"), ("sort", "compacting_upgrade"),
                       ("filter", "filter_upgrade"), ("settings", "advanced_tool_swapper_upgrade"), ("music", "jukebox_upgrade")):
        pack.png(f"{ASSET}/textures/gui/sprites/{name}.png", pack.rasters[f"{ASSET}/textures/item/{item}.png"])
    slot = Raster(16, 16)
    slot.rect(4, 5, 12, 13, "78828A")
    slot.rect(5, 6, 11, 12, "464D55")
    slot.rect(6, 2, 10, 5, "78828A")
    slot.rect(7, 3, 9, 5, (0, 0, 0, 0))
    slot.rect(3, 5, 13, 7, "89929A")
    slot.rect(6, 9, 10, 12, "78828A")
    pack.png(f"{ASSET}/textures/gui/sprites/backpack_slot.png", slot)


def profiles(pack):
    profiles = {
        "schema": 1, "coordinate_system": "model pixels, +Y up, backpack front -Z, straps +Z",
        "body_color": BODY_COLOR, "trim_color": TRIM_COLOR,
        "atlas_size": [64, 64], "worn_uv_origin": [0, 0],
        "material_textures": {name: f"{MOD}:entity/backpack/{name}" for name in ("body", "trim", "lining", "pocket", "canvas")},
        "material_tints": {"body": 0, "trim": 1, "lining": 0, "pocket": 0, "canvas": -1, "fittings": -1},
        "source_to_player_body": {
            "note": "Suggested unscaled player-body local cuboids: native_from=offset-source_to; native_to=offset-source_from. Native +Y is down and +Z is behind the wearer. Verify armor clearance and pose in game.",
            "axis_sign": [-1, -1, -1], "offset": [8, 13.75, 15.375],
        },
        "wear_transform": {"translation_pixels": [0, 0, .70], "scale": [.90, 1.00, .70], "armor_clearance_pixels": 1},
        "flap_hinge": {"origin": [8, 11.25, 11.75], "axis": "x", "closed_angle": 0, "open_angle": 45, "duration_ticks": 8},
        "buckle_hinge": {"origin": [8, 11.15, 4.25], "axis": "x", "closed_angle": 0, "open_angle": 24},
        "tiers": [{"id": tier.item, "material": tier.material,
                   "closed_model": f"{MOD}:block/{tier.item}_closed", "open_model": f"{MOD}:block/{tier.item}_open",
                   "body_model": f"{MOD}:block/{tier.item}_body", "flap_parts": flap_parts(tier),
                   "buckle_parts": [name for name in flap_parts(tier) if name.startswith(("buckle_", "flap_tab_"))],
                   "fittings_texture": f"{MOD}:entity/backpack/{tier.material}_fittings",
                   "parts": [{"name": element["name"], "from": element["from"], "to": element["to"],
                              "texture": element["faces"]["north"]["texture"].removeprefix("#"),
                              **({"rotation": element["rotation"]} if "rotation" in element else {})}
                             for element in backpack_elements(tier, False)]} for tier in TIERS],
    }
    pack.json(f"{ASSET}/backpack_profiles.json", profiles)


def manifest(pack, upgrades):
    tools = ROOT / "tools"
    sources = [tools / "generate_assets.py", *Path(__file__).parent.glob("*.py"),
               *(tools / "assets" / name for name in LANGUAGES),
               DOMAIN / "UpgradeKind.java", DOMAIN / "BackpackTier.java"]
    files = {path.removeprefix("src/main/resources/"): hashlib.sha256(data).hexdigest()
             for path, data in sorted(pack.outputs.items()) if path.startswith("src/main/resources/")}
    return {
        "schema": 1, "generator": "tools/generate_assets.py", "license": "MIT",
        "registered_item_count": sum(path.startswith(f"{ASSET}/items/") for path in pack.outputs),
        "backpack_tier_count": len(TIERS), "upgrade_count": len(upgrades), "conversion_count": len(CONVERSIONS),
        "automation_items": list(automation.ITEMS), "creative_only": list(CREATIVE_ONLY),
        "loot_policy": "Backpack block code drops its persisted ItemStack; generated block loot pools are empty to prevent duplicate drops.",
        "texture_policy": "16x16 pixel-cluster item and block textures; 64x64 tiled material atlases; 128x128 mod emblem; 512x512 original production-model project icon. No generated file depends on an external image.",
        "inputs": {path.relative_to(ROOT).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest()
                   for path in sorted(sources, key=lambda p: p.as_posix())},
        "files": files,
        "project_artifacts": {PROJECT_ICON: hashlib.sha256(pack.outputs[PROJECT_ICON]).hexdigest()},
    }


def generate():
    pack = Pack()
    upgrades = read_upgrade_ids()
    backpacks(pack)
    for item in ("upgrade_base", *upgrades, *(entry[2] for entry in CONVERSIONS)):
        pack.png(f"{ASSET}/textures/item/{item}.png", item_icon(item))
        pack.json(f"{ASSET}/models/item/{item}.json",
                  {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{item}"}})
        pack.item(item)
    for recipe_set in (generate_recipes(upgrades), automation.recipes()):
        for name, value in recipe_set.items():
            pack.json(f"{DATA}/recipe/{name}.json", value)
    rules(pack, upgrades)
    gui(pack)
    profiles(pack)
    automation.emit(pack)
    for name in automation.ITEMS:
        pack.item(name)
    pack.png(f"{ASSET}/icon.png", project_icon(pack.rasters, pack.models, scale=1))
    pack.png(PROJECT_ICON, project_icon(pack.rasters, pack.models))
    pack.json(MANIFEST, manifest(pack, upgrades))
    return pack
