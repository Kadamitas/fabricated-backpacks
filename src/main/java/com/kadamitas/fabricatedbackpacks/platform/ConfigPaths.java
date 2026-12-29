package com.kadamitas.fabricatedbackpacks.platform;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class ConfigPaths {
    private ConfigPaths() { }

    public static Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
}
