# Native conduits and steam engine

![Three strands run from a steam engine to the side of a teal backpack](media/26.4.1/connected-workbench.png)

In **Minecraft Java Edition 26.4.1**, a placed backpack can feed coal and water to a steam engine and take power back through the same bundle. Install a tank for liquids and a battery for power. You can try moving items with just a chest and a bag.

## Try a machine network

For a survival setup, put a chest and an empty placed backpack a few blocks apart. Connect them with item conduits. Open the plate touching the chest, set items to **Pull out**, and leave the backpack end on **Put in**. Put iron in the chest. It should appear in the bag. If it stays put, check the modes, redstone settings and filters on **both** ends.

For development, run `python tools/qa_pack.py` after the Fabric build. Install the generated `build/qa-packs/backpack_qa` and `build/qa-packs/fabricated_qa` directories in a **fresh test world's** `datapacks` folder. Enable commands, reload and check `/datapack list`. These functions place real blocks at fixed coordinates near Y 80, give items or move you. Use only a disposable world with clear space.

| Command | Expected result |
| --- | --- |
| `/function backpack_qa:setup` | Try a first bag with apples, upgrades, fuel and water. |
| `/function fabricated_qa:ready` | A prewired network moves 16 iron ingots, 4,000 mB of water and power to the receiving bag at 4 80 2. The engine has a separate water bucket and coal. |
| `/function fabricated_qa:filters` | Two bags and a bundle near 17 80 2. Pick an item and a liquid to pass. Check what stayed in the source and what arrived. |
| `/function fabricated_qa:setup` | Build by hand in a separate empty area at the same coordinates as **ready**. Place the engine at 0 80 2 and all three strands at 1 80 2. Then run `/function fabricated_qa:connect` and set the source faces. |

Choose **ready** or the hand-built setup in a given world. Each setup checks its target cells before placing the network. The automated `fixtures` scenario runs the native pack checks in its own world. The separate `interop` pack requires a compatible external mod.

## Shared conduit bundles

Place an item conduit, then use a fluid or energy conduit on the same block. You can fit one of each type together. Each strand connects on its own, even at turns and forks. Using a type that is already there extends it to the next block.

Each strand narrows after the flat plate to reach the bag or engine. **Right-click the plate** to choose what that strand does. To change another side, close the menu and click its plate. A pipe above the bag leaves room for the lid to open partway. You can still reach every slot.

Watch the lights near each end. A green band follows items, a blue band follows liquids and a gold band follows power. A band moving toward a machine means something went in. A band moving away means something came out. One flash can cover several transfers.

| Button | What happens at this plate |
| --- | --- |
| Pull out | Take from the block and send it down the pipe. |
| Put in | Fill the block with what comes down the pipe. |
| Both ways | Let resources go in or out. |
| Off | Close this connection for that type. |

Items and liquids start on **Put in** so a new pipe leaves the contents of a chest or tank alone. Power starts on **Both ways**. Set one end to **Pull out** to start sending items.

Under **Redstone**, pick **Always**, **Signal on** or **Signal off**. These choices control when the pipe can pull things out. The pipe can still put things in.

### Change a connection

- Use the wrench on an outer tube to change its direction. **Off** hides the plate. Use the wrench on the thin tube to reconnect it.
- Wrench a link between two conduits to cut it. Wrench that side of the center to reconnect it.
- Sneak-use the wrench or mine a strand to remove just that type. The other strands keep their settings. Mining the last strand restores any water the block held. In Creative, mining removes one strand without dropping it.
- When the world breaks the whole bundle, all installed types drop if drops are enabled. Resources stay in the machines until a transfer succeeds.

### Item and fluid filters

Choose **Filter** next to **Items** or **Liquids**. Click a blue **+** and pick a picture. Click **Off** to switch to **Only these**, then choose **Done**. Picking a picture leaves your items and liquids in place.

![Only cobblestone can leave through the item pipe on this side](media/26.4.1/conduit-filter.png)

| Filter | With pictures | With no pictures |
| --- | --- | --- |
| Off (default) | Everything can pass | Everything can pass |
| Only these | Just the types you picked | Nothing passes |
| Skip these | Everything except the types you picked | Everything can pass |

