package com.kadamitas.fabricatedbackpacks.platform.transfer;

public interface EnergyStorage {
    BlockLookup<EnergyStorage> SIDED = new BlockLookup<>();
    ItemLookup<EnergyStorage> ITEM = new ItemLookup<>();
    EnergyStorage EMPTY = new EnergyStorage() {
        @Override public boolean supportsInsertion() { return false; }
        @Override public boolean supportsExtraction() { return false; }
        @Override public long getAmount() { return 0; }
        @Override public long getCapacity() { return 0; }
        @Override public long insert(long maximum, TransactionContext transaction) {
            StoragePreconditions.notNegative(maximum);
            return 0;
        }
        @Override public long extract(long maximum, TransactionContext transaction) {
            StoragePreconditions.notNegative(maximum);
            return 0;
        }
    };

    default boolean supportsInsertion() { return true; }
    default boolean supportsExtraction() { return true; }
    long getAmount();
    long getCapacity();
    long insert(long maximum, TransactionContext transaction);
    long extract(long maximum, TransactionContext transaction);
}
