package com.kadamitas.fabricatedbackpacks.platform.transfer;

/** Capture a value only on the first write in each transaction level. */
public abstract class SnapshotParticipant<S> {
    protected abstract S createSnapshot();
    protected abstract void readSnapshot(S snapshot);
    protected void onFinalCommit() {}

    public final void updateSnapshots(TransactionContext context) {
        ((Transaction) context).track(this);
    }

    final Runnable savepoint() {
        S value = createSnapshot();
        return () -> readSnapshot(value);
    }
}
