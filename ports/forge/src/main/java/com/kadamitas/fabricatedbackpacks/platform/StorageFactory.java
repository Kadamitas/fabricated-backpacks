package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidType;

public final class StorageFactory {
    static final FluidType EXPERIENCE_TYPE =
            new FluidType(FluidType.Properties.create().descriptionId("fluid.fabricated_backpacks.experience"));

    private StorageFactory() {}

    public static ExperienceFluid experience() {
        return new ExperienceFluid() {
            @Override public FluidType getFluidType() { return EXPERIENCE_TYPE; }
        };
    }

    public static SteamEngineBlockEntity engine(BlockPos pos, BlockState state) {
        return new SteamEngineBlockEntity(pos, state) {
            // BaseContainerBlockEntity returns its unsided default before the attached item provider.
            @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                if (capability != ForgeCapabilities.ITEM_HANDLER) return super.getCapability(capability, side);
                var providers = getCapabilities();
                return isRemoved() || providers == null ? LazyOptional.empty() : providers.getCapability(capability, side);
            }
        };
    }
}
