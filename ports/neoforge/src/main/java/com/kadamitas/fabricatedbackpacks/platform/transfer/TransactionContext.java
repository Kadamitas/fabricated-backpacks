package com.kadamitas.fabricatedbackpacks.platform.transfer;

@FunctionalInterface
public interface TransactionContext {
    net.neoforged.neoforge.transfer.transaction.TransactionContext nativeContext();

    default Transaction openNested() {
        return new Transaction(nativeContext());
    }
}
