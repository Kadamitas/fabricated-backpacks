package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Liquid examples are registry variants or the contents of a real container. No items are minted. */
public final class FluidFilters {
    private FluidFilters() {}

    public static Optional<FluidVariant> registered(Identifier id) {
        if (id == null) return Optional.empty();
        // Existing selections from before 26.4 can use the old, separate flowing IDs.
        if (id.getNamespace().equals("minecraft")) {
            id = switch (id.getPath()) {
                case "flowing_water" -> Identifier.withDefaultNamespace("water");
                case "flowing_lava" -> Identifier.withDefaultNamespace("lava");
                default -> id;
            };
        }
        return BuiltInRegistries.FLUID.getOptional(id).filter(fluid -> !fluid.defaultFluidState().isEmpty()).flatMap(fluid -> {
            try { return Optional.of(FluidVariant.of(fluid)); }
            catch (IllegalArgumentException invalid) { return Optional.empty(); }
        });
    }

    public static Optional<Identifier> canonical(Identifier id) {
        return registered(id).map(variant -> BuiltInRegistries.FLUID.getKey(variant.getFluid()));
    }

    private static InstalledUpgrade at(BagInventory bag, int slot) {
        InstalledUpgrade upgrade = bag.upgradeAt(slot);
        return upgrade != null && upgrade.kind().hasLiquidFilters() ? upgrade : null;
    }

    public static List<FluidVariant> entries(InstalledUpgrade upgrade) {
        if (!upgrade.kind().hasLiquidFilters()) return List.of();
        var filters = upgrade.stack().getOrDefault(ResourceComponents.VOID_FLUID_FILTERS, List.<FluidVariant>of());
        return filters.size() <= ResourceComponents.MAX_FLUID_FILTERS ? filters
                : filters.subList(0, ResourceComponents.MAX_FLUID_FILTERS);
    }

    static FluidVariant get(BagInventory bag, int slot, int row) {
        InstalledUpgrade upgrade = at(bag, slot);
        if (upgrade == null || row < 0) return FluidVariant.blank();
        var filters = entries(upgrade);
        return row < filters.size() ? filters.get(row) : FluidVariant.blank();
    }

    static boolean set(BagInventory bag, int slot, int row, FluidVariant fluid) {
        if (fluid == null || row < 0) return false;
        InstalledUpgrade upgrade = at(bag, slot);
        if (upgrade == null || row >= bag.filterSlots(upgrade) || row >= ResourceComponents.MAX_FLUID_FILTERS) return false;
        // The pump shows a single grid. A direct liquid replaces the container in that cell.
        if (upgrade.kind() == UpgradeKind.ADVANCED_PUMP) {
            var items = upgrade.stack().getOrDefault(BagComponents.FILTERS, InventorySnapshot.EMPTY);
            if (!items.itemAt(row).isEmpty())
                upgrade.stack().set(BagComponents.FILTERS, items.withExemplar(items.size(), row, net.minecraft.world.item.ItemStack.EMPTY));
        }
        update(upgrade, row, fluid);
        bag.save();
        return true;
    }

    /** Called before the bag commits a replacement item example. */
    public static void clearPumpRow(InstalledUpgrade upgrade, int row) {
        if (upgrade.kind() == UpgradeKind.ADVANCED_PUMP && row >= 0 && row < entries(upgrade).size())
            update(upgrade, row, FluidVariant.blank());
    }

    private static void update(InstalledUpgrade upgrade, int row, FluidVariant fluid) {
        var filters = new ArrayList<>(entries(upgrade));
        while (filters.size() <= row) filters.add(FluidVariant.blank());
        filters.set(row, fluid);
        while (!filters.isEmpty() && filters.getLast().isBlank()) filters.removeLast();
        if (filters.isEmpty()) upgrade.stack().remove(ResourceComponents.VOID_FLUID_FILTERS);
        else upgrade.stack().set(ResourceComponents.VOID_FLUID_FILTERS, List.copyOf(filters));
    }

    static boolean anySelected(BagInventory bag, InstalledUpgrade upgrade, Predicate<FluidVariant> matches) {
        for (var fluid : entries(upgrade)) if (!fluid.isBlank() && matches.test(fluid)) return true;
        for (var ghost : bag.filterItems(upgrade)) {
            var contained = ContainerItemContext.withConstant(ghost.copyWithCount(1)).find(FluidStorage.ITEM);
            if (contained == null) continue;
            for (var view : contained) {
                if (view.getAmount() <= 0) continue;
                var fluid = view.getResource();
                if (!fluid.isBlank() && matches.test(fluid)) return true;
            }
        }
        return false;
    }
}
