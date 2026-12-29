package com.kadamitas.fabricatedbackpacks.upgrade;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.storage.SlotSelection;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackTraversal;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.BitSet;
import java.util.function.Predicate;

/** Runtime adapter for ghost filters. Component equality is typed, independent of durability. */
public final class UpgradeFilters {
    private UpgradeFilters() { }

    public static boolean enabled(BagInventory bag, InstalledUpgrade upgrade) {
        return bag.settings(upgrade).getBooleanOr("enabled", true);
    }

    public static String defaultMode(UpgradeKind kind, String prefix) {
        return (kind.family().equals("void") || kind == UpgradeKind.ADVANCED_PUMP || !prefix.isEmpty()) ? "ALLOW" : "BLOCK";
    }

    /** Refill and potion examples also have a destination or condition. A filter can only narrow those choices. */
    public static BitSet filterRows(BagInventory bag, InstalledUpgrade upgrade, CompoundTag settings) {
        int size = bag.filterSlots(upgrade);
        var selected = SlotSelection.read(settings, "filter_rows", size);
        if (!settings.contains("filter_rows") && settings.getStringOr("filter_mode", "BLOCK").equals("ALLOW"))
            selected.set(0, size);
        return selected;
    }

    public static boolean matches(BagInventory bag, InstalledUpgrade upgrade, ItemStack candidate) {
        return !candidate.isEmpty() && matcher(bag, upgrade).test(candidate);
    }

    public static boolean matches(BagInventory bag, InstalledUpgrade upgrade, ItemStack candidate, String prefix,
                                  int first, int count, boolean emptyAllowAny, Container contentsOverride) {
        return !candidate.isEmpty() && matcher(bag, upgrade, bag.settings(upgrade), prefix, first, count, emptyAllowAny, contentsOverride).test(candidate);
    }

    static Predicate<ItemStack> matcher(BagInventory bag, InstalledUpgrade upgrade) {
        return matcher(bag, upgrade, bag.settings(upgrade), null);
    }

    static Predicate<ItemStack> matcher(BagInventory bag, InstalledUpgrade upgrade, CompoundTag settings, Container contentsOverride) {
        return matcher(bag, upgrade, settings, "", 0, bag.filterSlots(upgrade), false, contentsOverride);
    }

    /** Read settings and ghosts once per operation. Contents and remembered items must stay live as stacks move. */
    static Predicate<ItemStack> matcher(BagInventory bag, InstalledUpgrade upgrade, CompoundTag settings, String prefix,
                                        int first, int count, boolean emptyAllowAny, Container contentsOverride) {
        String mode = settings.getStringOr(prefix + "filter_mode", defaultMode(upgrade.kind(), prefix));
        boolean advanced = upgrade.kind().advanced() || (upgrade.kind().family().equals("cooking") && prefix.equals("input_"));
        String match = advanced ? settings.getStringOr(prefix + "filter_match", "ITEM") : "ITEM";
        boolean damage = advanced && settings.getBooleanOr(prefix + "match_damage", false);
        boolean components = advanced && settings.getBooleanOr(prefix + "match_components", false);
        boolean rules = upgrade.kind().hasItemRules();
        if (mode.equals("CONTENTS")) {
            // The candidates already come from the bag. Only its saved spots provide an independent restriction.
            if (rules) {
                var saved = bag.memoryItems();
                return candidate -> contains(saved, candidate, match, damage, components);
            }
            return candidate -> {
                if (candidate.isEmpty()) return false;
                if (contentsOverride != null) return contains(contentsOverride, candidate, match, damage, components);
                for (var node : BackpackTraversal.inventoryBags(bag)) {
                    if ((node.attached() && contains(node.inventory(), candidate, match, damage, components))
                            || contains(node.inventory().memoryItems(), candidate, match, damage, components)) return true;
                }
                return false;
            };
        }
        boolean block = mode.equals("BLOCK");
        List<ItemStack> entries = new ArrayList<>();
        if (!match.equals("TAGS") || damage || components) {
            BitSet selected = rules ? filterRows(bag, upgrade, settings) : null;
            for (int slot = first; slot < first + count; slot++) {
                if (selected != null && !selected.get(slot)) continue;
                ItemStack ghost = bag.ghost(upgrade, slot);
                if (!ghost.isEmpty()) entries.add(ghost);
            }
        }
        if (match.equals("TAGS")) {
            var tags = FilterTags.read(settings, prefix);
            return candidate -> {
                if (candidate.isEmpty()) return false;
                boolean selected = tags.matches(candidate.typeHolder());
                if (selected && (damage || components)) selected = entries.stream().anyMatch(item -> secondary(candidate, item, damage, components));
                return block != selected;
            };
        }
        boolean allowAll = entries.isEmpty() && mode.equals("ALLOW") && emptyAllowAny;
        return candidate -> !candidate.isEmpty() && (allowAll || block != contains(entries, candidate, match, damage, components));
    }

    private static boolean contains(Iterable<ItemStack> items, ItemStack candidate, String primary, boolean damage, boolean components) {
        for (ItemStack item : items) if (same(candidate, item, primary, damage, components)) return true;
        return false;
    }

    public static boolean same(ItemStack first, ItemStack second, String primary, boolean damage, boolean components) {
        if (first.isEmpty() || second.isEmpty()) return false;
        boolean identity = primary.equals("NAMESPACE")
                ? BuiltInRegistries.ITEM.getKey(first.getItem()).getNamespace().equals(BuiltInRegistries.ITEM.getKey(second.getItem()).getNamespace())
                : ItemStack.isSameItem(first, second);
        return identity && secondary(first, second, damage, components);
    }

    private static boolean secondary(ItemStack first, ItemStack second, boolean damage, boolean components) {
        if (damage && first.getDamageValue() != second.getDamageValue()) return false;
        if (!components) return true;
        // Damage is independent of all other typed values, including nested inventories.
        var left = first.getComponents();
        var right = second.getComponents();
        if (left.size() - (left.has(DataComponents.DAMAGE) ? 1 : 0)
                != right.size() - (right.has(DataComponents.DAMAGE) ? 1 : 0)) return false;
        for (var component : left) {
            if (component.type() != DataComponents.DAMAGE && !component.value().equals(right.get(component.type()))) return false;
        }
        return true;
    }
}
