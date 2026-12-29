"""Build the optional in-game walkthrough packs for the project's own Minecraft version."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

from verification.project import ROOT, release_coordinates
from verification.runner import minecraft_jar

MOD = "fabricated_backpacks:"
LOCAL = {"backpack_qa": "native-qa-pack", "fabricated_qa": "native-automation-qa-pack", "interop": "interop/qa-pack"}


def item(name, **fields):
    return {"id": name if ":" in name else MOD + name, "count": 1,
            **({"components": {MOD + key: value for key, value in fields.items()}} if fields else {})}


def inventory(size, *contents):
    return {"size": size, "entries": [{"slot": i, "item": stack, "count": count}
                                      for i, (stack, count) in enumerate(contents)]}


def tank(liquid=None, amount=0, remainder=0):
    if not liquid:
        return item("tank_upgrade")
    return item("tank_upgrade", tank_fluid={"fluid": "minecraft:" + liquid},
                settings={"amount": amount, "amount_droplets": remainder})


def bag(tier, *upgrades, contents=None):
    name = tier + "_backpack"
    slots = {"gold": 3, "netherite": 7}[tier]
    fields = {"upgrades": inventory(slots, *((upgrade, 1) for upgrade in upgrades))}
    if contents:
        fields["contents"] = contents
    data = json.dumps({"backpack": item(name, **fields)}, separators=(",", ":"))
    return f"{MOD}{name}[facing=north]{data}"


def give(*stacks):
    return [f"give @s {stack if ':' in stack else MOD + stack}" for stack in stacks]


def place(blocks):
    # Preflight every cell before adding equipment. A repeated run must leave existing blocks alone.
    return [f"execute unless block {pos} minecraft:air run return fail" for pos in blocks] + [
        f"setblock {pos} {block} keep" for pos, block in blocks.items()]


def bundle(**modes):
    # Same face order and two-bit mode values as ConduitBundleBlockEntity.
    values = {"extract": 0, "insert": 1, "both": 2, "off": 3}
    faces = ("down", "up", "north", "south", "west", "east")
    data = {"installed": 7}
    for kind, rule in modes.items():
        data[kind + "_modes"] = sum(values[rule.get(face, "off")] << (2 * index) for index, face in enumerate(faces))
    return MOD + "conduit_bundle" + json.dumps(data, separators=(",", ":"))


def walkthroughs():
    floor = "fill -5 79 -5 10 79 8 minecraft:smooth_stone replace minecraft:air"
    basic = {"setup": [floor, *give("backpack", "netherite_backpack", "advanced_magnet_upgrade",
              "auto_smelting_upgrade", "advanced_pump_upgrade", "tank_upgrade", "battery_upgrade",
              "minecraft:apple 5", "minecraft:water_bucket", "minecraft:raw_iron 2", "minecraft:coal",
              "minecraft:iron_chestplate", "minecraft:leather"), "tp @s 0.5 80 0.5 0 10",
              "tellraw @s {text:'Open your bag and pick Help. Try putting an apple in your bag.'}"]}
    views = {
        "engine_view": "0.5 80 -0.5 0 20.5", "pipe_view": "1.5 80 -0.5 0 28.37",
        "north_interface": "3.3 80 1.9 85.99762 33.275177", "north_stub": "3.3 80 1.9 83.68354 33.179389",
        "south_interface": "3.3 80 3.12 95.05 31.790921", "network_view": "5.8 80 -2.5 33.4 12.3",
        "filter_source": "17.5 80 -0.5 0 29.25", "filter_destination": "17.5 80 5.5 -180 29.25",
        "filter_interface": "15.2 80 1.9 -86.234 31.7", "filter_network": "20 80 4.8 132.614 18.247",
    }
    machines = {name: ["tp @s " + position] for name, position in views.items()}
    machines["setup"] = [floor, *give("steam_engine", "item_conduit 16", "fluid_conduit 16", "energy_conduit 16",
                         "conduit_wrench", "minecraft:coal 8", "minecraft:water_bucket", "minecraft:golden_pickaxe",
                         "netherite_backpack"), "function fabricated_qa:engine_view",
                         "tellraw @s {text:'Place the engine at 0 80 2. Bundle the three conduits at 1 80 2.'}"]
    receiver = item("battery_upgrade", settings={"external_output": False})
    endpoints = {
        "1 80 1": "minecraft:chest[facing=north]", "1 80 3": bag("gold", tank("water", 4000)),
        "4 80 2": bag("gold", tank(), receiver), "2 80 2": bundle(), "3 80 2": bundle(),
    }
    connect = ["item replace block 1 80 1 container.0 with minecraft:iron_ingot 16", "function fabricated_qa:network_view"]
    machines["connect"] = [f"execute unless block 1 80 2 {MOD}conduit_bundle run return fail",
                           *place(endpoints), *connect, "tellraw @s {text:'Set the north item and south liquid faces to Extract.'}"]
    machines["ready"] = [floor, *place({
        "0 80 2": MOD + "steam_engine",
        "1 80 2": bundle(item={"north": "extract", "east": "both"}, fluid={"south": "extract", "east": "both"},
                        energy={"west": "extract", "east": "both"}), **endpoints}),
        "item replace block 0 80 2 container.0 with minecraft:coal 2",
        "item replace block 0 80 2 container.1 with minecraft:water_bucket", *connect]
    idle = {"north": "insert", "south": "insert"}
    machines["filters"] = ["fill 13 79 -3 22 79 7 minecraft:smooth_stone replace minecraft:air", *place({
        "17 80 1": bag("netherite", tank("lava", 1000, 9), tank("water", 2000, 17), item("battery_upgrade", settings={"amount": 1000}),
                        contents=inventory(120, (item("minecraft:iron_ingot"), 16), (item("minecraft:cobblestone"), 24))),
        "17 80 3": bag("netherite", tank(), tank(), receiver),
        "17 80 2": bundle(item=idle, fluid=idle, energy={"north": "extract", "south": "insert"}),
    }), "function fabricated_qa:filter_interface"]
    return {"backpack_qa": basic, "fabricated_qa": machines, "interop": logistics()}

def logistics():
    """Optional external block IDs live in this pack only."""
    engine = "logistics:power/creative_engine"
    pad = "minecraft:smooth_stone"
    bag_block = MOD + "backpack[facing=north]"
    fixtures = {
        "0 65 0": "minecraft:chest", "2 65 0": bag_block,
        "1 65 0": 'logistics:pipe/item_extractor_pipe{LogisticsData:{ModuleState:{extractionmodule:{extract_direction:"4"}}}}',
        "1 64 0": engine + "[facing=up,powered=false]", "0 65 4": bag_block, "2 65 4": "logistics:pipe/glass_tank",
        "1 65 4": "logistics:pipe/fluid_extractor_pipe{LogisticsData:{FeatureDir:4}}",
        "1 64 4": engine + "[facing=up,powered=false]", "0 65 8": bag_block, "1 65 8": engine + "[facing=west,powered=false]",
    }
    return {
        "setup": [*place(fixtures), f"fill -3 64 -3 5 64 11 {pad} replace minecraft:air",
                  "item replace block 0 65 0 container.0 with minecraft:cobblestone 32",
                  *give("tank_upgrade", "battery_upgrade", "minecraft:water_bucket"), "tp @s 1.5 65 -2.5 0 15"],
        "items_start": ["setblock 1 63 0 minecraft:redstone_block keep"],
        "items_read": ["data get block 0 65 0", "data get block 1 65 0 LogisticsData",
                       'data get block 2 65 0 backpack.components."fabricated_backpacks:contents"'],
        "fluids_start": ["# Fill the bag through its tank menu first.", "setblock 1 63 4 minecraft:redstone_block keep"],
        "fluids_read": ["data get block 2 65 4 LogisticsData.Tank", "data get block 1 65 4 LogisticsData.Parcels",
                        "data get block 0 65 4 backpack"],
        "energy_charge": ["# Turn off Power nearby machines and freeze the test world before stepping.",
                          f"execute if block 1 64 8 {pad} run setblock 1 64 8 minecraft:redstone_block", "tick step 100"],
        "energy_read": ['data get block 0 65 8 backpack.components."fabricated_backpacks:upgrades".entries[{slot:0}].item.components."fabricated_backpacks:settings".amount',
                        "data get block 2 65 8 LogisticsData.components.energy.amount"],
        "energy_receiver": [f"execute unless block 1 65 8 {engine} run return fail",
                            "execute unless block 2 65 8 minecraft:air run return fail",
                            f"execute if block 1 64 8 minecraft:redstone_block run setblock 1 64 8 {pad}",
                            "setblock 1 65 8 logistics:power/copper_cable",
                            "setblock 2 65 8 logistics:automation/macerator[facing=north,lit=false] keep"],
    }


def write(folder: Path, name, functions, version, formats):
    folder.mkdir(exist_ok=True, parents=True)
    meta = {"pack": {"description": f"{name} for isolated Minecraft {version} test worlds",
                     "min_format": formats, "max_format": formats}}
    (folder / "pack.mcmeta").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8", newline="\n")
    root = folder / "data" / name / "function"
    root.mkdir(exist_ok=True, parents=True)
    for key, commands in functions.items():
        text = f"# Generated by tools/qa_pack.py for a new, empty {version} test world.\n"
        (root / (key + ".mcfunction")).write_text(text + "\n".join(commands) + "\n", encoding="utf-8", newline="\n")
    print(f"{len(functions)} functions in {folder}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sync-local", action="store_true", help="Also refresh the three legacy local fixture folders.")
    args = parser.parse_args()
    _, version = release_coordinates(ROOT)
    with ZipFile(minecraft_jar(ROOT)) as jar:
        metadata = json.loads(jar.read("version.json"))
    if metadata["id"] != version:
        raise ValueError("The Minecraft cache and project version differ")
    pack = metadata["pack_version"]
    formats = [pack["data_major"], pack["data_minor"]]
    for name, functions in walkthroughs().items():
        write(ROOT / "build/qa-packs" / name, name, functions, version, formats)
        if args.sync_local:
            write(ROOT / ".codex-local" / LOCAL[name], name, functions, version, formats)


if __name__ == "__main__":
    main()
