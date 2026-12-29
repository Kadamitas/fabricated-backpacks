# Changelog

## 1.1.0+mc26.4.1

- Rework all six tiers with stitched pockets, paired buckles, reinforced corners and a rolled blanket. The blanket and handle lift with the lid. Your colors and pocket item stay on the bag.
- See backpacks on eligible monsters. New spawns have a 1% chance by default. Set `carriers.enabled` to `false` to stop new assignments, or adjust `carriers.spawnChance` in `config/fabricated_backpacks.json`. Existing carriers keep their bags.
- Keep tier weights, loot tables, armor checks and drop settings. Only monster types listed in the configured color or loot maps can receive a backpack.
- Update the launcher icon and [gameplay gallery](docs/GALLERY.md).

## 1.0.1+mc26.4.1

For Fabric, Quilt, NeoForge and Forge. Back up existing worlds before updating.

[Watch the backpacks and machines in action](docs/GALLERY.md).

- Target Minecraft Java Edition 26.4.1 and Java 25. Keep common gameplay in the root project and native loader bindings in `ports/`.
- Replace the icon-only opening flow with named actions, illustrated help, visible transfer choices, upgrade options and explicit storage editing modes. Keep shortcuts, the recipe browser, JEI integration where available and the original saved components.
- Add searchable group and liquid choices, direct liquid examples, pump controls for held bags, per-item refill and potion rules, and cooking XP collection. Match actual liquids in tanks, held items and the world.
- Show sharing changes before applying saved settings. Keep battery output choices separate from stored energy. Line up tank input and output slots and label the direction of each transfer.
- Show what a steam engine needs, label all four slots and keep unfinished fuel when paused. Explain each conduit direction and show what an empty filter will do.
- Taper each connected strand into the bag or machine. Moving bands on the end sections show the direction of successful transfers. The wrench still targets the original plates and tubes.
- Animate the engine dial, glowing grate and exhaust with the crank. Backpack buckles lift as the flap opens, overhead connections leave room for a shorter lift, and worn bags sway with each step.
- Apply Void filters when machines insert items directly into a backpack slot.
- Bound conduit invalidation by chunk, avoid waiting on unloaded neighbors, validate retained transfer endpoints, preserve small fluid quantities and reuse upgrade layouts and filter snapshots.
- Consolidate repeated unit and asset checks. Rebuild asset, verification, multiplayer and optional test-world tooling. Add loader-specific server and client checks and a single command to collect four test JARs with hashes.

## 1.0.0+mc26.3

The first stable 26.3 release included Fabric, Quilt, NeoForge and Forge builds.

## 0.5.2-alpha+mc26.2

Patch alpha for Minecraft 26.2. Back up worlds before testing it.

- Keep every rebindable gameplay action inactive while a menu is open. This
  includes keyboard and mouse bindings, the recipe browser and all five upgrade
  shortcuts; workstation menus retain an explicit Recipe browser button.
- Render full exact item counts in storage slots and backpack previews instead
  of abbreviating large values.
- Add contextual help to every settings control and icon-only upgrade control.
  Help appears only while Shift is held and includes complete fluid-filter
  descriptions even when their visible row labels are clipped.
- Restrict compacting to exact reversible recipes with no crafting remainders.
  Legacy unsafe settings can no longer turn ingots into lossy outputs such as
  trapdoors or turn sand into sandstone.
- Double jukebox libraries to two slots in the basic upgrade and twenty-four in
  the advanced upgrade. Add paired previous/next pages for saved or configured
  libraries up to 256 slots, including tested 200-record playback and persistence.
- Migrate the historical format-1 advanced-jukebox default from 12 to 24 while
  preserving custom sizes; format 2 keeps a deliberate 12-slot choice stable.
- Clarify the direct Netherite progression in backpack help and the recipe
  browser: Diamond Backpack + vanilla Netherite Upgrade Smithing Template +
  Netherite Ingot, with the backpack's complete component state preserved.
- Add focused client scenarios for menu-safe bindings and a 200-disc library,
  plus a selectable server GameTest filter for targeted development runs.

## 0.5.1-alpha+mc26.2

Experimental alpha for Minecraft 26.2. Back up worlds before testing it. This
coordinate separates the current changes from the immutable published
`0.5.0-alpha` artifact. Fresh full-client, separate-JVM restart, multiplayer and
manual installed-JAR evidence remains required for the exact rebuilt artifact
before the full-release verification gate can pass.

- Skip unsupported solid neighbors while selecting conduit destinations, within
  the shared lookup budget, so grounded pipes retain their transfer cadence.
  Keep dynamic handlers discoverable on unchanged machine blocks.

- Add native item, fluid and energy conduit lanes in a shared bundle, with
  directional endpoint controls, redstone gates, per-endpoint transfer limits,
  loaded-network routing and atomic resource transfers.
- Add nine ghost-filter positions per item/fluid interface, with Off, Allow
  and Block modes. Search registered items and fluids by name, ID or namespace;
  right-click a ghost to clear it without consuming an item or fluid container.
