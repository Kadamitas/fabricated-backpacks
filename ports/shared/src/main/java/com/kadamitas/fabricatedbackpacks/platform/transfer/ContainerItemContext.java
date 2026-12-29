package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public interface ContainerItemContext {
    SingleSlotStorage<ItemVariant> getMainSlot();
    default ItemVariant getItemVariant() { return getMainSlot().getResource(); }
    default List<SingleSlotStorage<ItemVariant>> getAdditionalSlots() { return List.of(); }

    default <A> A find(ItemLookup<A> lookup) {
        return lookup.find(getItemVariant().toStack((int) getMainSlot().getAmount()), this);
    }

    default long insertOverflow(ItemVariant variant, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(variant, maximum);
        long inserted = 0;
        for (var slot : getAdditionalSlots()) {
            if (inserted == maximum) break;
            inserted += slot.insert(variant, maximum - inserted, transaction);
        }
        return inserted;
    }

    default long insert(ItemVariant variant, long maximum, TransactionContext transaction) {
        long inserted = getMainSlot().insert(variant, maximum, transaction);
        return inserted == maximum ? inserted : inserted + insertOverflow(variant, maximum - inserted, transaction);
    }

    /** Exchange the original item and its remainder atomically, even for a separate output slot. */
    default long exchange(ItemVariant replacement, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(replacement, maximum);
        ItemVariant original = getItemVariant();
        if (maximum == 0 || original.isBlank()) return 0;
        try (Transaction nested = transaction.openNested()) {
            long taken = getMainSlot().extract(original, maximum, nested);
            if (taken == 0 || insert(replacement, taken, nested) != taken) return 0;
            nested.commit();
            return taken;
        }
    }

    static ContainerItemContext ofSingleSlot(SingleSlotStorage<ItemVariant> slot) { return () -> slot; }

    /** A virtual exchange permits capability probes without consuming the inspected item. */
    static ContainerItemContext withConstant(ItemStack stack) {
        ItemStack fixed = stack.copy();
        return ofSingleSlot(new SingleSlotStorage<>() {
            @Override public boolean isResourceBlank() { return fixed.isEmpty(); }
            @Override public ItemVariant getResource() { return ItemVariant.of(fixed); }
            @Override public long getAmount() { return fixed.getCount(); }
            @Override public long getCapacity() { return fixed.getCount(); }
            @Override public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maximum);
                return Math.min(maximum, getAmount());
            }
            @Override public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maximum);
                return resource.matches(fixed) ? Math.min(maximum, getAmount()) : 0;
            }
        });
    }

    static ContainerItemContext ofPlayerHand(Player player, InteractionHand hand) {
        return playerContext(player, new ItemSlot() {
            @Override ItemStack read() { return player.getItemInHand(hand); }
            @Override void write(ItemStack stack) { player.setItemInHand(hand, stack); }
        });
    }

    static ContainerItemContext ofPlayerCursor(Player player, AbstractContainerMenu menu) {
        return playerContext(player, new ItemSlot() {
            @Override ItemStack read() { return menu.getCarried(); }
            @Override void write(ItemStack stack) { menu.setCarried(stack); }
        });
    }

    private static ContainerItemContext playerContext(Player player, ItemSlot main) {
        return new ContainerItemContext() {
            @Override public SingleSlotStorage<ItemVariant> getMainSlot() { return main; }
            @Override public List<SingleSlotStorage<ItemVariant>> getAdditionalSlots() {
                var inventory = ContainerStorage.of(player.getInventory(), null);
                return inventory.getSlots().subList(0, Inventory.INVENTORY_SIZE);
            }
        };
    }
}
