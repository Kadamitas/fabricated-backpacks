#!/usr/bin/env python3
"""Audit the on-disk resource graph against the catalogs and matching vanilla client."""
import argparse
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile

from asset_pipeline.automation import ITEMS, KINDS
from asset_pipeline.catalog import CONVERSIONS, CREATIVE_ONLY, MOD, ROOT, SIDES, TIERS, read_upgrade_ids

RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets" / MOD
DATA = RESOURCES / "data" / MOD


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read(path):
    return json.loads(path.read_bytes())


def manifest_check():
    manifest = read(ASSETS / "asset_manifest.json")
    for key, parent in (("inputs", ROOT), ("files", RESOURCES), ("project_artifacts", ROOT)):
        for name, digest in manifest[key].items():
            path = (parent / name).resolve()
            require(path.is_relative_to(parent) and path.is_file(), f"Invalid manifest path {name}")
            require(hashlib.sha256(path.read_bytes()).hexdigest() == digest, f"Outdated {name}")
    return manifest


def inventory(folder):
    return {path.stem for path in folder.glob("*.json")}


def check_catalog(manifest):
    upgrades = set(read_upgrade_ids())
    bags = {tier.item for tier in TIERS}
    conversions = {name for _, _, name in CONVERSIONS}
    items = bags | upgrades | conversions | {"upgrade_base"} | set(ITEMS)
    actual = inventory(ASSETS / "items")
    require(items == actual, f"Item definition mismatch {items ^ actual}")
    require(len(items) == manifest["registered_item_count"], "Registered item count mismatch")
    lang = read(ASSETS / "lang/en_us.json")
    for tag in (DATA / "tags").rglob("*.json"):
        category, *parts = tag.relative_to(DATA / "tags").with_suffix("").parts
        key = ".".join(("tag", category, MOD, *parts))
        require(lang.get(key, "").strip(), f"Missing display name for {key}")
    require(lang.get(f"block.{MOD}.experience", "").strip(), "Missing liquid experience name")
    for name in items:
        for key in ("item", "block" if name in bags else "tooltip"):
            require(lang.get(f"{key}.{MOD}.{name}", "").strip(), f"Missing {key} text for {name}")
    for tag, expected in (("backpacks", bags), ("upgrades", upgrades), ("stack_conversions", conversions),
                          ("conduits", {f"{kind}_conduit" for kind in KINDS})):
        data = read(DATA / f"tags/item/{tag}.json")
        require(not data["replace"] and sorted(data["values"]) == sorted(f"{MOD}:{n}" for n in expected),
                f"Wrong members in {tag}")
    blocks = bags | {"steam_engine", "conduit_bundle"}
    require(inventory(ASSETS / "blockstates") == blocks, "Missing or unexpected blockstates")
    for block in blocks:
        require(read(DATA / f"loot_table/blocks/{block}.json")["pools"] == [], f"Duplicate drops for {block}")
    for tag, values in (("block/mineable/pickaxe", ["conduit_bundle", "steam_engine"]),
                        ("item/piglin_safe_armor", ["gold_backpack"])):
        contribution = read(RESOURCES / f"data/minecraft/tags/{tag}.json")
        require(contribution == {"replace": False, "values": [f"{MOD}:{v}" for v in values]}, f"Invalid {tag}")
    return items


