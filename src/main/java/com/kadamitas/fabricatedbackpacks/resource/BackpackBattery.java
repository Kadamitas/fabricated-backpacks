package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import team.reborn.energy.api.EnergyStorage;
import java.util.Objects;

/** Team Reborn Energy storage with rollback-safe item-component persistence. */
public final class BackpackBattery extends SnapshotParticipant<ResourceSettingsSnapshot> implements EnergyStorage {
    private final BagInventory bag;
    private final InstalledUpgrade upgrade;
    private final Runnable committed;

    public BackpackBattery(BagInventory bag, InstalledUpgrade upgrade, Runnable committed) {
        this.bag = Objects.requireNonNull(bag);
        this.upgrade = Objects.requireNonNull(upgrade);
        this.committed = Objects.requireNonNull(committed);
        if (upgrade.kind() != UpgradeKind.BATTERY) throw new IllegalArgumentException("Not a battery upgrade");
    }

    public BackpackBattery(BagInventory bag, InstalledUpgrade upgrade) { this(bag, upgrade, bag::save); }

    @Override public long getAmount() {
        long stored = upgrade.attachedTo(bag) ? bag.settings(upgrade).getLongOr("amount", 0) : 0;
        if (stored < 0) throw new IllegalStateException("Negative stored energy");
        return stored;
    }

    @Override public long getCapacity() {
        return upgrade.attachedTo(bag) ? BackpackConfig.get().upgrades().battery().capacity(bag.rows(), bag.multiplier()) : 0;
    }

    @Override public long insert(long maximum, TransactionContext transaction) {
        if (maximum < 0) throw new IllegalArgumentException("Negative energy insertion");
        long amount = getAmount();
        long room = getCapacity() - amount;
        if (room <= 0) return 0;
        long accepted = Math.min(rate(maximum), room);
        if (accepted == 0) return 0;
        updateSnapshots(transaction);
        write(amount + accepted);
        return accepted;
    }

    @Override public long extract(long maximum, TransactionContext transaction) {
        if (maximum < 0) throw new IllegalArgumentException("Negative energy extraction");
        long amount = getAmount();
        if (amount == 0) return 0;
        long extracted = Math.min(rate(maximum), amount);
        if (extracted == 0) return 0;
        updateSnapshots(transaction);
        write(amount - extracted);
        return extracted;
    }

    private long rate(long requested) {
        return Math.min(requested, BackpackConfig.get().upgrades().battery().transfer(bag.rows(), bag.multiplier()));
    }

    private void write(long amount) { bag.updateSettings(upgrade, tag -> tag.putLong("amount", amount)); }
    @Override protected ResourceSettingsSnapshot createSnapshot() { return ResourceSettingsSnapshot.capture(upgrade.stack(), "amount"); }
    @Override protected void readSnapshot(ResourceSettingsSnapshot snapshot) {
        bag.upgrades();
        snapshot.restore(upgrade.stack());
        bag.upgrades().setChanged();
    }
    @Override protected void onFinalCommit() { committed.run(); }
}
