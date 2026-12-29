# Original asset pipeline

`generate_assets.py` uses Python 3.11+ and the standard library. It generates the
project's Minecraft cuboid models, blockstates, item definitions, pixel textures,
names, descriptions, crafting recipes, tool-selection rules, tags and deliberately empty block loot.
It also renders `docs/media/project-icon.png`, a 512×512 publishing icon showing
the original gold backpack on dark teal. The small in-game mod emblem is retained.
It does not fetch, read or depend on an external mod's artwork or code.

```powershell
python tools/generate_assets.py
python tools/generate_assets.py --check --review
python tools/test_assets.py --minecraft-jar '<Minecraft 26.4.1 client JAR>'
```

`--check` compares bytes without changing resources. The generator writes only
its declared output paths and never deletes files. The manifest stores SHA-256
hashes of all generated files except itself, plus the generator, UI-language
inputs and upgrade catalog. `tools/test_assets.py` checks those hashes. Edit the
UI, browser and automation strings in `tools/assets/` and regenerate the English
language file. The manifest lists the project icon under `project_artifacts`.

## Materials and geometry

Body and trim have separate grayscale material textures and independent tint
indices, 0 and 1. Untinted material fittings distinguish all six tiers. The item
definitions read two `minecraft:custom_model_data` colors, with fallback colors
`#B97843` and `#503B36`. Placed-block rendering must supply the same two colors.

North is the front of a placed model. Eight facing/open variants per tier omit
waterlogged from the selector so both water states use the same geometry. Every
cuboid has all six opaque faces, with no neighboring-block culling. Full closed
and open models remain available for items, geometry comparison and review. The
open model rotates its flap by 45 degrees around `[8, 11.25, 11.75]`. Shell walls
and the floor expose an actual lined interior. Open bounds may exceed one block
while remaining within Minecraft's `[-16, 32]` model coordinate range.

Placed blockstates render a separate static body model. The profile lists the
flap, tabs, buckles and applicable guard that the block-entity renderer bakes as
native cuboids in block coordinates. The chunk model omits those parts. The client observes
the server's `OPEN` state, interpolates over eight ticks, and applies smoothstep
easing around the shared hinge. The tabs and buckles swing out up to 24 degrees
on a second hinge and settle against the flap. A connected overhead fitting
limits the standard 45-degree lift to 18 degrees. Body and trim colors apply
to both groups. The client keeps animation progress local to the current view.
The renderer uses normal section visibility and a conservative bound around
the full hinge sweep, with a maximum distance of 128 blocks capped by the
configured render distance. It does not register every backpack as global geometry.

`assets/fabricated_backpacks/backpack_profiles.json` contains the same named
cuboids for a Minecraft-native worn mesh. For each cuboid, `CubeListBuilder`
can use UV origin `[0, 0]` on the corresponding 64×64 material atlas. Every
unwrapped cube fits the atlas. Material tint indices and atlas resources are
explicit in the profile. The suggested coordinate map to player-body model
units is `native_from = [8,13.75,15.375] - source_to`, and
`native_to = [8,13.75,15.375] - source_from`. This maps the front outward and
places the straps behind the torso. The profile's `wear_transform` then applies
translation `[0,0,0.70]` in model pixels and scale `[0.90,1.00,0.70]`, plus one pixel
of clearance when chest armor is present. The worn bag stays closed and follows
the player's stride. The decoration shares the bag's movement.

The native item resolver draws exterior items against the front pocket on both
placed and worn packs. Model bounds determine icon size and contact depth
before the renderer applies rotation and bounded depth settings. A separate client
tooltip component renders immutable storage snapshots with full underlying
counts. Neither feature depends on a flat backpack sprite.

Upgrade icons are drawn as distinct 16×16 pixel clusters. A golden corner and
frame identify advanced variants. A small cyan return arrow identifies automatic
machines. Stack conversions show both source and destination tiers. Creative
infinity and omega upgrades have no survival recipe.

## Engine and conduit animation

`asset_pipeline/automation.py` generates the stationary engine body and
`steam_engine_profiles.json`. The client bakes the wheel, connecting rod,
piston, dial needle and grate slits at resource reload. The public `ACTIVE`
flag drives the crank and exhaust. The needle and grate ease back to idle.

`ConduitFittings` uses the neighboring block and facing to taper each strand
from its plate into the model. The chunk mesh contains the fixed sleeves.
The renderer draws transfer bands within 32 blocks. The server groups committed
transfers into 12-tick windows and sends only strand and direction flags.
Use the [connections and motion scenarios](../docs/BUILDING.md#focused-checks)
to inspect joins, moving parts and lid clearance in Minecraft.

## Recipe and drop ownership

`fabricated_backpacks:backpack_upgrade` recipes use modern shaped recipe fields
plus a `source` item ID. Their serializer must copy the input backpack's complete
component state when changing tiers. `minecraft:smithing_transform`
uses `template`, `base`, `addition` and `result` and must preserve the base stack.
The built-in final-tier recipe directly combines a Diamond Backpack, the vanilla
Netherite Upgrade Smithing Template and a Netherite Ingot. Generated tables never
substitute ordinary lossy crafting for these transitions.

`fabricated_backpacks:dye_backpack` is a special recipe with no static result.
The runtime recipe computes body or trim colors from the actual input while
preserving all other backpack components.

Backpack block code is responsible for dropping the exact stored ItemStack.
The six generated block loot tables contain no pools, preventing a second,
uninitialized backpack from dropping alongside it.

The three generated `backpack_tools` rules describe manual shearing, tilling
and path-tool selection using native items, tags and targets. They select an
available physical tool. Vanilla still performs its actual use interaction.
Resource audits check the schema and exact-target item, tag and block IDs.

## Visual review and acceptance

`--review` renders the production cuboids using their real textures and face UVs
with a small orthographic Z-buffer renderer. The review images in
`build/reports/asset-audit/` show all tiers, six orthographic faces, five flap
poses, upgrade icons, the engine linkage, conduit items and the logo. Check
the second buckle hinge and transfer bands in the game client.

The publishing icon uses the same production gold model, face UVs and textures,
an original teal backdrop, and exact 4× pixel enlargement from a 128-pixel render.

Before release, inspect placed, opened, held, dropped, inventory and worn bags
in the actual 26.4.1 client, including armor, dyes, lighting and another player's
view. Check the bottom, sides and facing transitions. Inspect icons at ordinary
GUI scales and verify that resource loading produces no missing-model warnings.
For flap captures, an observing client can inspect
`BackpackBlockEntity.lidOpenness(1F)` after another viewer changes `OPEN`.
The opening values are 0, 0.5 and 1 after 0, 4 and 8 client ticks.
Verify both opening and closing, rapid reversal, each facing, breaking overlays
and resource reload. The offline frames do not replace these client checks.