def check_recipes(items, vanilla):
    def reference(name, category):
        namespace, identifier = name.split(":")
        if namespace == "minecraft":
            resource = f"assets/minecraft/{category}/{identifier}.json"
            require(vanilla is None or resource in vanilla, f"Unknown vanilla resource {resource}")
        else:
            require(namespace == MOD and identifier in items, f"Unknown item {name}")

    results = set()
    for path in (DATA / "recipe").glob("*.json"):
        recipe = read(path)
        if "result" not in recipe:
            require(recipe["type"] == f"{MOD}:dye_backpack", f"Missing recipe result in {path}")
            continue
        output = recipe["result"]["id"]
        reference(output, "items")
        results.add(output.removeprefix(f"{MOD}:"))
        keys = recipe.get("key", {})
        if "pattern" in recipe:
            require(set("".join(recipe["pattern"])) - {" "} == set(keys), f"Pattern mismatch in {path}")
        for ingredient in [*keys.values(), *recipe.get("ingredients", []),
                           *(recipe[k] for k in ("base", "addition", "template") if k in recipe)]:
            reference(ingredient, "items")
        if "source" in recipe:
            require(recipe["source"] in keys.values() and recipe["type"] == f"{MOD}:backpack_upgrade",
                    f"Upgrade recipe would lose components in {path}")
    expected = items - set(CREATIVE_ONLY)
    require(results == expected, f"Craftable item mismatch {results ^ expected}")
    for path in (DATA / "backpack_tools").glob("*.json"):
        tool = read(path)
        require(tool["manual_only"] and (tool.get("blocks") or tool.get("entities")), f"Invalid rule in {path}")
        for item in tool["items"]:
            if item.startswith("#minecraft:"):
                tag = item.removeprefix("#minecraft:")
                require(vanilla is None or f"data/minecraft/tags/item/{tag}.json" in vanilla, f"Unknown {item}")
            else:
                reference(item, "items")
        for block in tool.get("blocks", []):
            reference(block, "blockstates")


def check_models(vanilla):
    def resolve(name, folder="models", suffix=".json"):
        namespace, path = name.split(":")
        file = f"assets/{namespace}/{folder}/{path}{suffix}"
        found = (vanilla is None or file in vanilla) if namespace == "minecraft" else (RESOURCES / file).is_file()
        require(found, f"Missing {file}")

    for path in (ASSETS / "items").glob("*.json"):
        resolve(read(path)["model"]["model"])
    for path in (ASSETS / "blockstates").glob("*.json"):
        for variant in read(path)["variants"].values():
            resolve(variant["model"])
    for path in (ASSETS / "models").rglob("*.json"):
        model = read(path)
        if "parent" in model:
            resolve(model["parent"])
        textures = model.get("textures", {})
        for value in textures.values():
            resolve(value, "textures", ".png")
        for element in model.get("elements", []):
            require(set(element["faces"]) == set(SIDES), f"Missing face in {path}")
            for face in element["faces"].values():
                require(face["texture"].removeprefix("#") in textures, f"Unbound texture in {path}")
                u, v, right, bottom = face["uv"]
                require(0 <= u < right <= 16 and 0 <= v < bottom <= 16, f"Invalid UV in {path}")

    def parts(name):
        return {p["name"] for p in read(ASSETS / f"models/block/{name}.json")["elements"]}

    def partition(name, whole, moving):
        body = parts(f"{name}_body")
        require(not body.intersection(moving) and body.union(moving) == whole, f"Invalid moving parts for {name}")

    for tier in read(ASSETS / "backpack_profiles.json")["tiers"]:
        partition(tier["id"], parts(tier["id"] + "_closed"), set(tier["flap_parts"]))
    engine = read(ASSETS / "steam_engine_profiles.json")
    groups = engine["groups"]
    require(engine["schema"] == 2 and set(groups) == {"body", "wheel", "rod", "piston", "needle", "coals"},
            "Invalid engine animation groups")
    moving = [part["name"] for key in groups if key != "body" for part in groups[key]]
    require(len(moving) == len(set(moving)), "Duplicate moving engine part")
    partition("steam_engine", parts("steam_engine"), set(moving))


def audit(jar):
    manifest = manifest_check()
    target = read(RESOURCES / "fabric.mod.json")["depends"]["minecraft"]
    vanilla = None
    if jar:
        with ZipFile(jar) as archive:
            require(json.loads(archive.read("version.json"))["id"] == target, f"Expected Minecraft {target}")
            vanilla = set(archive.namelist())
    items = check_catalog(manifest)
    check_recipes(items, vanilla)
    check_models(vanilla)
    print(f"Validated {len(items)} items and {len(manifest['files'])} resources",
          f"against Minecraft {target}" if jar else "(vanilla references unchecked)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft-jar", type=Path)
    try:
        audit(parser.parse_args().minecraft_jar)
    except (OSError, ValueError, KeyError) as error:
        sys.exit(f"Asset check failed: {error}")
