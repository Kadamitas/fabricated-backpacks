package com.kadamitas.fabricatedbackpacks.platform.transfer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Child commits hand their earliest undo records to the parent. Only a root commit publishes writes. */
public final class Transaction implements TransactionContext, AutoCloseable {
    private record Change(SnapshotParticipant<?> owner, Runnable undo) {}
    private record Deferred(BooleanSupplier validation, Runnable apply) {}

    private final Transaction parent;
    private final Map<SnapshotParticipant<?>, Change> snapshots = new IdentityHashMap<>();
    private final List<Change> changes = new ArrayList<>();
    private final List<Deferred> deferred = new ArrayList<>();
    private final Set<Object> reservations = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean closed;
    private boolean childOpen;

    private Transaction(Transaction parent) { this.parent = parent; }

    public static Transaction openOuter() { return new Transaction(null); }

    public static Transaction openNested(TransactionContext parent) { return parent == null ? openOuter() : parent.openNested(); }
    @Override public Transaction openNested() {
        checkOpen();
        childOpen = true;
        return new Transaction(this);
    }

    @Override public boolean reserve(Object identity) {
        checkOpen();
        Objects.requireNonNull(identity);
        for (Transaction frame = parent; frame != null; frame = frame.parent) {
            if (frame.reservations.contains(identity)) return false;
        }
        return reservations.add(identity);
    }

    @Override public void beforeCommit(BooleanSupplier validation, Runnable apply) {
        checkOpen();
        deferred.add(new Deferred(Objects.requireNonNull(validation), Objects.requireNonNull(apply)));
    }

    void track(SnapshotParticipant<?> owner) {
        checkOpen();
        if (!snapshots.containsKey(owner)) add(new Change(owner, owner.savepoint()));
    }

    private void add(Change change) {
        if (snapshots.putIfAbsent(change.owner, change) == null) changes.add(change);
    }

    public void commit() {
        checkOpen();
        if (parent != null) {
            changes.forEach(parent::add);
            parent.deferred.addAll(deferred);
            parent.reservations.addAll(reservations);
            finish();
            return;
        }
        for (Deferred operation : deferred) {
            if (!operation.validation.getAsBoolean()) {
                abort();
                throw new IllegalStateException("Native transfer changed before commit");
            }
        }
        for (Deferred operation : deferred) operation.apply.run();
        finish();
        for (Change change : changes.reversed()) change.owner.onFinalCommit();
    }

    public void abort() {
        checkOpen();
        finish();
        for (Change change : changes.reversed()) change.undo.run();
    }

    @Override public void close() {
        if (!closed) abort();
    }

    private void finish() {
        closed = true;
        if (parent != null) parent.childOpen = false;
    }

    private void checkOpen() {
        if (closed || childOpen) throw new IllegalStateException("Transfer transaction is not active");
    }
}
