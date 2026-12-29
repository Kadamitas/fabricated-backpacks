package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;

/** Local storage snapshots must unwind alongside the caller's native inventory changes. */
public abstract class SnapshotParticipant<S> extends SnapshotJournal<S> {
    public final void updateSnapshots(TransactionContext context) { super.updateSnapshots(context.nativeContext()); }
    @Override protected final void revertToSnapshot(S snapshot) { readSnapshot(snapshot); }
    @Override protected final void onRootCommit(S original) { onFinalCommit(); }
    protected abstract void readSnapshot(S snapshot);
    protected void onFinalCommit() {}
}
