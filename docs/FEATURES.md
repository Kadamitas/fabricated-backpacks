# Features and current limits

This guide covers **1.0.1+mc26.4.1**. Start with the [picture guide](UI_REVISION.md) for a first bag. The [verification record](VERIFICATION.md) lists the checks run for each loader.

## Backpack tiers

| Tier | Item ID | Storage cells | Upgrade slots |
| --- | --- | ---: | ---: |
| Leather | `backpack` | 27 | 1 |
| Copper | `copper_backpack` | 45 | 1 |
| Iron | `iron_backpack` | 54 | 2 |
| Gold | `gold_backpack` | 81 | 3 |
| Diamond | `diamond_backpack` | 108 | 5 |
| Netherite | `netherite_backpack` | 120 | 7 |

IDs on this page use the `fabricated_backpacks` namespace. These are the
defaults for new bags; [server configuration](CONFIGURATION.md) can set each tier
to 1–144 storage cells and 0–10 upgrade slots. Tanks, batteries and captured mobs
reserve cells, reducing ordinary storage. Grids use nine columns up to 81 cells
and twelve above that, with pages for additional rows. Saved dimensions travel
with the item. Reducing a default does not discard an existing bag's contents.

The registered item catalog contains six backpacks, 54 functional upgrade
variants, ten stack-tier conversion ingredients and `upgrade_base`. Conversion
ingredients are crafting materials, not installable upgrades.

The [steam engine, conduit wrench and three conduits](AUTOMATION.md) are separate blocks and tools. They work with a placed backpack without using its upgrade slots. Install a tank or a battery in the bag to store liquid or power.

### Crafting and colors

| Feature | Current implementation |
| --- | --- |
| Starter recipe | Four leather, four string and a chest |
| Tier progression | Copper from leather; iron from leather or copper; gold from iron; diamond from gold; smith the Diamond Backpack directly with the vanilla Netherite Upgrade Smithing Template and a Netherite Ingot |
| Component preservation | Tier crafting and direct Netherite smithing transmute the source backpack, retaining its stored data |
| Dyeing | One backpack plus dyes; dyes left of the backpack color the body, dyes right color the trim, dyes in its column color both |
| Washing | Use a dyed backpack on a water cauldron to reset both colors, consuming one water level |
| Default colors | Leather body `#B97843`, dark trim `#503B36` |
| Creative variants | Infinity and Omega Stack have no survival recipe |

Dye mixing and washing preserve the backpack's other components. Check their
executed cases in the verification record before using a new release in
an existing world.

## Storage, menus and equipment

