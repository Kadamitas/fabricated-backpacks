package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.AbstractList;
import java.util.Iterator;
import java.util.List;

public interface SlottedStorage<T> extends Storage<T> {
    int getSlotCount();
    SingleSlotStorage<T> getSlot(int slot);
    default List<SingleSlotStorage<T>> getSlots() {
        return new AbstractList<>() {
            @Override public int size() { return getSlotCount(); }
            @Override public SingleSlotStorage<T> get(int slot) { return getSlot(slot); }
        };
    }
    @Override default Iterator<StorageView<T>> iterator() {
        return getSlots().stream().<StorageView<T>>map(slot -> slot).iterator();
    }
}
