package com.kadamitas.fabricatedbackpacks.platform.transfer;

/** Each scope belongs to NeoForge's transaction stack, including calls from other mods. */
public final class Transaction implements TransactionContext, AutoCloseable {
    private final net.neoforged.neoforge.transfer.transaction.Transaction transaction;

    Transaction(net.neoforged.neoforge.transfer.transaction.TransactionContext parent) {
        transaction = net.neoforged.neoforge.transfer.transaction.Transaction.open(parent);
    }

    public static Transaction openOuter() { return new Transaction(null); }
    @Override public net.neoforged.neoforge.transfer.transaction.TransactionContext nativeContext() { return transaction; }
    public void commit() { transaction.commit(); }
    @Override public void close() { transaction.close(); }
}
