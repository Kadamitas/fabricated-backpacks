# Building and testing

For the matching dependency versions and source tags for all four Minecraft releases, see [1.1.0 downloads and builds](RELEASES.md).

Use **Minecraft Java Edition 26.4.1**, a **JDK 25** and **Python 3.11+**. Run the commands from the repository root. On Linux and macOS replace `.\gradlew.bat` with `./gradlew`. The first run downloads dependencies. Each client test needs a graphical session. Keep test worlds separate from personal saves.

## Build all four loaders

For development, run the row for your loader. The `jar` tasks skip unit tests. Quilt uses the Fabric JAR, so you only need to build that once when packaging all four.

| Loader | Commands from the root | Runtime |
| --- | --- | --- |
| Fabric | `.\gradlew.bat jar` | Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1 |
| Quilt | `.\gradlew.bat jar` then `python ports/quilt/build.py` | Quilt Loader 0.30.2 with [the included API modules](../ports/quilt/README.md) |
| NeoForge | `.\gradlew.bat -p ports/neoforge jar` | NeoForge 26.4.1.5-beta |
| Forge | `.\gradlew.bat -p ports/forge jar` | Forge 68.0.1 |

The Fabric output is in `build/libs/`. Other outputs are in `ports/<loader>/build/libs/`. Sources JARs and test companions are for development. The checker compares game resources across the four builds and rejects test code, wrong versions and Fabric API references in the native builds.

## Package 1.1.0

Run `python distribution/model_release.py` to build and inspect the 1.1.0 JARs, verify model textures and geometry, and write reports and checksums. See [verification](VERIFICATION.md) for the scope of the release checks.

## Source layout

| Path | Purpose |
| --- | --- |
| `src/main/java`, `src/client/java` | Shared gameplay and client sources with Fabric entry points |
| `src/main/resources` | Production metadata, generated assets, recipes and tags |
| `ports/native.gradle`, `ports/shared/src` | Source preparation, common native adapters and cross-loader machine checks |
| `ports/forge/src`, `ports/neoforge/src` | Loader registration, events, networking, rendering and resource APIs |
| `ports/quilt` | Quilt packaging, pinned dependencies and isolated test launches |
| `src/test`, `src/gametest` | Unit cases, server and rendered-client scenarios |
| `tools` | Assets, verification, multiplayer, optional mod checks and data packs |

Edit the original sources. Gradle recreates its prepared port sources under each build directory.

## Assets

```powershell
python tools/generate_assets.py
python tools/generate_assets.py --check --review
python tools/test_assets.py --minecraft-jar '<path to the Minecraft 26.4.1 client JAR>'
```

Edit the [asset pipeline](../tools/ASSET_PIPELINE.md) inputs, including the language files in `tools/assets/`, then regenerate. The manifest tracks input and output hashes. The offline review sheets in `build/reports/asset-audit/` show production textures and geometry. Use the rendered game for final visual checks. The main verification commands find the matching client JAR in Loom's cache.

## Focused checks

For a change to the fittings, use `.\gradlew.bat runClientGameTest --rerun -PclientScenario=connections`. Substitute another scenario below to check a different feature.

| Scenario | What to look for |
| --- | --- |
| `new_player` | Help, transfer, settings, all upgrade layouts, pump controls and generated machine fixtures |
| `fixtures` | Only the generated native packs and their in-world checks |
| `full` then `restart` | Backpack, recipes, appearance, upgrades and machines, then reopen the same world in a separate JVM |
| `connections` | Running and stopped engines, transfer lights, rotated fittings and lid clearance with a pipe above |
| `motion` | Record the workbench as numbered `frame-*.png` images with three rendered frames per tick for 60 fps playback |
| `appearance` | Worn bags with armor, dye and crouching, then placed bags with lid reversal, pocket displays and breaking overlays |
| `automation` then `automation_restart` | Physical conduit placement, mining, engine controls, routing and reload |
| `automation_jei` | Add `-PwithJei=true` to exercise real JEI drag targets |

Fabric server tests use `.\gradlew.bat runGameTest`. Narrow a debugging run with `-PgameTestFilter="fabricated_backpacks_tests:*jukebox*"`. The full report needs every registered test. Client captures in `build/run/clientGameTest/screenshots/` are transient. The loader run saves each first-use sequence in `build/verification/new-player/<run-id>/`. Full and restart evidence lives under `.codex-local/client-evidence/`.

