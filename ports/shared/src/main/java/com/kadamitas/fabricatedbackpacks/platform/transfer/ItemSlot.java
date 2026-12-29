package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.item.ItemStack;

/** Adapts one physical slot, including menu cursors and hands, to nested rollback. */
abstract class ItemSlot extends SnapshotParticipant<ItemStack> implements SingleSlotStorage<ItemVariant> {
    abstract ItemStack read();
    abstract void write(ItemStack stack);
    int limit(ItemStack stack) { return stack.isEmpty() ? 64 : stack.getMaxStackSize(); }
    boolean mayInsert(ItemStack stack) { return true; }
    boolean mayExtract(ItemStack stack) { return true; }

    @Override public ItemVariant getResource() { return ItemVariant.of(read()); }
    @Override public boolean isResourceBlank() { return read().isEmpty(); }
    @Override public long getAmount() { return read().getCount(); }
    @Override public long getCapacity() { return limit(read()); }

    @Override public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        ItemStack current = read();
        if (maximum == 0 || !current.isEmpty() && !resource.matches(current)) return 0;
        ItemStack item = resource.toStack();
        if (!mayInsert(item)) return 0;
        int accepted = (int) Math.min(maximum, (long) limit(item) - current.getCount());
        if (accepted <= 0) return 0;
        updateSnapshots(transaction);
        item.setCount(current.getCount() + accepted);
        write(item);
        return accepted;
    }

    @Override public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        ItemStack current = read();
        if (maximum == 0 || !resource.matches(current) || !mayExtract(current)) return 0;
        int taken = (int) Math.min(maximum, current.getCount());
        updateSnapshots(transaction);
        write(current.copyWithCount(current.getCount() - taken));
        return taken;
    }

    @Override protected ItemStack createSnapshot() { return read().copy(); }
    @Override protected void readSnapshot(ItemStack previous) { write(previous); }
}