| Area | Present behavior | Current boundary |
| --- | --- | --- |
| Held and inventory use | Open a held item or use the backpack key | The opening key prefers the dedicated equipment slot, then inventory order |
| Placed use | Facing, waterlogging, comparator/hopper access, viewer-controlled lid motion, pickup and stored-stack drops | Targeted rendered checks passed; broader lighting and GUI-scale coverage remains limited |
| Equipment | One persistent native backpack slot alongside chest armor, with third-person rendering | No external accessory API adapter is supplied |
| Gold equipment | An equipped gold backpack satisfies vanilla piglin-safe armor checks through the native item tag | Holding it does not count; theft, attacks and existing anger still follow vanilla rules |
| Death handling | Equipped backpack follows `keepInventory`; ordinary drops respect equipment-drop prevention | Multiplayer, respawn and reconnect results must be checked in the evidence record |
| Inventory movement | Ordinary clicks, shift-click, page selection and protected source slots | The open backpack cannot be moved through its own menu |
| Sorting | Name, count, namespace and tag order; compatible memory cells fill first, then ordinary cells pack | Components are not merged across distinct stacks; excluded/blocked cells and infinite seeds remain protected |
| Search inside storage | Name, `@namespace`, `#tooltip`, phrases and exclusions; matching cells reflow into a filtered view | Physical slot ownership does not change; hidden and malformed click requests are rejected by the server |
| Saved spots | Save one spot, all filled spots or forget all. **Exact matches** also checks item details. | Each saved picture reserves a spot for that type of item. Forgetting a spot leaves its contents alone. |
| Pinned spots | Pin or unpin one spot or the whole bag. Choose a pin color. | Sorting and **Take out** leave pinned spots in place. |
| Bulk transfer | **Put in** or **Take out** opens a choice of matching items or everything that fits. Shift-click a transfer button for everything | Acts on the 27 main-inventory cells; hotbar, armor, offhand and the owning backpack stay put |
| Upgrade panels | Real inventories, ghost filters, tag editing and paged controls; up to 64 filters and 256 configured record slots | Effective saved extents remain accessible after configured defaults shrink |
| Resources | Tank/power columns with values and cursor-container actions | Very large capacities require the numeric value to interpret small amounts |
| Captured mobs | Reserved rectangular cell areas, a model preview and release action | Capture eligibility and collision checks remain server decisions |
| Contents preview | Hold Shift over a backpack for its physical storage grid, retaining enhanced counts | Every stack label and the total use full exact digits; memory ghosts do not count as physical items |
| Exterior item | In **Decorate my bag**, click a picture in the bag grid or enter a spot number. Turn the picture or adjust its depth. | A worn or placed bag follows the chosen spot. An empty spot shows its saved item if it has one. |
| Settings persistence | Item settings, player preference defaults, up to 32 private templates and settings data-pack loading/export | Templates contain settings and ghost choices, not physical items or resources; export requires operator permission |
| Automation | Vanilla hoppers, loader-specific item, fluid and energy adapters, nested routing and input/output filters | Mod-specific protection or automation integrations are not implied |
| Identity and archives | Distinct physical bags with colliding identities receive independent IDs; accessed/carried/placed bags have recovery snapshots | Repair preserves each bag's items; it is not a global unloaded-world scan or an item-duplication detector |

Open **Settings → Organize my bag** to pick a sorting order, save spaces for certain items or keep a stack in place.

- **Pick spots** saves places for items. Click a filled spot, or carry an item and click a spot. Right-click to forget one. **Save filled** and **Forget all** apply to the whole bag.
- **Pin spots** keeps the chosen spots in place when you sort or take items out in bulk. Click again to unpin. Choose **Change pin color** to make pins easier to see.
- Choose **Done** to go back to moving items. **Find** changes which spots are visible. Each item still belongs to its original spot.

Default keys are **B** to open a backpack, **G** for equipment, **O** for the
recipe browser and **K** for manual tool selection. **C** transfers against the
looked-at inventory using the first active deposit/restock upgrade in the first
resolved backpack. Separate deposit and restock bindings are available but
unbound by default. All these keys can be changed in Minecraft's controls.

Select an upgrade and use the blue boxes to show it what to look for. Carry an item and click a box to copy a sample. Click with an empty hand to search. Right-click to clear the box. Choosing or clearing an example leaves the original stack untouched. **Options** shows the current settings and explains what they do.

### Preferences and templates

In **Settings**, enter a name and choose **Rename**. Open **How my bag works** for search and tab preferences, matching item details, Shift-click behavior and worn-bag sharing. Sharing lets other players open your worn bag and move its items. Check that choice before loading saved settings or applying player defaults.

Choose **Decorate my bag** for the front pocket. Exterior slot numbers are 1-based in this panel; 0 disables the display. Rotation
advances by 45 degrees. Depth ranges from -16 to 16 in steps of 1/16 of a texture
pixel; positive depth moves the icon outward. The renderer fits the selected
item model against the front pocket before applying that adjustment.

Open **Saved settings** to save, preview, load or delete a named personal template. Templates
include compatible upgrade settings, filters, memory and sort exclusions; they
do not duplicate items, fluid, energy, experience or captured entities. Names
such as `1` through `10` can be used for numbered presets. A template referenced
as `namespace:name` loads from an enabled data pack's
`data/namespace/backpack_settings/name.snbt`. Operator-only export creates a new
pack in the world's data-pack directory and refuses to replace an existing
export. Enable the exported pack and reload it before using its resource name.

