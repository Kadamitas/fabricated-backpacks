package com.kadamitas.fabricatedbackpacks.gameplay;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Resolve data-driven burn time only when a machine needs to light a new item. */
public final class CookingFuels {
    private CookingFuels() {}

    public static boolean accepts(ItemStack stack) { return stack.has(DataComponents.COOKING_FUEL); }

    public static int burnDuration(ServerLevel level, ItemStack stack, Container inventory) {
        if (!accepts(stack)) return 0;
        var params = new LootParams.Builder(level);
        var keys = LootContextParamSets.EMPTY;
        if (inventory instanceof BlockEntity block) {
            params.withParameter(LootContextParams.BLOCK_STATE, block.getBlockState())
                    .withParameter(LootContextParams.BLOCK_ENTITY, block)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(block.getBlockPos()))
                    .withParameter(LootContextParams.CONTAINER, inventory);
            keys = LootContextParamSets.CONTAINER_PROCESS;
        }
        var context = new LootContext.Builder(params.create(keys)).create(Optional.empty());
        return ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
    }
}
