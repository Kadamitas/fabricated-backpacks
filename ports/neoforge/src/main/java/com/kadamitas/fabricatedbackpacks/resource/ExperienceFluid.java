package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.core.Registry;
import net.neoforged.neoforge.fluids.FluidType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class ExperienceFluid extends EmptyFluid {
    public static final Fluid EXPERIENCE = Registry.register(BuiltInRegistries.FLUID,
            BackpackRegistry.id("experience"), new ExperienceFluid());
    public static void register() { }
    @Override public FluidType getFluidType() { return com.kadamitas.fabricatedbackpacks.platform.NeoForgeStartup.EXPERIENCE_TYPE; }
    @Override protected boolean isEmpty() { return false; }
    @Override public boolean isSource(FluidState state) { return true; }
}