## Upgrade catalog

The table groups related registered variants. Basic and advanced versions have
separate items and recipes. Most upgrade families admit one installed member;
tanks admit two, and stack modifiers admit three. Incompatible upgrades or
capacity reductions that would strand contents are rejected.

| Family | Registered variants | Behavior and controls |
| --- | --- | --- |
| Pickup | `pickup_upgrade`, `advanced_pickup_upgrade` | Route eligible collected items into the backpack; basic/advanced ghost filters |
| Filter | `filter_upgrade`, `advanced_filter_upgrade` | Control storage input, output or both with item filters |
| Magnet | `magnet_upgrade`, `advanced_magnet_upgrade` | Attract nearby eligible items and XP; separate item/XP toggles |
| Feeding | `feeding_upgrade`, `advanced_feeding_upgrade` | Consume suitable stored food; advanced hunger policy and hurt-state options |
| Compacting | `compacting_upgrade`, `advanced_compacting_upgrade` | Apply exact reversible packing recipes with bounded work; configurable shapes and work-in-menu setting |
| Void | `void_upgrade`, `advanced_void_upgrade` | Explicitly filtered storage overflow, representation overflow or always-void modes |
| Restock | `restock_upgrade`, `advanced_restock_upgrade` | Pull matching items from an interacted container or shortcut target |
| Deposit | `deposit_upgrade`, `advanced_deposit_upgrade` | Send matching backpack contents to an interacted container or shortcut target |
| Refill | `refill_upgrade`, `advanced_refill_upgrade` | Replenish selected items; advanced rows can target hands or specific hotbar slots |
| Tool selection | `tool_swapper_upgrade`, `advanced_tool_swapper_upgrade` | Select stored tools for block/entity interactions; advanced manual/automatic and weapon options |
| Smelting | `smelting_upgrade`, `auto_smelting_upgrade` | Furnace recipes, physical input/fuel/output and earned XP; automatic variant draws from storage |
| Smoking | `smoking_upgrade`, `auto_smoking_upgrade` | Smoking recipes with the corresponding physical slots and automatic variant |
| Blasting | `blasting_upgrade`, `auto_blasting_upgrade` | Blasting recipes with the corresponding physical slots and automatic variant |
| Crafting | `crafting_upgrade` | Persistent 3×3 inputs, real remainders, optional grid refill, result destination, a searchable picker for conflicting valid recipes and browser ingredient transfer |
| Stonecutting | `stonecutter_upgrade` | Persistent input, result destination/refill, per-player input-specific recent recipes and a searchable 9×5 result picker |
| Anvil | `anvil_upgrade` | Native naming, repair/enchantment rules and experience costs |
| Smithing | `smithing_upgrade` | Native template/base/addition slots and smithing result rules |
| Jukebox | `jukebox_upgrade`, `advanced_jukebox_upgrade` | Two/basic or twenty-four/advanced physical record slots by default; advanced size 1–256 with previous/next pages and columns 1–6; play/stop, previous/next, shuffle and repeat |
| Tank | `tank_upgrade` | A fluid compartment, four container-processing slots and external liquid access; reserves two storage columns |
| Battery | `battery_upgrade` | Stored energy, two container-processing slots and external power access; reserves two storage columns |
| Pump | `pump_upgrade`, `advanced_pump_upgrade` | Input/output direction and neighboring handlers; advanced adds hand containers, optional world transfer and fluid filters |
| XP pump | `xp_pump_upgrade` | Store/take experience using tank fluid, level targets and mending options |
| Inception | `inception_upgrade` | One level of nesting, guarded removal, child-first/outer-first order, separate inner-upgrade and outer-processing switches, aggregated item/fluid/energy access |
| Everlasting | `everlasting_upgrade` | Dropped-item lifetime and environmental protection, including recovery from below the world |
| Infinity | `infinity_upgrade`, `survival_infinity_upgrade` | Seeded slots intentionally supply copies; the creative variant requires game-master authority, and infinity excludes other installed upgrades |
| Alchemy | `alchemy_upgrade`, `advanced_alchemy_upgrade` | Four/eight conditional consumable rows; advanced target and effect-matching policies |
| Mob capture | `mob_catcher_upgrade`, `advanced_mob_catcher_upgrade` | Capture eligible mobs into real storage rectangles and release saved entities; advanced has a larger allowance |
| Stack increase | `stack_upgrade_starter_tier`, `stack_upgrade_tier_1` through `stack_upgrade_tier_4` | Multipliers 1.5×, 2×, 4×, 8× and 16× |
| Stack decrease | `stack_downgrade_tier_1` through `stack_downgrade_tier_3` | Multipliers 1/8, 1/16 and 1/32, with a minimum capacity of one |
| Creative stack | `stack_upgrade_omega_tier` | Very large bounded storage counts; no survival recipe |

