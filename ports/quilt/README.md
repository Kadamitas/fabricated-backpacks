# Quilt for Minecraft 1.21.1

Install Quilt Loader 0.30.2, Fabric API 0.116.15+1.21.1 and the **Quilt** backpack JAR on both client and server. The JAR includes Team Reborn Energy 4.1.0. Do not install the Fabric backpack JAR alongside it.

For this Minecraft version, Quilt supports the loader API and intermediary mappings used by the original Fabric build. The packager keeps the remapped entrypoints, resource files, mixins and nested Energy dependency unchanged. It adds the Quilt Loader requirement to `fabric.mod.json` and verifies the remaining contents against the Fabric archive.

## Build and verify

Use Python 3.11 or newer and set `JAVA_HOME` to a JDK 21 installation. From the repository root, run

```powershell
.\gradlew.bat remapJar
python ports/quilt/smoke.py
```

On Linux or macOS, use `./gradlew remapJar`. To package without launching a server, replace the second command with `python ports/quilt/build.py`.

The smoke check packages the JAR into `ports/quilt/build/libs/` and installs it in a fresh headless 1.21.1 Quilt server under `ports/quilt/build/server-*/`. The isolated GameTest companion places all six tiers, checks the stored item, opens and closes the lid, and checks the block state at each step. It stays out of the release JAR. The server logs and test XML remain in the temporary server directory. The successful run writes the artifact checksum and tested tiers to `ports/quilt/build/verification.json`.

The server check covers registration and lid state transitions. Rendering and additional mods such as Cobblemon require separate checks.
