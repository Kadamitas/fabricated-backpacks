package com.kadamitas.fabricatedbackpacks.platform.transfer;

public final class StoragePreconditions {
    private StoragePreconditions() {}

    public static void notNegative(long amount) {
        if (amount < 0) throw new IllegalArgumentException("Negative transfer amount");
    }

    public static void notBlankNotNegative(TransferVariant<?> resource, long maximum) {
        if (resource == null || resource.isBlank()) throw new IllegalArgumentException("Blank transfer resource");
        notNegative(maximum);
    }
}
