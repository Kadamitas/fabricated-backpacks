# Fabricated Backpacks 1.1.0

Install **one backpack JAR** for your Minecraft version and loader. Use the same file on the client and server. Back up your worlds before updating.

| Minecraft | Java | Fabric Loader | Fabric API | Quilt Loader | NeoForge | Forge |
| --- | --- | --- | --- | --- | --- | --- |
| [26.4.1](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.1.0%2Bmc26.4.1) | 25 | 0.20.1 | 0.170.1+26.4.1 | 0.30.2 | 26.4.1.5-beta | 68.0.1 |
| [26.4](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.1.0%2Bmc26.4) | 25 | 0.20.1 | 0.169.4+26.4 | 0.30.2 | 26.4.0.34-beta | 67.0.8 |
| [26.3](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.1.0%2Bmc26.3) | 25 | 0.20.1 | 0.161.0+26.3 | 0.30.2 | 26.3.0.7-beta | 66.0.2 |
| [1.21.1](https://github.com/Kadamitas/fabricated-backpacks/releases/tag/v1.1.0%2Bmc1.21.1) | 21 | 0.19.3 | 0.116.15+1.21.1 | 0.30.2 | 21.1.269 | 52.1.22 |

**Fabric** uses the JAR without a loader name and requires Fabric API. **Quilt 1.21.1** also requires Fabric API. The three Quilt 26.x builds include their API modules, so leave standalone Fabric API out of those instances. **Forge** and **NeoForge** each have a dedicated build.

## What changed

- Rework all six tiers with stitched pockets, paired buckles, reinforced corners and a rolled blanket. The blanket and handle lift with the lid. Your colors and pocket item stay on the bag.
- See backpacks on eligible monsters. New spawns have a 1% chance by default. Set `carriers.enabled` to `false` to stop new assignments, or adjust `carriers.spawnChance` in `config/fabricated_backpacks.json`. Existing carriers keep their bags.
- Keep tier weights, loot tables, armor checks and drop settings. Only monster types listed in the configured color or loot maps can receive a backpack.
- Update the launcher icon and [gameplay gallery](GALLERY.md).

## Build a specific version

Each release tag contains its Minecraft bindings, dependency versions and resource generator. Check out the matching tag in a separate directory and use its [build guide](BUILDING.md). For example, to build the 26.3 release in PowerShell, run

```powershell
git worktree add --detach ../backpacks-26.3 v1.1.0+mc26.3
Set-Location ../backpacks-26.3
python distribution/model_release.py
```

The model report records the loader, game version, model and texture integrity, and the SHA-256 hash of the packaged JAR. The 1.0.1 gameplay verification reports remain on their original releases.
