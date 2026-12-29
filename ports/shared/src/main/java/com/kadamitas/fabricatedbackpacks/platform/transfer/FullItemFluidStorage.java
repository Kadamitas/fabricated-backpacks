package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.item.Item;

public final class FullItemFluidStorage implements SingleSlotStorage<FluidVariant> {
    private final ContainerItemContext context;
    private final ItemVariant original;
    private final ItemVariant remainder;
    private final FluidVariant fluid;
    private final long quantity;

    public FullItemFluidStorage(ContainerItemContext context, Item empty, FluidVariant fluid, long quantity) {
        this.context = context;
        original = context.getItemVariant();
        remainder = ItemVariant.of(empty);
        this.fluid = fluid;
        this.quantity = quantity;
    }

    @Override public boolean supportsInsertion() { return false; }
    @Override public boolean supportsExtraction() { return original.equals(context.getItemVariant()); }
    @Override public boolean isResourceBlank() { return !supportsExtraction(); }
    @Override public FluidVariant getResource() { return isResourceBlank() ? FluidVariant.blank() : fluid; }
    @Override public long getAmount() { return isResourceBlank() ? 0 : quantity; }
    @Override public long getCapacity() { return quantity; }

    @Override public long insert(FluidVariant value, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(value, maximum);
        return 0;
    }

    @Override public long extract(FluidVariant value, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(value, maximum);
        if (maximum < quantity || !fluid.equals(value) || !supportsExtraction()) return 0;
        return context.exchange(remainder, 1, transaction) == 1 ? quantity : 0;
    }
}