### Filters and intentional deletion

Basic filters generally provide nine entries and advanced filters sixteen.
Refill uses six/twelve entries; alchemy uses four/eight. Automatic cooking uses
twelve filter entries split into eight input and four fuel choices. Advanced matching can
distinguish namespace, tags, damage and components where the upgrade exposes
those controls. Filter dimensions are configurable; automatic cooking keeps its
two categories separate when layouts or templates change.

For normal item filters, **Only these** with no examples rejects items and **Skip these** with no examples lets eligible items through. Automatic cooking accepts any fuel while its fuel list is empty.
Void upgrades are destructive by design. Their default empty allow list does
not match everything. Check the filter and deletion mode before enabling one.
Void can match explicit fluid choices or fluids contained by item ghosts, with
component matching and the same allow/block policy. Slot overflow, whole-storage
overflow and immediate deletion are distinct modes. Server policy can disable
immediate deletion. Manual-slot processing is separately opt-in.

Use **Where to refill** or **When to drink** to set one rule per chosen item. **Pick items to filter** limits the configured rows. **Saved spots** requires a matching reservation in your bag. The bag still needs a configured item and its own rule before it will refill a slot or use a potion.

### Tools and portable workstations

Basic tool selection is automatic. In the advanced upgrade, open **Switch tools** and pick **Automatic**, **Tools only** or **By hand**. You can also choose weapons and set item examples. **Tools only** leaves swords, food and empty hands alone when you aim at a block. **By hand** waits for the tool key (default **K**). The same key also works in the other modes. Automatic selection can switch from a held tool to a suitable weapon when aiming at an entity. A held sword stays in your hand.
Swaps return the previous stack to owned storage or fail without overwriting it.

