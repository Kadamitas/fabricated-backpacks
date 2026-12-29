# Quilt for Minecraft 26.4.1

Install the **Quilt** backpack JAR by itself with Quilt Loader 0.30.2 on both client and server. It includes Team Reborn Energy and the Fabric API modules used by the mod. Keep the Fabric build and the standalone Fabric API 0.170.1 out of that instance.

Use Java 25 and Python 3.11 or newer. Run from the repository root.

```powershell
.\gradlew.bat jar gametestClasses configureClientLaunch
python ports/quilt/build.py
python ports/quilt/smoke.py
python ports/quilt/smoke.py --client
```

On Linux or macOS use `./gradlew`. The build writes `ports/quilt/build/libs/fabricated-backpacks-quilt-<version>.jar`. The server check rebuilds that JAR, loads it with the separate GameTest companion in a fresh directory under `ports/quilt/build/server-*`, and checks the XML results against the declared project tests. Each run keeps its console log, XML report and, on success, a summary with the tested JAR's SHA-256. The separate `--client` run opens an isolated world, checks the engine and conduit menus, and exercises the backpack help and transfer controls with a real client. It requires a graphical session.

## Packaging

The mod uses Quilt's Fabric-compatible entrypoint with a Quilt initializer that delegates to the shared gameplay code. Quilt Loader 0.30.2 advertises Fabric Loader 0.19.5 compatibility. Stock Fabric API 0.170.1 requires Fabric Loader 0.20.0 or newer.

The packager selects modules from the compiled API references and module dependencies. It includes the Indigo renderer, creative tab hooks and convention tags used through events or resources. Only the nested modules' loader metadata and description change. The packager checks each module's original classes and resources, keeps its Apache-2.0 license, and adds a modification notice. It preserves the original Energy 5.0.0 JAR and MIT license.

Dependencies come from the local Gradle cache when available. Missing inputs are fetched from their upstream repositories and checked against pinned SHA-256 digests. When updating Minecraft, Fabric API or Quilt Loader, review these pins, the loader requirements and the server test API together. Never install the test companion or its GameTest API in a player instance.

