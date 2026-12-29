package com.kadamitas.fabricatedbackpacks.platform.bridge;

import com.kadamitas.fabricatedbackpacks.platform.transfer.SingleSlotStorage;
import com.kadamitas.fabricatedbackpacks.platform.transfer.SlottedStorage;
import com.kadamitas.fabricatedbackpacks.platform.transfer.StorageView;
import com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext;
import com.kadamitas.fabricatedbackpacks.platform.transfer.TransferVariant;

import java.util.Iterator;
import java.util.stream.IntStream;

/** Index native slots directly so the network can resume a bounded scan across ticks. */
public abstract class ExternalStorage<T extends TransferVariant<?>> implements SlottedStorage<T> {
    @Override public Iterator<StorageView<T>> iterator() {
        return IntStream.range(0, getSlotCount()).<StorageView<T>>mapToObj(this::getSlot).iterator();
    }

    @Override public long insert(T value, long maximum, TransactionContext transaction) {
        long moved = 0;
        for (int index = 0; index < getSlotCount() && moved < maximum; index++)
            moved += getSlot(index).insert(value, maximum - moved, transaction);
        return moved;
    }

    @Override public long extract(T value, long maximum, TransactionContext transaction) {
        long moved = 0;
        for (int index = 0; index < getSlotCount() && moved < maximum; index++)
            moved += getSlot(index).extract(value, maximum - moved, transaction);
        return moved;
    }

    public abstract static class Slot<T extends TransferVariant<?>> implements SingleSlotStorage<T> {
        @Override public boolean isResourceBlank() { return getResource().isBlank(); }
    }
}
