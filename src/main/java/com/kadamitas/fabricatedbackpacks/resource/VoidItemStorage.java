package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeEngine;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The item API uses the same explicit void admission modes as native pickup; leaf storage owns rollback. */
final class VoidItemStorage implements SlottedStorage<ItemVariant> {
    private final BagInventory bag;
    private final SlottedStorage<ItemVariant> storage;
    private final BooleanSupplier available;

    VoidItemStorage(BagInventory bag, SlottedStorage<ItemVariant> storage, BooleanSupplier available) {
        this.bag = bag;
        this.storage = storage;
        this.available = available;
    }

    @Override public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
        return insertInto(storage, resource, maximum, transaction);
    }

    private long insertInto(Storage<ItemVariant> target, ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        if (maximum == 0 || !available.getAsBoolean()) return 0;
        var item = resource.toStack();
        if (!UpgradeEngine.acceptsInput(bag, item)) return 0;
        InstalledUpgrade selected = UpgradeEngine.matchingVoid(bag, item);
        if (selected == null) return target.insert(resource, maximum, transaction);
        var settings = bag.settings(selected);
        return switch (UpgradeEngine.voidMode(settings)) {
            case "ALWAYS" -> maximum;
            case "SLOT_OVERFLOW" -> {
                boolean damage = settings.getBooleanOr("match_damage", false);
                boolean components = settings.getBooleanOr("match_components", false);
                long represented = 0;
                for (var view : storage) {
                    var present = view.getResource();
                    if (!present.isBlank() && UpgradeFilters.same(item, present.toStack(), "ITEM", damage, components))
                        represented += Math.min(view.getAmount(), Long.MAX_VALUE - represented);
                }
                long allowance = Math.max(0, bag.capacity(item) - Math.min(Integer.MAX_VALUE, represented));
                long attempt = Math.min(maximum, allowance);
                long inserted = attempt == 0 ? 0 : target.insert(resource, attempt, transaction);
                yield represented == 0 && inserted == 0 ? 0 : maximum - (attempt - inserted);
            }
            default -> {
                long inserted = target.insert(resource, maximum, transaction);
                if (target == storage || inserted == maximum) yield maximum;
                // Leave room for the caller to try other slots. Only genuine bag overflow is discarded.
                try (var probe = transaction.openNested()) {
                    long fitsElsewhere = storage.insert(resource, maximum - inserted, probe);
                    yield maximum - fitsElsewhere;
                }
            }
        };
    }

    @Override public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        return available.getAsBoolean() ? storage.extract(resource, maximum, transaction) : 0;
    }

    @Override public Iterator<StorageView<ItemVariant>> iterator() {
        return getSlots().stream().<StorageView<ItemVariant>>map(slot -> slot).iterator();
    }

    @Override public int getSlotCount() { return available.getAsBoolean() ? storage.getSlotCount() : 0; }
    @Override public SingleSlotStorage<ItemVariant> getSlot(int slot) {
        if (!available.getAsBoolean()) throw new IndexOutOfBoundsException("Backpack item storage is no longer available");
        return guarded(storage.getSlot(slot));
    }
    @Override public List<SingleSlotStorage<ItemVariant>> getSlots() {
        return available.getAsBoolean() ? storage.getSlots().stream().map(this::guarded).toList() : List.of();
    }

    private SingleSlotStorage<ItemVariant> guarded(SingleSlotStorage<ItemVariant> slot) {
        return new SingleSlotStorage<>() {
            @Override public ItemVariant getResource() { return slot.getResource(); }
            @Override public boolean isResourceBlank() { return slot.isResourceBlank(); }
            @Override public long getAmount() { return slot.getAmount(); }
            @Override public long getCapacity() { return slot.getCapacity(); }
            @Override public boolean supportsInsertion() { return slot.supportsInsertion(); }
            @Override public boolean supportsExtraction() { return slot.supportsExtraction(); }
            @Override public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
                return insertInto(slot, resource, maximum, transaction);
            }
            @Override public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
                return available.getAsBoolean() ? slot.extract(resource, maximum, transaction) : 0;
            }
        };
    }
}
