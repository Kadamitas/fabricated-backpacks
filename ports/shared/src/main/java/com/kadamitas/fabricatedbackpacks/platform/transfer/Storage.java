package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.Collections;
import java.util.Iterator;

public interface Storage<T> extends Iterable<StorageView<T>> {
    default boolean supportsInsertion() { return true; }
    default boolean supportsExtraction() { return true; }
    long insert(T resource, long maximum, TransactionContext transaction);
    long extract(T resource, long maximum, TransactionContext transaction);

    static <T extends TransferVariant<?>> Storage<T> empty() {
        return new Storage<>() {
            @Override public boolean supportsInsertion() { return false; }
            @Override public boolean supportsExtraction() { return false; }
            @Override public long insert(T resource, long maximum, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maximum);
                return 0;
            }
            @Override public long extract(T resource, long maximum, TransactionContext transaction) {
                StoragePreconditions.notBlankNotNegative(resource, maximum);
                return 0;
            }
            @Override public Iterator<StorageView<T>> iterator() { return Collections.emptyIterator(); }
        };
    }
}
