package com.kadamitas.fabricatedbackpacks.platform;

import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;

public final class ConfigPaths {
    private ConfigPaths() { }

    public static Path configDir() { return FMLPaths.CONFIGDIR.get(); }
}
