"""Registry inputs and the matching project-owned palette and recipe data."""
from dataclasses import dataclass
import json
from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[2]
MOD = "fabricated_backpacks"
ASSET = f"src/main/resources/assets/{MOD}"
DATA = f"src/main/resources/data/{MOD}"
PROJECT_ICON = "docs/media/project-icon.png"
SIDES = ("north", "south", "east", "west", "up", "down")
BODY_COLOR = 0xB97843
TRIM_COLOR = 0x503B36


@dataclass(frozen=True)
class Tier:
    item: str
    name: str
    material: str
    palette: tuple[str, str, str, str]


TIERS = (
    Tier("backpack", "Leather Backpack", "leather", ("503B32", "866344", "BC9661", "E7C78C")),
    Tier("copper_backpack", "Copper Backpack", "copper", ("653B35", "A85E41", "E19760", "F6C38A")),
    Tier("iron_backpack", "Iron Backpack", "iron", ("444C59", "808C9A", "C6CFCE", "F0EFE0")),
    Tier("gold_backpack", "Gold Backpack", "gold", ("796032", "BE9039", "F4CC58", "FFF1AC")),
    Tier("diamond_backpack", "Diamond Backpack", "diamond", ("24596B", "3B9EAA", "81DDCE", "D7FFF0")),
    Tier("netherite_backpack", "Netherite Backpack", "netherite", ("27252F", "49404E", "797079", "BAA096")),
)

DESCRIPTIONS = {
    "pickup": "Collect matching items when you walk over them.",
    "filter": "Control which items may enter or leave the backpack.",
    "magnet": "Draw nearby matching items into the backpack.",
    "feeding": "Eat selected food from the backpack when you are hungry.",
    "compacting": "Combine stored materials into their compact crafting forms.",
    "void": "Discard selected incoming items according to your filter.",
    "restock": "Top up matching inventory stacks from the backpack.",
    "deposit": "Move selected backpack items into a connected inventory.",
    "refill": "Keep selected hotbar stacks supplied from the backpack.",
    "inception": "Carry backpacks inside this backpack with safe nesting limits.",
    "everlasting": "Protect this backpack from environmental item damage.",
    "smelting": "Smelt ingredients with fuel in a built-in furnace.",
    "smoking": "Cook food with fuel in a built-in smoker.",
    "blasting": "Process ores and metals with fuel in a built-in blast furnace.",
    "crafting": "Craft with a full three-by-three workbench.",
    "stonecutter": "Cut stone using recipes from a built-in stonecutter.",
    "jukebox": "Play from a two-disc playlist in the carried or placed backpack.",
    "tool_swapper": "Switch to a suitable tool stored in the backpack.",
    "tank": "Store fluid in a tank, with dedicated container slots.",
    "battery": "Store energy and charge compatible items.",
    "pump": "Transfer fluid between the backpack tank and its surroundings.",
    "xp_pump": "Store experience and manage your chosen experience level.",
    "anvil": "Repair and rename items with a built-in anvil.",
    "smithing": "Apply smithing recipes at a built-in smithing table.",
    "infinity": "Provide unlimited copies of stored items. Creative access only.",
    "survival_infinity": "Preserve permitted stored items when they are supplied.",
    "alchemy": "Apply selected potions from the backpack.",
    "mob_catcher": "Capture an eligible creature and release it later.",
}

UPGRADE_NAMES = {
    "xp_pump": "Experience Pump", "tool_swapper": "Tool Swapper", "mob_catcher": "Mob Catcher",
    "stonecutter": "Stonecutter", "survival_infinity": "Survival Infinity",
}

