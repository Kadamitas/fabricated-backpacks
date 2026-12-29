# Fabricated Backpacks

<img src="docs/media/project-icon.png" alt="Original gold backpack model" width="144" height="144">

**1.1.0 · Minecraft Java Edition 1.21.1 · Java 21**

Wear a backpack over your armor or set it beside a steam engine. Each of the six tiers has stitched leather, a rolled flax sleeping mat and hardware that matches the tier. The mat moves with the lid as you open a placed bag. Mobs that carry backpacks now show them on their backs.

## Installation

Choose **one** file for your loader and install the same build on both client and server. Back up existing worlds before updating. Keep worlds from newer versions of Minecraft separate.

| Loader | Backpack JAR | Also install |
| --- | --- | --- |
| Fabric 0.19.3 | `fabricated-backpacks-1.1.0+mc1.21.1.jar` | Fabric API 0.116.15+1.21.1 |
| Quilt 0.30.2 | `fabricated-backpacks-quilt-1.1.0+mc1.21.1.jar` | Fabric API 0.116.15+1.21.1 |
| Forge 52.1.22 | `fabricated-backpacks-forge-1.1.0+mc1.21.1.jar` | No additional library |
| NeoForge 21.1.269 | `fabricated-backpacks-neoforge-1.1.0+mc1.21.1.jar` | No additional library |

The Fabric and Quilt builds include Team Reborn Energy 4.1.0. **Cobblemon 1.7.3** is an optional compatibility target on Fabric. JEI is optional. The backpack equipment slot and recipe browser are built in.

## What is included

- Six backpack tiers, from leather to netherite, with persistent contents,
  upgrades, remembered slots and settings.
- Original 3D leather models, separate body and trim colors, tier fittings,
  placed blocks, a worn model and a selected-item exterior display.
- A native backpack equipment slot that leaves the chest armor slot available.
- Modular collection, filtering, processing, transfer, resource, music,
  protection and mob-capture upgrades.
- Loader-specific item, fluid and energy transfer interfaces with
  placed-backpack output for compatible machines and cables.
- Native item, fluid and energy conduits that share one block space, plus a
  fuel-and-water steam engine with a moving flywheel and piston.
- Per-interface item/fluid allow/block filters, searchable ghost pickers and
  optional JEI drag-and-drop integration.
- An item and recipe browser with recipes, uses, search, bookmarks, history,
  ingredient displays and server-checked workstation transfer.
- Shift contents previews, per-backpack preferences and private settings
  templates that never copy physical inventory.

See [Features and current limits](docs/FEATURES.md) for the full catalog,
workstation behavior and remaining work.

## First backpack

The leather backpack uses four leather, four string and a chest. The recipe
browser shows the arrangement and subsequent tier recipes. Tier upgrades retain
the contents and settings of your original bag.

Use a held backpack to open it. Sneak-use it on a block to place it, unless an
installed deposit/restock upgrade handles that container interaction. Use a
placed backpack to open it. Sneak-use it with an empty main hand to pick it up
when nobody is viewing it.

Press **G** for the equipment panel and move a backpack into its dedicated slot.
Press **B** to open the equipped backpack. If none is equipped, B looks for one
in the player's inventory. If none exists, it opens the equipment panel.

Hover a backpack and hold **Shift** to preview its stored items. **Prefs** opens
settings, exterior-item controls and personal templates. Display slot numbers
start at 1. Enter 0 to hide the exterior item.

## Backpacks on mobs

Eligible mobs have a 1% chance to spawn with a backpack by default. Set `carriers.enabled` to `false` to stop new carriers or adjust `carriers.spawnChance` in the [server configuration](docs/CONFIGURATION.md). Existing server settings take precedence.

## Controls

These defaults can be changed in Minecraft's Controls screen.

| Action | Default |
| --- | --- |
| Open backpack | B |
| Open equipment panel | G |
| Open recipe browser | V |
| Tool selection action | K |
| Use deposit / restock upgrade | C |
| Force deposit / force restock | Unbound |

V avoids Cobblemon's O party-display binding. Existing saved key choices are
preserved. Change an old O assignment in Controls if needed.

Point at a container and press C to use the first enabled deposit/restock
upgrade on the first carried backpack. Equipment takes priority. The action
does not cascade through unrelated carried bags. Separate optional bindings
can force a particular transfer direction.

The backpack's **Items** button opens the browser. Native workstation screens
also provide a **Recipe browser** button and accept its configured opening key
when a text field is not focused. Put down the cursor item before opening it.

Within the browser, click or R shows recipes. Right click or U shows uses.
Shift-click, middle click or B toggles an item bookmark. Ctrl+F focuses search,
Alt+Left/Right navigates history, and Ctrl+wheel scrolls long ingredient lists.
These internal shortcuts are currently fixed. Search supports names,
`@namespace`, `#tooltip`, quoted phrases and `-exclusions`.

Recipe transfer moves one complete set, or the maximum complete sets up to 64,
into an **already open compatible workstation**. Crafting, stonecutting,
smithing and furnace-family recipes support transfer in portable and vanilla
workstations. Transfer does not craft the result, open a station automatically,
or grant missing ingredients. Other recipe categories remain viewable.

## Documentation

- [Features and current limits](docs/FEATURES.md)
- [Server configuration and data packs](docs/CONFIGURATION.md)
- [Item, fluid and energy integration](docs/INTEGRATION.md)
- [Native conduits and steam engine](docs/AUTOMATION.md)
- [Building and testing](docs/BUILDING.md)
- [1.21.1 compatibility and verification](docs/COMPATIBILITY_1_21_1.md)
- [Changelog](CHANGELOG.md)
- [Original asset pipeline](tools/ASSET_PIPELINE.md)

## License

The project code and original project artwork are available under the
[MIT License](LICENSE). Minecraft and separately supplied dependencies retain
their own licenses.
