package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.world.level.material.Fluid;

import java.util.function.Function;

public final class EmptyItemFluidStorage implements SingleSlotStorage<FluidVariant> {
    private final ContainerItemContext context;
    private final ItemVariant original;
    private final Function<FluidVariant, ItemVariant> fill;
    private final long quantity;

    public EmptyItemFluidStorage(ContainerItemContext context, Function<ItemVariant, ItemVariant> filled,
                                 Fluid accepted, long quantity) {
        this(context, fluid -> fluid.getFluid() == accepted ? filled.apply(context.getItemVariant()) : ItemVariant.blank(), quantity);
    }

    EmptyItemFluidStorage(ContainerItemContext context, Function<FluidVariant, ItemVariant> fill, long quantity) {
        this.context = context;
        original = context.getItemVariant();
        this.fill = fill;
        this.quantity = quantity;
    }

    @Override public boolean supportsInsertion() { return original.equals(context.getItemVariant()); }
    @Override public boolean supportsExtraction() { return false; }
    @Override public boolean isResourceBlank() { return true; }
    @Override public FluidVariant getResource() { return FluidVariant.blank(); }
    @Override public long getAmount() { return 0; }
    @Override public long getCapacity() { return quantity; }

    @Override public long insert(FluidVariant value, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(value, maximum);
        if (maximum < quantity || !value.getComponentsPatch().isEmpty() || !supportsInsertion()) return 0;
        ItemVariant filled = fill.apply(value);
        return !filled.isBlank() && context.exchange(filled, 1, transaction) == 1 ? quantity : 0;
    }

    @Override public long extract(FluidVariant value, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(value, maximum);
        return 0;
    }
}
