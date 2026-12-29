package com.kadamitas.fabricatedbackpacks.resource;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Exact source and destination mutations share one transaction; unsuccessful probes never escape. */
public final class ResourceTransfers {
    private ResourceTransfers() {}

    /** Empty containers and overflow must reach the designated output, never the input slot. */
    public static ContainerItemContext outputContext(SingleSlotStorage<ItemVariant> input,
                                                     SingleSlotStorage<ItemVariant> output) {
        return new ContainerItemContext() {
            @Override public SingleSlotStorage<ItemVariant> getMainSlot() { return input; }
            @Override public long insert(ItemVariant variant, long maximum, TransactionContext transaction) {
                return output.insert(variant, maximum, transaction);
            }
            @Override public long insertOverflow(ItemVariant variant, long maximum, TransactionContext transaction) {
                return output.insert(variant, maximum, transaction);
            }
            @Override public List<SingleSlotStorage<ItemVariant>> getAdditionalSlots() { return List.of(output); }
        };
    }

    @FunctionalInterface
    public interface Operation {
        long apply(long amount, TransactionContext transaction);
    }

    public static long move(Operation extract, Operation insert, long maximum,
                            BooleanSupplier current, TransactionContext parent) {
        if (maximum <= 0 || !current.getAsBoolean()) return 0;
        try (Transaction transaction = parent == null ? Transaction.openOuter() : parent.openNested()) {
            long available;
            try (Transaction probe = transaction.openNested()) { available = extract.apply(maximum, probe); }
            if (available <= 0 || available > maximum || !current.getAsBoolean()) return 0;
            long inserted = insert.apply(available, transaction);
            if (inserted <= 0 || inserted > available || !current.getAsBoolean()
                    || extract.apply(inserted, transaction) != inserted || !current.getAsBoolean()) return 0;
            transaction.commit();
            return inserted;
        }
    }
}
