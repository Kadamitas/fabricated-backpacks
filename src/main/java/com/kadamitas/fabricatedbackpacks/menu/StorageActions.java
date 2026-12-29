package com.kadamitas.fabricatedbackpacks.menu;

import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import com.kadamitas.fabricatedbackpacks.storage.SlotSelection;
import com.kadamitas.fabricatedbackpacks.upgrade.InventoryMoves;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeEngine;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.stream.IntStream;

/** Bounded bulk actions on an already-authorized menu. The hotbar and every owning bag stay put. */
public final class StorageActions {
    private StorageActions() {}

    public static void memory(BagInventory bag, boolean remember) {
        if (!remember) {
            bag.stack().set(BagComponents.MEMORY, InventorySnapshot.EMPTY);
            bag.save();
            return;
        }
        var entries = new java.util.TreeMap<Integer, InventorySnapshot.Entry>();
        for (var entry : bag.stack().getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY).entries())
            if (entry.slot() < bag.getContainerSize()) entries.put(entry.slot(), entry);
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            ItemStack item = bag.getItem(slot);
            if (!bag.blocked(slot) && !item.isEmpty()) entries.put(slot, new InventorySnapshot.Entry(slot,
                    net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(item.copyWithCount(1)), 1));
        }
        bag.stack().set(BagComponents.MEMORY, new InventorySnapshot(bag.getContainerSize(), List.copyOf(entries.values())));
        bag.save();
    }

    public static void noSort(BagInventory bag, boolean select) {
        int[] slots = select ? IntStream.range(0, bag.getContainerSize()).filter(slot -> !bag.blocked(slot)).toArray() : new int[0];
        bag.updateSettings(tag -> tag.putIntArray("no_sort", slots));
    }

    public static int transfer(BackpackMenu menu, Player player, boolean toBackpack, boolean all) {
        if (!menu.stillValid(player) || !menu.getCarried().isEmpty()) return 0;
        BagInventory bag = menu.bag();
        var inventory = player.getInventory();
        // Match the items present at the start, regardless of count or damage.
        Set<Item> matches = all ? Set.of() : new HashSet<>();
        if (!all && toBackpack) {
            for (ItemStack item : bag) if (!item.isEmpty()) matches.add(item.getItem());
            for (var memory : bag.stack().getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY).entries())
                matches.add(memory.item().item().value());
        }
        int moved = 0;
        if (toBackpack) {
            for (int slot = 9; slot < 36; slot++) {
                ItemStack item = inventory.getItem(slot);
                if (item.isEmpty() || menu.locks(item) || !all && !matches.contains(item.getItem())) continue;
                ItemStack remaining = bag.insert(item, false, player);
                if (remaining.getCount() == item.getCount()) continue;
                inventory.setItem(slot, remaining);
                moved++;
            }
            for (int slot = 0; slot < bag.getContainerSize(); slot++) UpgradeEngine.onManualSlotChanged(bag, slot);
        } else {
            // Plan the whole transfer once. Never write to the hotbar, armor or offhand.
            var main = new SimpleContainer(27);
            for (int slot = 0; slot < main.getContainerSize(); slot++) {
                var item = inventory.getItem(slot + 9);
                main.setItem(slot, item.copy());
                if (!all && !item.isEmpty()) matches.add(item.getItem());
            }
            // insertIntoPlan replaces entries. The live inventory can also change when the source
            // bag saves itself, so compare against the plan's initial slots, never the live bag.
            var initial = List.copyOf(main.getItems());
            var excluded = SlotSelection.read(bag.settings(), "no_sort", bag.getContainerSize());
            for (int slot = 0; slot < bag.getContainerSize(); slot++) {
                ItemStack item = bag.getItem(slot);
                if (item.isEmpty() || menu.locks(item) || bag.isInfiniteSlot(slot) || !bag.canTakeItem(inventory, slot, item)
                        || excluded.get(slot) || !all && !matches.contains(item.getItem())) continue;
                ItemStack remaining = InventoryMoves.insertIntoPlan(main, main.getItems(), item, false);
                if (remaining.getCount() == item.getCount()) continue;
                bag.setItem(slot, remaining);
                moved++;
            }
            for (int slot = 0; slot < main.getContainerSize(); slot++) if (main.getItem(slot) != initial.get(slot))
                inventory.setItem(slot + 9, main.getItem(slot));
        }
        return moved;
    }
}
