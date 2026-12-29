package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.Container;

public final class ItemStorage {
    private ItemStorage() {}

    public static final ItemLookup<Storage<ItemVariant>> ITEM = new ItemLookup<>();
    public static final BlockLookup<Storage<ItemVariant>> SIDED = new BlockLookup<>(
            (level, pos, state, entity, side) -> entity instanceof Container container
                    ? ContainerStorage.of(container, side) : null);
}
