package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;

/** A nested editor may only send changes while the same upgrade still owns the selected slot. */
abstract class UpgradePage extends BagPage {
    final UpgradeKind kind;
    private final int slot;

    UpgradePage(BackpackScreen bag, InstalledUpgrade upgrade, String title) {
        super(bag, title);
        kind = upgrade.kind();
        slot = upgrade.slot();
    }
    UpgradePage(UpgradePage parent, String title) {
        super(parent, title);
        kind = parent.kind;
        slot = parent.slot;
    }
    @Override final boolean current() {
        return super.current() && menu.selected().filter(it -> it.kind() == kind && it.slot() == slot).isPresent();
    }
    final void act(String action) {
        send(action.startsWith("inception_") ? "setting" : "upgrade", 0, action);
    }
}