Try **Only these** with cobblestone. Iron stays in the chest. On the liquid row, try **Only these** with water. Lava stays in the tank. Both ends of the pipe must let the same type through. Each row has room for nine pictures. Power has no type filter.

Right-click a picture or focus it and press Delete to clear it. Escape returns to the same plate from the picker. Search by name, registry ID, `@namespace`, `#tooltip`, quoted phrase or `-exclusion`. The picker includes liquids that have no bucket. With [optional JEI](INTEGRATION.md#conduit-filters-and-ingredient-browsers), you can also drag an item, liquid or filled bucket onto a blue square.

Conduits compare registered types. A renamed stack still matches its type and keeps its name and other details during transfer. Flowing liquids use their source type. An empty **Only these** list on a conduit closes the pipe. An [Advanced Pump](UI_REVISION.md#move-water) with no liquid examples accepts all liquids.

## Steam engine

1. Open the engine with an empty hand. Put a water bucket in **Bucket**, the top left box. Take the empty bucket on the right.
2. Put coal or another furnace fuel in **Fuel** below. **Making power** means it is working. The blue bar shows water and the gold bar shows power.
3. Connect an energy conduit to a battery or machine. **Pause** saves the unused fuel time. **Start** picks up where you stopped.

When the engine makes power, the flywheel turns, the piston slides, the grate glows and the chimney puffs. The little dial rises while the engine runs. Open the menu to see the exact amounts of water and power.

![A working steam engine with water, power and a Pause button](media/26.4.1/steam-engine.png)

| If the engine says… | Try this |
| --- | --- |
| Add water | Put a water bucket in the top left box or connect a water pipe. |
| Take buckets | Empty the top right box. The full bucket will drain by itself. |
| Check bucket | Free the top right box and try a water bucket. A small tank or transfer limit can prevent a whole bucket from draining. Try a pipe. |
| Add fuel | Put coal in the bottom left box. |
| Clear output | Take the leftovers from **Out**, the bottom right box. |
| Power full | Connect something that can take power. Check the engine side and the pipe direction. |
| Drain water | The server reduced the tank size. Pipe out extra water. |
| Paused | Choose **Start** to resume. |

![Taking the 16 empty buckets makes room for the next one](media/26.4.1/take-buckets.png)

Use the wrench on the engine to open **Engine Sides**. Pick a face, then choose **Into engine**, **Out of engine**, **Both ways** or **Off** for items and water. Power can go **Out of engine** or be **Off**. Closing one side stops pipes and existing connections on that side. You can still use the slots by hand.

![The east side allows items and water in both directions and stops power output](media/26.4.1/engine-sides.png)

At the default settings the engine uses 1 mB of water to make 40 energy per productive tick. It holds 4,000 mB of water and 32,000 energy and sends up to 256 energy per tick. Pausing stops generation. Existing power can still leave and containers can still drain. Breaking the engine returns an item with its contents, side settings and remaining fuel time.

## Interoperability and routing

Fabric and Quilt use Fabric Transfer API and Team Reborn Energy. Forge and NeoForge use [native interfaces](INTEGRATION.md#neoforge-and-forge). The engine, conduits and placed backpacks work together on each loader.

For liquid transfers, install a tank in both backpacks. Leave room in the receiving tank. Set **Pull out** on the source and **Put in** at the destination. For power, install a battery in each bag and use the same directions. Keep **Power nearby machines** on at the source and turn it off on the receiving battery. With **Both ways**, batteries avoid sending power back and forth.

Every face of a physical endpoint shares the same bandwidth. Loaded networks take turns serving sources and destinations. Each chunk tracks nearby conduits. Editing a link rebuilds only the networks touching that change, including the members of an oversized network. Routing skips unloaded chunks.

Default conduit limits are 8 items per 10 ticks, 100 mB per tick and 256 energy per tick. See [server configuration](CONFIGURATION.md) for `automation.conduits` and `automation.engine` in `config/fabricated_backpacks.json`. See [integration](INTEGRATION.md) for simulation, rollback and the limits of third-party handlers.
