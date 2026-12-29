package com.kadamitas.fabricatedbackpacks.storage;

import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.item.UpgradeItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Derived only from slot ownership and upgrade rules. Settings and contents stay live on each stack. */
record UpgradeLayout(List<InstalledUpgrade> installed, UpgradeConfig rules,
                     UpgradeKind infinity, List<InstalledUpgrade> resources, int panelColumns, double multiplier) {
    static UpgradeLayout read(List<ItemStack> slots, UpgradeConfig rules) {
        var installed = new ArrayList<InstalledUpgrade>();
        for (int slot = 0; slot < slots.size(); slot++) {
            InstalledUpgrade upgrade = at(slots, slot);
            if (upgrade != null) installed.add(upgrade);
        }
        return of(installed, rules);
    }

    static InstalledUpgrade at(List<ItemStack> slots, int slot) {
        if (slot < 0 || slot >= slots.size()) return null;
        ItemStack stack = slots.get(slot);
        return stack.getItem() instanceof UpgradeItem item ? new InstalledUpgrade(slot, item.kind(), stack) : null;
    }

    static UpgradeLayout of(List<InstalledUpgrade> installed, UpgradeConfig rules) {
        var resources = new ArrayList<InstalledUpgrade>();
        int columns = 4;
        UpgradeKind infinity = null;
        for (InstalledUpgrade upgrade : installed) {
            UpgradeKind kind = upgrade.kind();
            columns = Math.max(columns, Math.max(rules.filterColumns(kind), rules.inventoryColumns(kind)));
            if (kind == UpgradeKind.TANK || kind == UpgradeKind.BATTERY) resources.add(upgrade);
            if (infinity == null && kind.family().equals("infinity")) infinity = kind;
        }
        return new UpgradeLayout(List.copyOf(installed), rules, infinity, List.copyOf(resources), columns,
                rules.stack().multiplier(installed.stream().map(InstalledUpgrade::kind).toList()));
    }

    int reservedColumns() { return resources.size() * 2; }

    // Menu moves can shrink a live stack or remove it without a change callback.
    boolean matches(List<ItemStack> slots, UpgradeConfig rules) {
        if (this.rules != rules) return false;
        int next = 0;
        for (int slot = 0; slot < slots.size(); slot++) {
            ItemStack stack = slots.get(slot);
            if (!(stack.getItem() instanceof UpgradeItem)) continue;
            if (next == installed.size()) return false;
            InstalledUpgrade previous = installed.get(next++);
            if (previous.slot() != slot || previous.stack() != stack) return false;
        }
        return next == installed.size();
    }
}
