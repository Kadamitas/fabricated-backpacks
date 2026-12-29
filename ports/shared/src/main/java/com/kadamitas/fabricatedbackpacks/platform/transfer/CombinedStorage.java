package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.Iterator;
import java.util.List;
import java.util.stream.StreamSupport;

/** Traverse physical tanks in upgrade order without flattening their transactional ownership. */
public final class CombinedStorage<T extends TransferVariant<?>> implements Storage<T> {
    private final List<? extends Storage<T>> parts;

    public CombinedStorage(List<? extends Storage<T>> parts) { this.parts = List.copyOf(parts); }
    @Override public boolean supportsInsertion() { return parts.stream().anyMatch(Storage::supportsInsertion); }
    @Override public boolean supportsExtraction() { return parts.stream().anyMatch(Storage::supportsExtraction); }

    @Override public long insert(T resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        long moved = 0;
        for (var part : parts) {
            if (moved == maximum) break;
            moved += part.insert(resource, maximum - moved, transaction);
        }
        return moved;
    }

    @Override public long extract(T resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        long moved = 0;
        for (var part : parts) {
            if (moved == maximum) break;
            moved += part.extract(resource, maximum - moved, transaction);
        }
        return moved;
    }

    @Override public Iterator<StorageView<T>> iterator() {
        return parts.stream().flatMap(part -> StreamSupport.stream(part.spliterator(), false)).iterator();
    }
}
