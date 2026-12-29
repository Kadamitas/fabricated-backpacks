package com.kadamitas.fabricatedbackpacks.platform.transfer;

public interface StorageView<T> {
    T getResource();
    boolean isResourceBlank();
    long getAmount();
    long getCapacity();
    long extract(T resource, long maximum, TransactionContext transaction);
}