# An original progression: a framed module, a tool that embodies its purpose,
# and accessible materials. Advanced modules build on the corresponding basic.
INGREDIENTS = {
    "pickup": ("hopper", "copper_ingot", "redstone"),
    "filter": ("paper", "iron_ingot", "string"),
    "magnet": ("compass", "iron_ingot", "redstone"),
    "feeding": ("golden_carrot", "wheat", "bowl"),
    "compacting": ("piston", "iron_ingot", "redstone"),
    "void": ("lava_bucket", "obsidian", "redstone"),
    "restock": ("barrel", "copper_ingot", "redstone"),
    "deposit": ("dropper", "copper_ingot", "redstone"),
    "refill": ("dispenser", "iron_ingot", "redstone"),
    "inception": ("ender_chest", "diamond", "ender_pearl"),
    "everlasting": ("nether_star", "netherite_ingot", "obsidian"),
    "smelting": ("furnace", "copper_ingot", "coal"),
    "smoking": ("smoker", "copper_ingot", "coal"),
    "blasting": ("blast_furnace", "iron_ingot", "coal"),
    "crafting": ("crafting_table", "iron_ingot", "stick"),
    "stonecutter": ("stonecutter", "iron_ingot", "smooth_stone"),
    "jukebox": ("jukebox", "copper_ingot", "amethyst_shard"),
    "tool_swapper": ("iron_pickaxe", "iron_ingot", "redstone"),
    "tank": ("bucket", "copper_ingot", "glass"),
    "battery": ("lightning_rod", "copper_ingot", "redstone_block"),
    "pump": ("bucket", "iron_ingot", "piston"),
    "xp_pump": ("experience_bottle", "gold_ingot", "lapis_lazuli"),
    "anvil": ("anvil", "iron_ingot", "smooth_stone"),
    "smithing": ("smithing_table", "iron_ingot", "diamond"),
    "survival_infinity": ("nether_star", "netherite_ingot", "diamond_block"),
    "alchemy": ("brewing_stand", "gold_ingot", "glass_bottle"),
    "mob_catcher": ("ender_pearl", "gold_ingot", "lead"),
}


DOMAIN = ROOT / "src/main/java/com/kadamitas/fabricatedbackpacks/domain"
CREATIVE_ONLY = ("infinity_upgrade", "stack_upgrade_omega_tier")
LANGUAGES = ("ui_strings.json", "browser_strings.json", "automation_strings.json")


def enum_ids(name: str) -> list[str]:
    source = (DOMAIN / f"{name}.java").read_text(encoding="utf-8")
    ids = re.findall(r'^\s+[A-Z][A-Z_0-9]*\("([a-z_0-9]+)"', source, re.MULTILINE)
    if not ids or len(ids) != len(set(ids)):
        raise ValueError(f"Empty or duplicate identifiers in {name}")
    return ids


def read_upgrade_ids() -> list[str]:
    if enum_ids("BackpackTier") != [tier.item for tier in TIERS]:
        raise ValueError("BackpackTier changed. Update the matching palettes in catalog.py.")
    return enum_ids("UpgradeKind")


def stack_id(level: int) -> str:
    return "stack_upgrade_starter_tier" if level == 0 else f"stack_upgrade_tier_{level}"


def conversion_id(source: int, target: int) -> str:
    return f"{stack_id(source)}_to_tier_{target}_conversion"


CONVERSIONS = tuple((start, end, conversion_id(start, end)) for start in range(4) for end in range(start + 1, 5))


def identity(item: str) -> tuple[str, bool, bool]:
    advanced, automatic = item.startswith("advanced_"), item.startswith("auto_")
    family = item.removeprefix("advanced_").removeprefix("auto_").removesuffix("_upgrade")
    return family, advanced, automatic


def shaped(result: str, pattern, key, count=1, recipe_type="minecraft:crafting_shaped", **extra):
    return {"type": recipe_type, "category": "equipment", "pattern": pattern, "key": key,
            "result": {"id": f"{MOD}:{result}", "count": count}, **extra}


def ring_recipe(result: str, center: str, ring: str, **extra):
    return shaped(result, ["MMM", "MUM", "MMM"], {"M": ring, "U": center}, **extra)


