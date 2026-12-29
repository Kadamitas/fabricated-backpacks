package com.kadamitas.fabricatedbackpacks.client.render;

import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import java.util.Arrays;

import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;

public final class BackpackRendering {
    private BackpackRendering() {}
    public static Block[] blocks() {
        return Arrays.stream(BackpackTier.values()).map(BackpackRegistry::block).toArray(Block[]::new);
    }
    public static BlockColor blockColor() {
        return (state, view, position, index) -> {
            if (index < 0 || index > 1) return -1;
            ItemStack stack = view != null && position != null && view.getBlockEntity(position) instanceof BackpackBlockEntity backpack
                    ? backpack.stack() : ItemStack.EMPTY;
            return BackpackVisualState.color(stack, index);
        };
    }
    public static ItemColor itemColor() {
        return (stack, index) -> index >= 0 && index <= 1 ? BackpackVisualState.color(stack, index) : -1;
    }
    public static <T extends LivingEntity, M extends EntityModel<T>> void addLayer(
            LivingEntityRenderer<T, M> renderer, Object reload) {
        renderer.addLayer(new BackpackRenderLayer<>(renderer, reload));
    }
}
