package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Construction shared by placed engines, deserialization and fluid registration. */
public final class StorageFactory {
    private StorageFactory() {}

    public static ExperienceFluid experience() { return new ExperienceFluid(); }

    public static SteamEngineBlockEntity engine(BlockPos pos, BlockState state) {
        return new SteamEngineBlockEntity(pos, state);
    }
}
