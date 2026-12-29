package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.platform.StorageFactory;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** A source identity for stored experience. This fluid never flows in the world. */
public class ExperienceFluid extends EmptyFluid {
    public static final int TINT = 0xff87d64a;
    public static final Fluid INSTANCE = StorageFactory.experience();

    public ExperienceFluid() { super(Fluid.Properties.of()); }
    public static void register() {
        Registry.register(BuiltInRegistries.FLUID, BackpackRegistry.id("experience"), INSTANCE);
    }

    @Override protected boolean isEmpty() { return false; }
    @Override public boolean isSource(FluidState state) { return true; }
}
