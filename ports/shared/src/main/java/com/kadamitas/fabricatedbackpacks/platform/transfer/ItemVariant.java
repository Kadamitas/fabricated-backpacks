package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Resource identity excludes the count, which always travels as a separate amount. */
public record ItemVariant(Item getItem, DataComponentPatch getComponentsPatch) implements TransferVariant<Item> {
    private static final ItemVariant EMPTY = new ItemVariant(Items.AIR, DataComponentPatch.EMPTY);
    public static ItemVariant blank() { return EMPTY; }
    public static ItemVariant of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new ItemVariant(stack.getItem(), stack.getComponentsPatch());
    }
    public static ItemVariant of(ItemLike item) { return of(item, DataComponentPatch.EMPTY); }
    public static ItemVariant of(ItemLike item, DataComponentPatch components) {
        return item.asItem() == Items.AIR ? EMPTY : new ItemVariant(item.asItem(), components);
    }

    @Override public boolean isBlank() { return getItem == Items.AIR; }
    @Override public Item getObject() { return getItem; }
    @Override public DataComponentMap getComponents() {
        return getComponentsPatch.isEmpty() ? getItem.components()
                : PatchedDataComponentMap.fromPatch(getItem.components(), getComponentsPatch).toImmutableMap();
    }
    public boolean matches(ItemStack stack) {
        return stack.getItem() == getItem && stack.getComponentsPatch().equals(getComponentsPatch);
    }
    public ItemStack toStack() { return toStack(1); }
    public ItemStack toStack(int count) {
        return isBlank() || count <= 0 ? ItemStack.EMPTY
                : new ItemStack(getItem.builtInRegistryHolder(), count, getComponentsPatch);
    }
}