Vanilla tool components supply ordinary harvesting behavior. Server data packs
can add item/tag rules for block and entity targets. The bundled manual utility
rules cover shearing, tilling and path flattening; selecting a tool does not
perform the interaction for the player. See [tool rules](CONFIGURATION.md#tool-rules).

Crafting, stonecutting, anvils and smithing use native recipe/result rules with
persistent input inventories. Result transfer defaults to backpack storage and
can be switched to player inventory. Crafting and stonecutting expose refill;
smithing does not auto-refill. Recipe pickers submit an exact recipe identity,
which the server rechecks against current ingredients, enabled features and
applicable unlock rules. Opening a child backpack from a workstation retains
the owning session rather than detaching its input stack.

### Resources and music

Tanks track droplets internally and display millibuckets (mB).
Default capacity is 4,000 mB per backpack row before stack modifiers. Batteries
start at 10,000 energy units per row. Per-row capacities, transfer rates and
the contribution of stack upgrades are server settings. Existing excess after
a configuration reduction remains extractable; new insertion cannot increase
it. Fabric's water-bottle unit is one third of a bucket, so its fractional
millibucket remainder is retained internally.

The **Advanced Pump** can use nearby tanks, held containers and world liquids. Set **Move liquid** to choose the direction. Turn **Include held bags** off to keep using buckets while leaving other held backpacks alone. This setting starts on for compatibility.

Click a blue box to choose water, lava, Liquid XP or a registered liquid. A filled container works as a sample too. An empty pump list accepts any liquid. **Skip these** excludes the chosen liquids and **Match tanks** follows what the bag already holds. Advanced choices compare liquid details, source mod, liquid groups and the wear of a held container. These rules apply to both transfer directions. The conduit and trash filters have their own empty-list behavior.

XP storage uses the mod's liquid-experience resource in a tank. The battery is
an energy store, not a generator; actual charge/discharge requires a compatible
item or source. API fixtures do not establish compatibility with every other
mod's machines. One XP point represents 20 mB. Magnet item/XP work uses separate
switches and configured active/idle cadence. Mending and automatic player XP
transfer have server-side budgets; a saved item setting cannot exceed them.

Playlist controls operate on physical record slots, including current
`JukeboxPlayable` registry components. Audio instances are scoped to their bag,
move with their carrier and are sent to eligible observers. Resizing the live
record inventory keeps an unchanged active track and valid queue/history;
removing the active disc stops it. Stored records, shuffle and repeat persist.
Runtime history and audio do not resume after a restart.

Cooking stores burn/cook progress, recipes used and earned XP. Use **Options → Collect cooking XP** to collect earned points even after an automatic upgrade has moved the output. Removing or
disabling an upgrade pauses work. Automatic variants independently pull input,
pull fuel and push output/remainders, with bounded retry delays. Cooking speed
and fuel efficiency come from the server file, not untrusted item settings.

## Native item and recipe browser

| Capability | Current implementation |
| --- | --- |
| Item catalog | Enabled registry items with cached localized names and tooltip text |
| Search | Case-insensitive words, `@namespace`, `#tooltip`, quoted phrases and `-exclusions`; terms combine with AND |
| Recipes and uses | Separate result and ingredient indexes built from server recipe displays |
| Layouts | Crafting, furnace-family, stonecutting and smithing layouts; generic ingredients for other available displays |
| Categories | Filter the selected item's recipes by recipe type |
| Navigation | Bounded back/forward history, item pages and recipe pages |
| Bookmarks | Item and recipe bookmarks in `config/fabricated-backpacks-browser.json`, up to 512 of each |
| Ghost selection | Choose a registered item for a supported upgrade's ghost slot without acquiring the item |
| Transfer | One set or the maximum complete sets, capped at 64, into the already-open compatible crafting, stonecutting, smithing or cooking workstation |
| Authority | Server rechecks recipe identity, catalog epoch, active menu, ownership, ingredients and applicable recipe unlocks |
| Reload | Recipe/tag/resource changes invalidate the relevant caches; Reload requests a fresh local view |
| Responsiveness | Incremental client indexing, cached queries and bounded catalog pages; measured timings are available in the title tooltip |

Opening the browser never grants an item. All enabled static recipes may be
viewed, including recipes absent from the player's recipe book. Servers using
limited crafting still require the appropriate unlock for transfer.

Transfers support the native crafting table, stonecutter, smithing table,
furnace, smoker and blast furnace, plus the corresponding backpack workstations
and all six cooking upgrade panels. They use actual inputs, player inventory
and the current backpack's permitted storage. Matching keeps component variants
separate and handles alternative ingredients without spending a later
ingredient's only choice. Previous inputs must fit back into owned storage or
the transfer leaves every slot unchanged. Unstackable ingredients reduce the
maximum set count.

Cooking transfer changes its input only: fuel and existing output remain in
place. No station is opened automatically. Anvil operations, campfire recipes
and unsupported custom station categories remain browsing-only.

The server catalog is bounded to 100,000 displays, 64 per page, with an encoded
entry-size bound. Dynamic recipes without a static display and entries outside
the bounds are reported as unshown. The browser does not invent a fixed output
for dynamic dyeing. Default registry stacks are the item list; it is not a
complete enumeration of every possible component or potion variant.

The title tooltip exposes indexing/search timings for the current run. Those
measurements are not comparative performance claims or a modpack benchmark.

## World loot and carriers

Eligible monster spawns can receive a backpack, with a default 1% chance and
weighted tier selection. Existing chest equipment and active raid participants
are excluded. The deferred spawn check runs once, including across save/load.
Difficulty can exclude low tiers; configuration controls the weights, colors,
health/effects, added armor/enchantments, music, loot tables and drops.

Carrier backpacks can contain deferred loot from configured vanilla or custom
tables. The saved seed is consumed once on materialization. Overflow remains
stored or is delivered to the opening player rather than silently discarded.
Conversion carries the backpack forward; carrier music stops on death. Drops
respect the mob-drops game rule, a player kill, the configured Looting formula
and the separate fake-player permission.

Nine supported builtin vanilla chest tables receive one additional weighted
backpack/upgrade roll when `chestLoot` is enabled. External or experimental data
packs replacing a table retain control of that table and do not receive the
extra pool. The exact tables and weights are in
[Configuration](CONFIGURATION.md#chest-loot).

## Administration and recovery

`/fb` and `/fabricatedbackpacks` are aliases requiring game-master/operator
permission. They list archived bags, create recovery copies, remove eligible
nonplayer archives and manage whole-backpack templates. Dynamic drafts can
assemble a template from explicit item and upgrade requests, reporting
unplaced items before any template is saved.

Ordinary settings templates copy preferences and ghosts only. **Administrator
whole-backpack templates and recovery commands intentionally create items**:
each delivery receives independent backpack identities, while the source
archive/template remains unchanged. They are recovery/authoring tools, not a
withdrawal from a live inventory. Use them with world backups and verify the
recipient/source before issuing copies.

Archives track bags encountered through supported access and loaded
carried/placed lifecycle paths. They are latest snapshots, not a complete
historical or unloaded-world backup. See the full
[command reference](CONFIGURATION.md#administrator-commands).

## Original visuals

All backpack cuboids, tier fittings, pixel textures, upgrade glyphs and the logo
are produced by the project's deterministic generator. Body and trim tint
separately. The native worn mesh uses the same source geometry as the placed
models and follows the player's body pose.

Placed backpacks animate the lid from 0 to 45 degrees over eight client ticks
in each direction, following the authoritative viewer state. Frame
interpolation also handles reversal while opening or closing. Item and worn
models remain closed. Targeted rendered acceptance, including motion reversal,
all four facings and body/trim changes without changing facing, is recorded in
[Verification](VERIFICATION.md).

Offline contact sheets and UV/face checks help catch resource mistakes. The
recorded client and visual checks cover selected lighting, armor overlap and UI
views; the two-client run checks synchronized shared access, appearance privacy
and audio tracking. These results do not cover every GUI scale, graphics setup
or observer combination. See [Asset pipeline](../tools/ASSET_PIPELINE.md).

## Compatibility boundary

Fabric and Quilt support Fabric Transfer API and Team Reborn Energy. Forge and NeoForge expose native resource interfaces. See [integration](INTEGRATION.md) for exact units, item contexts, sided connections and optional JEI support. The recipe browser and equipment slot are built into this mod. Saved bags from other mods, other accessory slots and protection plug-ins need individual integration work.

## Remaining work

See [verification](VERIFICATION.md) for this build's actual client and server results. A previous version's manual release checks apply only to that version.

- Broader visual coverage of exterior displays, worn fit and contents previews
  across GUI scales, graphics configurations, lighting and observer combinations.
- Additional ghost/memory drag targets and configurable internal shortcuts.
- Full-process tests for interrupted in-progress operations and broader
  dedicated-server, concurrent-user and failure-recovery combinations beyond
  the completed restart and two-client scenarios.
- Individually verified external integrations and modpack measurements.

The verification record is the authority for what has actually been exercised.
