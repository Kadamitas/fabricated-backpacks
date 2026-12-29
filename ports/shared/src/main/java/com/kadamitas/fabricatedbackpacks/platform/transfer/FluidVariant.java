package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;

/** A flowing block and its source share one stored resource and conduit filter identity. */
public record FluidVariant(Fluid getFluid, DataComponentPatch getComponentsPatch) implements TransferVariant<Fluid> {
    private static final FluidVariant EMPTY = new FluidVariant(Fluids.EMPTY, DataComponentPatch.EMPTY);

    public static final Codec<FluidVariant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(FluidVariant::getFluid),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                    .forGetter(FluidVariant::getComponentsPatch)).apply(instance, FluidVariant::of));
    public static final StreamCodec<RegistryFriendlyByteBuf, FluidVariant> PACKET_CODEC = StreamCodec.composite(
            ByteBufCodecs.registry(Registries.FLUID), FluidVariant::getFluid,
            DataComponentPatch.STREAM_CODEC, FluidVariant::getComponentsPatch, FluidVariant::of);

    public static FluidVariant blank() { return EMPTY; }
    public static FluidVariant of(Fluid fluid) { return of(fluid, DataComponentPatch.EMPTY); }
    public static FluidVariant of(Fluid fluid, DataComponentPatch components) {
        Fluid source = fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
        return source == Fluids.EMPTY ? EMPTY : new FluidVariant(source, components);
    }

    @Override public boolean isBlank() { return getFluid == Fluids.EMPTY; }
    @Override public Fluid getObject() { return getFluid; }
    public DataComponentMap getComponentMap() { return getComponents(); }
    @Override public DataComponentMap getComponents() {
        return getComponentsPatch.isEmpty() ? DataComponentMap.EMPTY
                : PatchedDataComponentMap.fromPatch(DataComponentMap.EMPTY, getComponentsPatch);
    }
}
