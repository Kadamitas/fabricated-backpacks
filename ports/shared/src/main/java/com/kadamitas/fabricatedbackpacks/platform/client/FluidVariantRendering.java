package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.platform.transfer.FluidVariant;
import com.kadamitas.fabricatedbackpacks.platform.transfer.FluidVariantAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class FluidVariantRendering {
    private FluidVariantRendering() {}

    @SuppressWarnings("deprecation")
    public static int getColor(FluidVariant fluid) {
        var state = fluid.getFluid().defaultFluidState();
        var tint = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state).tintSource();
        return tint == null ? -1 : tint.color(state.createLegacyBlock());
    }

    public static List<Component> getTooltip(FluidVariant fluid) {
        return List.of(FluidVariantAttributes.getName(fluid));
    }
}
