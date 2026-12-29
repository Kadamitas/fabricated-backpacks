package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.resource.ResourceTransfers;

import java.util.function.Predicate;

public final class StorageUtil {
    private StorageUtil() {}

    public static <T> T findStoredResource(Storage<T> storage) {
        return findStoredResource(storage, resource -> true);
    }

    public static <T> T findStoredResource(Storage<T> storage, Predicate<T> filter) {
        if (storage != null) for (var view : storage) {
            if (view.getAmount() <= 0 || view.isResourceBlank()) continue;
            T resource = view.getResource();
            if (filter.test(resource)) return resource;
        }
        return null;
    }

    public static <T> long simulateInsert(Storage<T> storage, T resource, long maximum, TransactionContext transaction) {
        try (Transaction probe = transaction.openNested()) {
            return storage.insert(resource, maximum, probe);
        }
    }

    public static <T> long simulateExtract(Storage<T> storage, T resource, long maximum, TransactionContext transaction) {
        try (Transaction probe = transaction.openNested()) {
            return storage.extract(resource, maximum, probe);
        }
    }

    public static <T> long move(Storage<T> source, Storage<T> target, Predicate<T> filter,
                                long maximum, TransactionContext transaction) {
        StoragePreconditions.notNegative(maximum);
        if (source == null || target == null || source == target || maximum == 0) return 0;
        long moved = 0;
        for (var view : source) {
            if (view.isResourceBlank() || view.getAmount() == 0) continue;
            T resource = view.getResource();
            if (!filter.test(resource)) continue;
            moved += ResourceTransfers.move((amount, tx) -> view.extract(resource, amount, tx),
                    (amount, tx) -> target.insert(resource, amount, tx), maximum - moved, () -> true, transaction);
            if (moved == maximum) break;
        }
        return moved;
    }
}