- Support optional JEI 26.2 ingredient dragging into conduit filters, including
  native fluid ingredients and filled fluid containers. JEI is not required or bundled.
- Apply both endpoint filters to live and retained transfer handlers, including
  rollback when a filter changes during a transaction. Keep item components and
  exact fluid droplets intact when routing between upgraded backpacks.
- Open conduit settings only from physical interface plates. A wrench cycles
  external tube connections, restores disabled stubs and reconnects internal
  links; the bundle center does not open a menu. Normal mining removes only the
  aimed conduit, including by hand, while preserving the other strands.
- Add a steam engine that consumes furnace fuel and water, exposes standard
  sided APIs, retains unfinished fuel while paused, and preserves its contents
  in one stateful drop. Its original model has an animated flywheel and piston.
- Configure the engine's six faces with the wrench, with independent item,
  water and energy permissions that persist through pickup and world reload.
- Add real-client, restart and multiplayer acceptance scenarios for engine
  controls and resources, shared conduit placement and actual network transfers.
- Avoid synchronous chunk lookups while saved conduit bundles are loading;
  pending chunks and missing machine registrations cannot create resource ports.
- Compact leather and amber backpack frames, gray inventory cells, physical
  upgrade slots on the left, and item-icon tabs on the right. Main-screen
  controls use icons with complete hover help and accessible labels.
- Storage rows adapt to the viewport; narrow windows reflow upgrade panels
  into fewer columns with paging. Search expands from its icon or Ctrl+F.
- Match the reference body proportions and attached upgrade panels, join the
  Inventory bar to the storage frame, and slim resource gauges to 16 pixels.
  Remove dark heading shadows and separate sorting from sort-order selection.
- Give automatic cooking its four reference-style filter controls: allow/block,
  item/mod/tag identity, durability and components. Colored state icons and hover
  help follow the actual saved settings; additional controls remain on a second page.
- Expose carried backpack contents through Fabric's item storage API, alongside
  existing item-context fluid and energy access, with an explicit context for
  the native equipment slot.
- Push stored energy from placed batteries into compatible neighboring receivers,
  with a saved output switch, sided connection checks and a shared transfer budget.
- Fuller original worn models with two side pouches, deeper front pockets,
  torso-to-hip coverage, armor clearance, and matching placed interaction shapes.
- Preserve drag ownership across layout changes, reserve the native click
  packet's changed-slot budget, synchronize selected tabs before their contents,
  and expose retained upgrade inventories installed after a menu opens.

The historical [UI revision record](docs/UI_REVISION.md) and
[automation verification record](docs/AUTOMATION_VERIFICATION.md) retain the
hashes and test status of their recorded artifacts; they do not attest to this
new coordinate.

## 0.5.0-alpha

Initial development build for Minecraft 26.2 on Fabric. This entry describes
implemented work, not a certification that all acceptance checks have passed.
See [Verification](docs/VERIFICATION.md) and
[Features and current limits](docs/FEATURES.md).

### Added

- Six backpack tiers with persistent item components, tier-preserving crafting
  and smithing, filtered storage pages, memory-first sorting, bulk transfers,
  memory cells and sort exclusions.
- Original generated cuboid models, tier fittings, independently tinted body
  and trim, upgrade icons, material atlases and branding.
- A native equipment slot with a worn backpack model alongside chest armor.
- Selected-item displays on placed and worn backpacks, independent body/trim
  dyeing, cauldron washing, animated placed flaps and native gold-backpack
  piglin safety. Remote appearance packets exclude private inventory contents.
- Shift contents previews with preserved enhanced counts, per-player defaults,
  personal settings templates and operator-controlled settings-pack export.
- The functional upgrade catalog, including collection/filtering, item
  transfers, cooking, crafting/stonecutting/anvil/smithing workstations,
  resources, stacking, protection, alchemy and mob capture.
- Standard and advanced jukeboxes with one and twelve physical record slots,
  playback controls, shuffle and repeat.
- Fabric item/fluid adapters and Team Reborn Energy battery access.
- A native item/recipe/uses browser with literal search, categories, history,
  persistent bookmarks, ingredient layouts and ghost-filter selection.
- Server-checked transfer of one or the maximum complete recipe sets into
  compatible open portable and vanilla workstations, including correlated
  responses, component preservation and stale-menu rejection.
- Deterministic asset generation, model/UV/resource audits, unit tests and
  separate server/client acceptance test infrastructure, including separate-JVM
  world restart and two-client multiplayer scenarios.
- Validated server configuration, configurable inventory/filter/record layouts,
  tool-selection data packs, chest loot, world carriers, recovery archives and
  operator commands.

### Alpha boundaries

External equipment and recipe-viewer adapters are not included. The native
equipment slot and recipe browser provide their own supported features.
Save compatibility, multiplayer coverage, performance and publication status
must be assessed from the verification record for the exact artifact.
