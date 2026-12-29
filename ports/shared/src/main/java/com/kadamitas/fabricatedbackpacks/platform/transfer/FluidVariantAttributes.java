package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

public final class FluidVariantAttributes {
    private FluidVariantAttributes() {}

    public static Component getName(FluidVariant fluid) {
        var custom = fluid.get(DataComponents.CUSTOM_NAME);
        if (custom != null) return custom;
        var id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        String key = id.toLanguageKey("fluid");
        String fallback = id.getNamespace().equals("minecraft")
                ? Component.translatable(id.toLanguageKey("block")).getString() : id.toString();
        return Component.translatableWithFallback(key, fallback);
    }
}
