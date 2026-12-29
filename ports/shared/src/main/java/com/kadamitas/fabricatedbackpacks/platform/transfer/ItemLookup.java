package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiFunction;

public final class ItemLookup<A> {
    private final Map<Item, BiFunction<ItemStack, ContainerItemContext, A>> local = new IdentityHashMap<>();
    private BiFunction<ItemStack, ContainerItemContext, A> fallback;

    public void registerForItems(BiFunction<ItemStack, ContainerItemContext, A> factory, Item... items) {
        for (Item item : items) local.put(item, factory);
    }

    public void setFallback(BiFunction<ItemStack, ContainerItemContext, A> provider) { fallback = provider; }

    public A local(ItemStack stack, ContainerItemContext context) {
        var factory = local.get(stack.getItem());
        return factory == null ? null : factory.apply(stack, context);
    }

    public A find(ItemStack stack, ContainerItemContext context) {
        if (stack.isEmpty()) return null;
        var factory = local.getOrDefault(stack.getItem(), fallback);
        return factory == null ? null : factory.apply(stack, context);
    }
}
