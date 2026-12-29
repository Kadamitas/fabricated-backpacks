# Automated release verification

Stable releases use the automated checks described in the [build guide](BUILDING.md). Run the suite in a clean checkout of the Minecraft version being released. Finish the checks before changing build inputs.

The release task validates the four JARs against the same verification run. The full Fabric gameplay suite covers the first backpack, saved-world restart, JEI, and a real two-player session. Quilt runs the server suite and its own installed-JAR client. Forge and NeoForge run their native server scenarios and machine clients. NeoForge also loads JEI. The release reports name the loader for each check.

The automated scope leaves the manual field empty. Silent audio runs check game events and active sound channels. They cannot establish what a player hears. Use the additional installed-JAR check when direct observation is needed.

Run `python distribution/bundle.py` after `python tools/verify_evidence.py loaders --clients`. The output includes a checksum and a release report for each installable file. The CurseForge workflow validates that the tag, game, loader and checksum match the tested JAR before upload.