def generate_recipes(upgrades):
    recipes = {
        "backpack": shaped("backpack", ["SLS", "LCL", "SLS"], {"S": "minecraft:string", "L": "minecraft:leather", "C": "minecraft:chest"}),
        "dye_backpack": {"type": f"{MOD}:dye_backpack"},
        "upgrade_base": shaped("upgrade_base", ["SCS", "IPI", "SCS"], {"S": "minecraft:string", "C": "minecraft:copper_ingot", "I": "minecraft:iron_nugget", "P": "minecraft:paper"}),
    }
    for result, source, material in (
            ("copper_backpack", "backpack", "copper_ingot"), ("iron_backpack", "backpack", "iron_ingot"),
            ("gold_backpack", "iron_backpack", "gold_ingot"), ("diamond_backpack", "gold_backpack", "diamond")):
        recipes[result] = ring_recipe(result, f"{MOD}:{source}", f"minecraft:{material}",
                                      recipe_type=f"{MOD}:backpack_upgrade", source=f"{MOD}:{source}")
    recipes["iron_backpack_from_copper"] = shaped("iron_backpack", [" I ", "IBI", " I "], {"I": "minecraft:iron_ingot", "B": f"{MOD}:copper_backpack"},
                                                       recipe_type=f"{MOD}:backpack_upgrade", source=f"{MOD}:copper_backpack")
    recipes["netherite_backpack"] = {
        "type": "minecraft:smithing_transform", "template": "minecraft:netherite_upgrade_smithing_template",
        "base": f"{MOD}:diamond_backpack", "addition": "minecraft:netherite_ingot", "result": {"id": f"{MOD}:netherite_backpack", "count": 1},
    }
    for item in upgrades:
        if item in CREATIVE_ONLY:
            continue
        if item.startswith("stack_"):
            if "downgrade" in item:
                level = int(item[-1])
                center = "upgrade_base" if level == 1 else f"stack_downgrade_tier_{level - 1}"
                recipes[item] = shaped(item, [" S ", "SUS", " C "], {"S": "minecraft:string", "U": f"{MOD}:{center}", "C": "minecraft:iron_chain"})
            elif item == "stack_upgrade_starter_tier":
                recipes[item] = shaped(item, [" I ", "IUI", " R "], {"I": "minecraft:iron_ingot", "U": f"{MOD}:upgrade_base", "R": "minecraft:redstone"})
            else:
                level = int(item[-1])
                material = ("iron_ingot", "gold_ingot", "diamond", "netherite_ingot")[level - 1]
                recipes[item] = ring_recipe(item, f"{MOD}:{stack_id(level - 1)}", f"minecraft:{material}")
            continue
        family, advanced, automatic = identity(item)
        if advanced:
            recipes[item] = shaped(item, [" G ", "GUG", " R "], {"G": "minecraft:gold_ingot", "U": f"{MOD}:{family}_upgrade", "R": "minecraft:comparator"})
        elif automatic:
            recipes[item] = shaped(item, [" H ", "RUR", " C "], {"H": "minecraft:hopper", "R": "minecraft:redstone", "U": f"{MOD}:{family}_upgrade", "C": "minecraft:comparator"})
        else:
            tool, material, support = INGREDIENTS[family]
            recipes[item] = shaped(item, [" M ", "TUT", " S "], {"M": f"minecraft:{tool}", "T": f"minecraft:{material}", "U": f"{MOD}:upgrade_base", "S": f"minecraft:{support}"})
    for source, target, item in CONVERSIONS:
        material = ("iron_ingot", "gold_ingot", "diamond", "netherite_ingot")[target - 1]
        center = "upgrade_base" if target == source + 1 else conversion_id(source, target - 1)
        recipes[item] = ring_recipe(item, f"{MOD}:{center}", f"minecraft:{material}")
        recipes[f"{item}_apply"] = {"type": "minecraft:crafting_shapeless", "category": "equipment",
            "ingredients": [f"{MOD}:{stack_id(source)}", f"{MOD}:{item}"], "result": {"id": f"{MOD}:{stack_id(target)}", "count": 1}}
    return recipes


