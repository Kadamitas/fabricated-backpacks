package com.kadamitas.fabricatedbackpacks.quilt;

import com.kadamitas.fabricatedbackpacks.FabricatedBackpacks;
import com.kadamitas.fabricatedbackpacks.platform.FabricStartup;
import org.quiltmc.loader.api.QuiltLoader;

/** Quilt calls this through its Fabric-compatible main entrypoint. */
public final class QuiltBackpacks {
    private QuiltBackpacks() {}

    public static void initialize() {
        System.getLogger(FabricatedBackpacks.MOD_ID).log(System.Logger.Level.INFO,
                "Loading Fabricated Backpacks on Quilt for Minecraft " + QuiltLoader.getRawGameVersion());
        new FabricStartup().onInitialize();
    }
}

