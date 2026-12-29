# Fabricated Backpacks 1.0.1

Choose the row for your Minecraft version, then install **one** backpack JAR for your loader. Use the same file on both sides of a multiplayer game. All builds use Java 25. Back up your world before updating.

| Minecraft | Fabric 0.20.1 needs Fabric API | Quilt | NeoForge | Forge |
| --- | --- | --- | --- | --- |
| [26.4.1](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.0.1%2Bmc26.4.1) | 0.170.1+26.4.1 | 0.30.2 | 26.4.1.5-beta | 68.0.1 |
| [26.4](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.0.1%2Bmc26.4) | 0.169.4+26.4 | 0.30.2 | 26.4.0.34-beta | 67.0.8 |
| [26.3](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.0.1%2Bmc26.3) | 0.161.0+26.3 | 0.30.2 | 26.3.0.7-beta | 66.0.2 |

The Fabric file has no loader name in its filename. The other files contain `-quilt-`, `-neoforge-` or `-forge-`. Quilt includes the Fabric API modules it needs. Leave standalone Fabric API out of the Quilt instance. The sources, checksums and verification reports are for developers.

## What changed

- Start with **B** to open a bag. **Help** shows your current controls. The menus label each transfer direction, let you preview shared settings and show how to use saved spots.
- Pick an item for the front pocket, wear the bag over your armor or set it down. The buckles and flap move when the bag opens. The flap lifts less under an overhead connection.
- Connect a bag to the steam engine. The strands narrow at the sockets, the wheel and dial move together, and the lights show which way resources travel. Watch green for items, blue for liquids and gold for power.
- Choose liquids by name or example. Set pump rules for held bags, collect cooking XP and pause the engine without losing unfinished fuel.

[Gameplay gallery](GALLERY.md) · [First backpack](UI_REVISION.md) · [Machines](AUTOMATION.md)

## Build an older version

Each release tag contains its own Minecraft bindings, dependency pins and test fixtures. To build it alongside your current checkout, use a separate worktree. For example, from a clone with the release tags available, run

```powershell
git worktree add --detach ../backpacks-26.3 v1.0.1+mc26.3
Set-Location ../backpacks-26.3
python tools/verify_evidence.py loaders --clients
python distribution/bundle.py
```

For 26.4 use `v1.0.1+mc26.4`. Check the selected checkout's `gradle.properties` before building. The [build guide](BUILDING.md) covers development commands.