def translations(upgrades):
    lang = {
        "itemGroup.fabricated_backpacks": "Fabricated Backpacks",
        "itemGroup.fabricated_backpacks.main": "Fabricated Backpacks",
        "container.fabricated_backpacks.backpack": "Backpack",
        "container.fabricated_backpacks.equipment": "Wear a bag",
        "key.category.fabricated_backpacks": "Fabricated Backpacks",
        "key.fabricated_backpacks.open": "Open Backpack",
        "key.fabricated_backpacks.equip": "Equip or Unequip Backpack",
        "key.fabricated_backpacks.browser": "Open Recipe Browser",
        "key.fabricated_backpacks.sort": "Sort Backpack",
        "key.fabricated_backpacks.toggle_upgrade": "Toggle Backpack Upgrades",
        "tooltip.fabricated_backpacks.capacity": "%s storage slots",
        "tooltip.fabricated_backpacks.upgrade_slots": "%s upgrade slots",
        "tooltip.fabricated_backpacks.open": "Use to open. Sneak and use to set it down.",
        "tooltip.fabricated_backpacks.equip": "To wear it, open Settings and pick Wear a bag.",
        "tooltip.fabricated_backpacks.dye": "Dye the bag and its trim separately.",
        "tooltip.fabricated_backpacks.contents_hint": "Hold Shift to see inside.",
        "tooltip.fabricated_backpacks.contents_summary": "%s items in %s / %s slots",
        "tooltip.fabricated_backpacks.contents_empty": "The backpack is empty.",
        "tooltip.fabricated_backpacks.contents_counts": "The total above counts every item.",
        "tooltip.fabricated_backpacks.netherite_progression": "Smith with the vanilla Netherite Upgrade Smithing Template + Netherite Ingot.",
        "tooltip.fabricated_backpacks.upgrade_base": "A blank frame for crafting backpack upgrades.",
        "tooltip.fabricated_backpacks.advanced": "Expanded controls and matching options.",
        "tooltip.fabricated_backpacks.automatic": "Automatically supplies inputs and collects results.",
        "tooltip.fabricated_backpacks.creative_only": "Creative access only",
        "item.fabricated_backpacks.upgrade_base": "Upgrade Frame",
    }
    for tier in TIERS:
        lang[f"item.{MOD}.{tier.item}"] = tier.name
        lang[f"block.{MOD}.{tier.item}"] = tier.name
    for item in upgrades:
        family, advanced, automatic = identity(item)
        if item.startswith("stack_"):
            if "omega" in item:
                name, description = "Omega Stack Upgrade", "Set the stack limit to its maximum. Creative access only."
            elif "downgrade" in item:
                level = int(item[-1])
                name = f"Stack Downgrade {('I', 'II', 'III')[level - 1]}"
                description = f"Limit each storage slot to one {8 * 2 ** (level - 1)}th of its usual stack size."
            else:
                level = 0 if "starter" in item else int(item[-1])
                name = "Starter Stack Upgrade" if level == 0 else f"Stack Upgrade {('I', 'II', 'III', 'IV')[level - 1]}"
                multiplier = "1.5" if level == 0 else str(2 ** level)
                description = f"Multiply the backpack's storage stack limits by {multiplier}."
        else:
            display = UPGRADE_NAMES.get(family, family.replace("_", " ").title())
            name = ("Advanced " if advanced else "Automatic " if automatic else "") + display + " Upgrade"
            description = DESCRIPTIONS[family]
            if advanced and family == "jukebox":
                description = "Manage a twenty-four-disc paged playlist with track, shuffle and repeat controls."
            elif advanced:
                description += " Expanded controls and matching options."
            elif automatic:
                description += " Automatically supplies inputs and collects results."
        lang[f"item.{MOD}.{item}"] = name
        lang[f"tooltip.{MOD}.{item}"] = description
    for source, target, item in CONVERSIONS:
        first = "Starter" if source == 0 else ("I", "II", "III", "IV")[source - 1]
        second = ("I", "II", "III", "IV")[target - 1]
        lang[f"item.{MOD}.{item}"] = f"Stack Conversion: {first} to {second}"
        lang[f"tooltip.{MOD}.{item}"] = f"Combine with a {first} stack upgrade to obtain tier {second}."
    # UI prose lives in one explicit input, so regeneration never discards it.
    for filename in LANGUAGES:
        ui_path = ROOT / "tools/assets" / filename
        additions = json.loads(ui_path.read_text(encoding="utf-8"))
        if not isinstance(additions, dict) or not all(isinstance(k, str) and isinstance(v, str) for k, v in additions.items()):
            raise ValueError("UI strings must be a JSON object containing only string values")
        lang.update(additions)
    return dict(sorted(lang.items()))