For Forge and NeoForge, run `.\gradlew.bat -p ports/forge runGameTestServer --rerun` and `.\gradlew.bat -p ports/forge runClient --rerun -PclientSmoke=true`, changing the directory for NeoForge. Add `-PwithJei=true` on NeoForge to load JEI. For Quilt prepare with `.\gradlew.bat jar gametestClasses configureClientLaunch`, then use `python ports/quilt/smoke.py` for the server or `python ports/quilt/smoke.py --client` for the client. See [machine test worlds](AUTOMATION.md#try-a-machine-network) to run the generated functions by hand.

### Optional JEI development and tests

JEI **32.5.0.18** is optional on Fabric and NeoForge. The default build keeps it out of the runtime JAR. The built-in recipe browser and pickers work independently.

```powershell
.\gradlew.bat runClient -PwithJei=true
.\gradlew.bat runClientGameTest --rerun -PclientScenario=automation_jei -PwithJei=true
```

For an optional Fabric integration JAR, use `.\gradlew.bat checkInteropMod "-PinteropMod=C:\path\to\mod.jar"` to check its declared game compatibility. Use the same property with `runProductionClient --rerun` to try a compatible file. Passing a metadata check alone tells you nothing about resource conservation or side behavior.

### Multiplayer

`python tools/multiplayer.py --scenario full` prepares and starts two clients with separate names and run directories. Use `--scenario automation` for just the machines or `--prepare-only` to check launch commands. The PowerShell wrapper `.\tools\run-multiplayer.ps1` accepts `-Scenario` and `-PrepareOnly`. A successful session needs matching host and guest receipts from the same TCP run.

## Packaging and release

For the automated four-loader checks, run `python tools/test_verify_evidence.py` then `python tools/verify_evidence.py loaders`. Add `--clients` to include the UI, restart, JEI and two-player checks. Keep source and build inputs unchanged until the run finishes. The checker compares resources across loaders, writes the JARs and `SHA256SUMS` under `build/loaders/<version>/` and records the results in `build/verification/loaders.json`.

For Fabric alone, `python tools/verify_evidence.py run` rebuilds and checks the assets, unit reports, server GameTests and JAR. The `machines` command includes those checks plus the machine client and a separate restart. Its optional flags are `--jei` and `--multiplayer`. These commands each start a new evidence record.

For the four-loader release, run `python tools/verify_evidence.py loaders --clients` followed by `python distribution/bundle.py`. This produces the four installable JARs, Fabric sources, per-loader reports and SHA-256 checksums in `release/<version>/`. Each report separates the shared Fabric gameplay suite from the loader's own server and client checks. This automated scope leaves manual acceptance unset.

## Additional installed-JAR check on Fabric

The optional manual workflow uses the same automated evidence. It can also start with `python tools/verify_evidence.py begin`, a fresh `.\gradlew.bat test runGameTest build --rerun-tasks`, the full client, the restart and full multiplayer. Preserve this record through manual acceptance.

Inspect the built JAR in a separate Minecraft instance with a newly created
world and no development test mod. Record the exact artifact hash, specific
observations and real screenshots in `build/verification/manual.json`.
That record is written only after the observed checks, never before them.

Its required fields are `passed` (true only after completion),
`artifact_sha256` (the main JAR's lowercase SHA-256), `observations` (a nonempty
list of specific observed behaviors) and `screenshots` (a nonempty list of
distinct project-relative PNG paths, for example
`.codex-local/manual-evidence/01-new-world.png`). Absolute paths and `..` are
rejected. Capture the actual game window after verification starts; do not use
an asset render or an earlier build's screenshot. Record any failed observation
as a failure and resolve it before setting `passed` to true.

Use the task-specific `--rerun` option for every manual launch and restart:

```powershell
.\gradlew.bat runProductionClient --rerun
```

Without this option, Gradle can mark `runProductionClient` as `UP-TO-DATE` and
finish without starting a JVM. `--rerun` forces the launch task to execute
without forcing its build dependencies to rerun. The global `--rerun-tasks`
option would repeat the build as well. Confirm a new Minecraft process/PID and fresh startup
log for the intended JAR. A successful Gradle exit alone is not a launch check.

The task opens an isolated instance under `.codex-local/manual-client`.
It loads the built main JAR and the declared
Fabric API JAR using Loom's
[production client task](https://docs.fabricmc.net/develop/loom/production-run-tasks).
It does not include this project's test mod or substitute compiled source
directories for the distributable. Create a fresh world there through the
normal game menus, exercise the features and exit the game normally.

Collect the release artifacts after the recorded checks pass:

```powershell
.\gradlew.bat releaseBundle
```

This task writes main/sources JARs and SHA-256 files under
`release/1.1.0+mc26.4.1`. It runs `verifyReleaseEvidence`, which requires fresh,
nonempty passing unit/server reports, unchanged source inputs, separate-JVM
restart evidence, both multiplayer process results and the installed-JAR
observations. It does not run those client checks for you. Failed, skipped,
missing or stale evidence blocks the bundle.

Inspect the final JAR contents, metadata and hash. Only production code,
production resources and declared bundled dependencies belong in it. Test
fixtures, local evidence, private planning files and development caches must
remain outside the distributable.

Publishing is a separate step. A local artifact, successful upload request or
pending moderation state is not confirmation that a release is publicly
available.
