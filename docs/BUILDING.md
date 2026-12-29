# Building Fabricated Backpacks 1.1.0 for Minecraft 1.21.1

Use a JDK 21 installation, Python 3.11 or newer and the Gradle wrapper. Set `JAVA_HOME` to your JDK directory. Run commands from the repository root. On Linux and macOS use `./gradlew` in place of `.\gradlew.bat`.

## Build the loader you use

| Loader | Command in PowerShell | Output directory |
| --- | --- | --- |
| Fabric | `.\gradlew.bat remapJar` | `build/libs/` |
| Quilt | Run the Fabric command first, then `python ports/quilt/build.py` | `ports/quilt/build/libs/` |
| Forge | `.\gradlew.bat -p ports/forge jar` | `ports/forge/build/libs/` |
| NeoForge | `.\gradlew.bat -p ports/neoforge jar` | `ports/neoforge/build/libs/` |

Install only the matching production JAR and the dependencies in the [installation table](../README.md#installation). Fabric and Quilt use intermediary mappings and include Energy 4.1.0. Forge and NeoForge share native adapters in `ports/shared` with loader-specific overrides under each port.

## Package a visual release

Build all four loaders and the Fabric sources JAR with `.\gradlew.bat remapSourcesJar`. To verify the Quilt JAR on an isolated server, run `python ports/quilt/smoke.py` after the Fabric build. This checks the tier and the open and closed lid states of each placed backpack. See [Quilt server checks](../ports/quilt/README.md).

To collect all four builds with their model checks, release reports and checksums from this release worktree, run

```powershell
python distribution/model_release.py --existing --output ../../release
```

For a standalone checkout, use `--output release`. The script checks existing archives and visual resources. A passing package check does not certify installed clients, multiplayer or Cobblemon compatibility.

## Source and assets

Common/server code is under `src/main`, client code under `src/client`, unit
tests under `src/test`, and the separate server test mod under `src/gametest`.
Neither that test mod nor local evidence belongs in the production artifact.

Edit the model and texture generators to change the 1.21.1 assets. Check the generated outputs with

```powershell
python tools/generate_assets.py --check
python tools/test_assets.py --minecraft-jar '<exact Minecraft 1.21.1 client JAR>'
```

Loom's original downloaded client JAR is normally at
`<Gradle user home>/caches/fabric-loom/1.21.1/minecraft-client.jar`.
Review sheets are offline asset renders, not game screenshots.

## Optional Fabric compatibility checks

Run one Gradle invocation at a time. Start the verification epoch only after
source, build, tool and README/changelog edits are complete. Fresh checks must
run without cached task outputs.

```powershell
python tools/test_verify_evidence.py
python tools/test_verify_compatibility.py
python tools/verify_compatibility.py begin
.\gradlew.bat --no-daemon --console=plain --no-build-cache --rerun-tasks test runGameTest build
python tools/verify_compatibility.py check
```

To include the official Cobblemon 1.7.3 Fabric runtime, run

```powershell
python tools/verify_compatibility.py begin --with-cobblemon
.\gradlew.bat --no-daemon --console=plain --no-build-cache --rerun-tasks test runGameTest build -PwithCobblemon=true
python tools/verify_compatibility.py check --with-cobblemon
```

The flag adds the normal external mod at runtime and registers two additional
server tests against its real items. These tests are absent from the base run;
when registered they fail if Cobblemon is missing, rather than silently skip.
The build never includes Cobblemon in our distributable.
Loom strips nested libraries from development dependencies, so this flag also
adds the exact Kotlin runtime bundled by Cobblemon to the development classpath.
It also applies the Kotlin Gradle plugin so Loom remaps Cobblemon's Kotlin
metadata alongside its bytecode. This is a build tool, not a new dependency of
our Java mod. Normal installed clients use Cobblemon's own nested runtime.
If a local cache already contains a Cobblemon JAR remapped before this build
configuration, run once with `--refresh-dependencies` to rebuild that cache.

Inspect `build/test-results/test`, `build/gametest-results.xml` and
`build/verification/compatibility-runtime.json`. The runtime witness records
actual loaded versions and registry presence; it is not itself a passing test.
The strict checker also requires complete source-derived test discovery,
unchanged inputs, fresh successful reports and a clean remapped artifact.
`compatibility-start.json` and `compatibility.json` are separate from historical
26.2 evidence and have unit/server scope only.

## Installed-client acceptance

The 26.2 Fabric client GameTest API is unavailable on 1.21.1. Those source files
are explicitly excluded from this test mod. `runClientGameTest` fails clearly;
it does not execute an empty suite. The 26.2 multiplayer launcher likewise is
not a 1.21.1 acceptance harness.

An isolated installed-JAR client can be started when manual checks are intended:

```powershell
.\gradlew.bat runProductionClient --rerun -PwithCobblemon=true -PwithJei=true
```

This loads the remapped main artifact and optional real dependencies, not the
test mod. It uses `.codex-local/manual-client` and does not select a personal
world. `--rerun` forces the launch task itself; confirm a new Minecraft PID and
fresh log. A Gradle success alone is not evidence that Minecraft opened.

Create a new world through the game's menus. Check B while worn, the readable
backpack/JEI screens and ghost filters, rear/side worn models with armor and
crouching, Pokémon riding, aimed single-strand conduit mining, and exact item,
fluid and energy movement between backpacks. Then test saving/reopening and a
second real network client. Record observations only after they occur.

B remains the open-backpack key. V opens the built-in browser to avoid
Cobblemon's O key. All registered actions can be rebound in Controls; existing
saved choices are not overwritten.

## Verification scope

The checks above report the scope they actually exercised. The older `releaseBundle` workflow requires separate installed-client evidence. The 1.21.1 visual package uses `distribution/model_release.py` and leaves manual client acceptance unset.
