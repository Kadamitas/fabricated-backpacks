package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.function.BooleanSupplier;

/** A transfer may be probed or partially accepted within the caller's transaction. */
public interface TransactionContext {
    Transaction openNested();

    /** A non-transactional handler can be probed only once per pending root transfer. */
    boolean reserve(Object identity);

    /** Revalidate native handlers immediately before applying deferred, non-transactional writes. */
    void beforeCommit(BooleanSupplier validation, Runnable apply);
}
