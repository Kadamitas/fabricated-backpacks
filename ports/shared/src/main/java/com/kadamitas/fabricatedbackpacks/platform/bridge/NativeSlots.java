package com.kadamitas.fabricatedbackpacks.platform.bridge;

import com.kadamitas.fabricatedbackpacks.platform.transfer.SlottedStorage;
import com.kadamitas.fabricatedbackpacks.platform.transfer.Storage;
import com.kadamitas.fabricatedbackpacks.platform.transfer.StorageView;
import com.kadamitas.fabricatedbackpacks.platform.transfer.Transaction;
import com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext;
import com.kadamitas.fabricatedbackpacks.platform.transfer.TransferVariant;

/** A live inventory index. An insert-only conduit exposes a single input even with no stored views. */
public record NativeSlots<T extends TransferVariant<?>>(Storage<T> storage) {
    public static int bounded(long value) { return Math.clamp(value, 0, Integer.MAX_VALUE); }

    public int size() {
        if (storage instanceof SlottedStorage<T> slots) return slots.getSlotCount();
        int count = 0;
        for (var ignored : storage) count++;
        return count == 0 && storage.supportsInsertion() ? 1 : count;
    }

    public StorageView<T> view(int index) {
        if (index < 0) return null;
        if (storage instanceof SlottedStorage<T> slots)
            return index < slots.getSlotCount() ? slots.getSlot(index) : null;
        for (var view : storage) if (index-- == 0) return view;
        return null;
    }

    public long capacity(int index) {
        StorageView<T> view = view(index);
        if (view != null) return view.getCapacity();
        return index == 0 && storage.supportsInsertion() ? Long.MAX_VALUE : 0;
    }

    public long insert(int index, T value, long max, TransactionContext transaction) {
        if (!storage.supportsInsertion()) return 0;
        if (storage instanceof SlottedStorage<T> slots) {
            if (index < 0 || index >= slots.getSlotCount()) return 0;
            return slots.getSlot(index).insert(value, max, transaction);
        }
        // Non-slotted providers own their insertion order, including void policies and nested bags.
        if (index < 0 || (index != 0 && view(index) == null)) return 0;
        return storage.insert(value, max, transaction);
    }

    public long extract(int index, T value, long max, TransactionContext transaction) {
        StorageView<T> view = view(index);
        return view == null || !storage.supportsExtraction() ? 0 : view.extract(value, max, transaction);
    }

    @FunctionalInterface
    public interface Transfer {
        long move(long maximum, TransactionContext transaction);
    }

    /** Only whole native millibuckets can leave a droplet store. Roll back any fractional trial. */
    public static int whole(int maximum, int scale, TransactionContext parent, Transfer transfer) {
        if (maximum <= 0) return 0;
        long request = (long) maximum * scale;
        for (int attempt = 0; attempt < 2 && request > 0; attempt++) {
            try (Transaction nested = parent.openNested()) {
                long moved = transfer.move(request, nested);
                if (moved <= 0 || moved > request) return 0;
                if (moved % scale == 0) {
                    nested.commit();
                    return (int) (moved / scale);
                }
                request = moved - moved % scale;
            }
        }
        return 0;
    }
}
