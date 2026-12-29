# Fabricated Backpacks

Version **1.1.0** for **Minecraft 26.4.1 on Fabric, Quilt, NeoForge and Forge**.

[See the backpacks in action](GALLERY.md)

Carry a backpack alongside your chest armor, place it in the world, and choose
the upgrades that suit your trip. Six tiers provide 27 to 120 storage cells by
default, with colors, remembered slots, sorting, search and a selected-item
display on the outside.

## Build your backpack

- Collect and move items with pickup, magnet, deposit, restock and refill upgrades.
- Craft, cut stone, repair, smith, smelt, smoke and blast with portable workstations.
- Store fluids, energy and experience, with upgrades for compatible containers
  and automation.
- Play records from a real jukebox inventory: two slots in the basic upgrade,
  **twenty-four physical record slots** by default in the advanced upgrade, with paged libraries up to 256 records, previous/next,
  shuffle, repeat and moving audio.
- Add conditional food and potion use, tool selection, protection, nested storage
  or mob capture. Server settings control capacities and upgrade limits.

The built-in equipment panel and recipe browser need no separate accessory or
recipe-viewer mod. The browser provides recipes, uses, search, bookmarks, ghost
filter selection and ingredient transfer into compatible open workstations.

Backpacks use original 3D models with separate body and trim colors, material
fittings, worn rendering and animated placed lids.

## Monster backpacks

Watch for a roll of canvas on a monster’s back. Eligible monsters have a 1% chance to get a bag if their chest slot is free. The bag can drop when you defeat its wearer.

To change this, close the game or stop the server and edit `config/fabricated_backpacks.json`. Set `carriers.enabled` to `false` to stop new carriers. To adjust frequency, set `carriers.spawnChance` between 0 and 1. Restart to apply changes. Existing carriers keep their backpacks.

## Install and start

Use **Minecraft Java Edition 26.4.1** and **Java 25**. Install the same backpack build and loader on the client and server.

| Build | What to install |
| --- | --- |
| Fabric | Fabric Loader 0.20.1 and Fabric API 0.170.1+26.4.1. Energy is included. |
| Quilt | Quilt Loader 0.30.2. The Quilt JAR includes the API modules and Energy. Leave standalone Fabric API out of this setup. |
| NeoForge | NeoForge 26.4.1.5-beta |
| Forge | Forge 68.0.1 |

All four builds include the equipment slot and recipe browser. JEI is optional on Fabric and NeoForge.

Craft a bag from four leather, four string and a chest. Press **B** and choose **Help** for an illustrated guide. Use **Put in** and **Take out** to move items. Use **Settings** to name your bag, pin favorite items and change its look.
The final tier directly smiths a Diamond Backpack with the vanilla Netherite
Upgrade Smithing Template and a Netherite Ingot, preserving its contents.
Press **G** for equipment, **B** to open a backpack, **O** for the recipe browser,
**C** to use deposit/restock on a looked-at container and **K** for tool selection.
These keys can be rebound in Minecraft's Controls screen.

## Updating

Back up your worlds before updating. The mod does not import items from other backpack mods.

[Feature catalog](FEATURES.md) · [Picture guide](UI_REVISION.md) · [Verification](VERIFICATION.md) · [Source and issues](https://github.com/Kadamitas/fabricated-backpacks)

Code and original project artwork are licensed under MIT.
