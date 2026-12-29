# Fabricated Backpacks

<img src="docs/media/project-icon.png" alt="Original gold backpack model" width="144" height="144">

**Minecraft Java Edition 26.4.1 · Java 25 · 1.1.0**

Carry a backpack without taking off your chest armor. Add a magnet to pick up drops, cook ore while exploring, or put the bag next to a steam engine to move items, liquids and power.

![A red and gold backpack worn over armor on a lantern-lit bridge](docs/media/26.4.1/gallery/on-the-trail.gif)

[Watch the gameplay gallery](docs/GALLERY.md) · [Pack your first bag](docs/UI_REVISION.md)

[Downloads for 1.21.1, 26.3, 26.4 and 26.4.1](docs/RELEASES.md)

## Monster backpacks

Watch for a roll of canvas on a monster’s back. Eligible monsters have a 1% chance to get a bag if their chest slot is free. The bag can drop when you defeat its wearer.

To change this, close the game or stop the server and edit `config/fabricated_backpacks.json`. Set `carriers.enabled` to `false` to stop new carriers. To adjust frequency, set `carriers.spawnChance` between 0 and 1. Restart to apply changes. Existing carriers keep their backpacks.

## Install one build

Use the same loader and matching backpack build on the client and server. Back up existing worlds before updating.

| Loader | Tested version | Install alongside the backpack JAR |
| --- | --- | --- |
| Fabric | 0.20.1 | Fabric API 0.170.1+26.4.1. Energy API 5.0.0 is included. |
| Quilt | 0.30.2 | The Quilt build includes the API modules and Energy it uses. Leave standalone Fabric API out of this setup. |
| NeoForge | 26.4.1.5-beta | Native NeoForge item, fluid and energy interfaces |
| Forge | 68.0.1 | Native Forge capabilities |

The [build guide](docs/BUILDING.md) explains how to produce the four local JARs and check their hashes. The [Quilt packaging notes](ports/quilt/README.md) explain the compatibility changes to nested metadata. The built-in recipe browser and equipment slot work without extra mods. JEI is optional on Fabric and NeoForge. See [verification and limits](docs/VERIFICATION.md) for the exact test scope.

## Try your first bag

1. Craft a chest with four pieces of leather and four pieces of string. **Recipes** shows the pattern. Use the held bag or press **B**.
2. Click an apple, then an empty space in the bag. **Shift-click** moves a stack in one go. **Put in** and **Take out** let you choose which stacks to move.
3. Open **Settings → Wear a bag** or press **G**. Put the bag in the top box. **B** now opens the bag you are wearing.
4. Put an upgrade in a **+** spot on the left. Click its name on the right. Try **Options** to change what it does. Blue boxes hold examples. Picking an example leaves your items where they are.
5. Open **Help** for the illustrated steps and your current keys. Try [the picture guide](docs/UI_REVISION.md) for filters, tanks and settings.

Sneak-use a bag on a block to place it. A deposit or restock upgrade can take priority on containers. Open a placed bag with use. Sneak-use it with an empty main hand to pick it up once all viewers have closed it.

## More to explore

- Six tiers from leather through netherite retain your items and upgrades. Smith a Diamond Backpack with a Netherite Upgrade Smithing Template and a Netherite Ingot for the last tier.
- Dye the body and trim separately. **Settings → Decorate my bag** shows a stored item on the front. Choose 0 or **Hide** to take it off.
- Hover over a bag and hold **Shift** to see inside. **Find** and **Ctrl+F** search storage. Organize items with sorting, saved spots and pinned spots.
- Personal settings templates copy compatible choices and filters. A preview warns when loading them will enable access to your worn bag.
- Portable workstations, disc playback, tool selection, feeding, mob capture, tanks and batteries are in the [upgrade catalog](docs/FEATURES.md).
- Start a [steam engine](docs/AUTOMATION.md#steam-engine) with a water bucket and coal. Its menu shows what to do next. Choose **Pause** to save the remaining fuel.
- Use [conduits](docs/AUTOMATION.md#try-a-machine-network) to move items, liquids and power. Pick **Pull out** at the chest and **Put in** at the bag. Each side has its own settings.

![A running engine, three connected conduits and a decorated backpack](docs/media/26.4.1/gallery/steam-and-conduits.gif)

[Watch the in-game demonstration](docs/media/26.4.1/connected-workbench.mp4). Follow the green light for items, blue for liquid and gold for power.

## Controls

These defaults can be changed in Minecraft's Controls screen.

| Action | Default |
| --- | --- |
| Open backpack | B |
| Open equipment panel | G |
| Open recipe browser | O |
| Tool selection action | K |
| Use deposit / restock upgrade | C |
| Force deposit / force restock | Unbound |

Point at a container and press C to use the first enabled deposit/restock
upgrade on the first carried backpack. Equipment takes priority. The action
stops at that bag. Optional bindings can force a particular transfer direction.

The backpack's **Recipes** button opens the browser. Native workstation screens
also provide an explicit **Recipe browser** button. Configured gameplay bindings
stay inactive while any menu is open. Put down the cursor item before opening it.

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
- [Verification](docs/VERIFICATION.md)
- [Changelog](CHANGELOG.md)
- [Original asset pipeline](tools/ASSET_PIPELINE.md)

## License

The project code and original project artwork are available under the
[MIT License](LICENSE). Minecraft and separately supplied dependencies retain
their own licenses.
