package com.kadamitas.fabricatedbackpacks.automation.conduit;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Short-lived movement indicators. No item IDs, amounts, saved data or chunk mesh updates. */
public record ConduitPulse(long start, long flags) {
    public static final ConduitPulse NONE = new ConduitPulse(0, 0);
    public static final int DURATION = 12;
    private static final int EVENT_BASE = 64;
    private static final int FACE_BITS = 6;

    public boolean active(long now) { return flags != 0 && now >= start && now - start < DURATION; }

    public boolean moving(ConduitKind kind, Direction side, boolean toMachine) {
        return (flags & bit(kind, side, toMachine)) != 0;
    }

    private static long bit(ConduitKind kind, Direction side, boolean toMachine) {
        return (long) kind.mask() << (side.ordinal() * FACE_BITS + (toMachine ? 3 : 0));
    }

    // Vanilla supplies two unsigned bytes. Each event carries one pair of faces (12 bits).
    static boolean handles(int id) { return id >= EVENT_BASE && id < EVENT_BASE + 3 * 16; }

    ConduitPulse receive(long now, int id, int data) {
        int shift = ((id - EVENT_BASE) >>> 4) * 12;
        long pair = ((id & 15) << 8) | (data & 255);
        return new ConduitPulse(now, (start == now ? flags : 0) | (pair << shift));
    }

    /** Merge frequent transfers and discard simulations and aborted outer transactions. */
    static final class Sender extends SnapshotParticipant<Long> {
        private long staged, ready, next;

        void record(ConduitKind kind, Direction side, boolean toMachine, TransactionContext tx) {
            long flag = bit(kind, side, toMachine);
            if (((staged | ready) & flag) != 0) return;
            updateSnapshots(tx);
            staged |= flag;
        }

        @Override protected Long createSnapshot() { return staged; }
        @Override protected void readSnapshot(Long prior) { staged = prior; }
        @Override protected void onFinalCommit() {
            ready |= staged;
            staged = 0;
        }

        void flush(ServerLevel level, ConduitBundleBlockEntity bundle) {
            if (ready == 0 || level.getGameTime() < next) return;
            next = level.getGameTime() + DURATION;
            if (!level.players().isEmpty()) for (int pair = 0; pair < 3; pair++) {
                int bits = (int) (ready >>> (pair * 12)) & 0xfff;
                if (bits != 0) level.blockEvent(bundle.getBlockPos(), bundle.getBlockState().getBlock(),
                        EVENT_BASE + pair * 16 + (bits >>> 8), bits & 255);
            }
            ready = 0;
        }
    }
}
