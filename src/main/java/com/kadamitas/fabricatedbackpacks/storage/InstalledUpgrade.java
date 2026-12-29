package com.kadamitas.fabricatedbackpacks.storage;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.item.UpgradeItem;
import net.minecraft.world.item.ItemStack;

public record InstalledUpgrade(int slot, UpgradeKind kind, ItemStack stack) {
    /** A retained transfer port belongs to one physical item, even across same-kind replacements. */
    public boolean attachedTo(BagInventory bag) {
        var slots = bag.upgrades();
        return slot >= 0 && slot < slots.getContainerSize() && slots.getItem(slot) == stack && stack.getCount() == 1
                && stack.getItem() instanceof UpgradeItem item && item.kind() == kind;
    }
}
