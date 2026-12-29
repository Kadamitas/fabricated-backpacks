package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.platform.transfer.FluidVariant;
import com.kadamitas.fabricatedbackpacks.platform.transfer.FluidVariantAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import java.util.List;

public final class FluidVariantRendering {
    private FluidVariantRendering() {}

    public static TextureAtlasSprite getSprite(FluidVariant fluid) {
        var texture = IClientFluidTypeExtensions.of(fluid.getFluid()).getStillTexture();
        return texture == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
    }

    public static int getColor(FluidVariant fluid) {
        return IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor();
    }

    public static List<Component> getTooltip(FluidVariant fluid) {
        return List.of(FluidVariantAttributes.getName(fluid));
    }
}
