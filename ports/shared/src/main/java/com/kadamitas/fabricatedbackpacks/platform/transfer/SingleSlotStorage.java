package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.Collections;
import java.util.Iterator;

public interface SingleSlotStorage<T> extends Storage<T>, StorageView<T> {
    @Override default Iterator<StorageView<T>> iterator() {
        return Collections.<StorageView<T>>singleton(this).iterator();
    }
}
