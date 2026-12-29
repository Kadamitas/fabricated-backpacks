package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.upgrade.FilterTags;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Snapshot the examples once per pump operation, before a transfer can change either endpoint. */
final class PumpFilter implements Predicate<FluidVariant> {
    private record Sample(FluidVariant fluid, int wear) {}
    private final List<Sample> samples = new ArrayList<>();
    private final boolean block, byMod, checkDetails, checkWear, unrestricted;
    private final FilterTags tags;

    PumpFilter(BagInventory bag, InstalledUpgrade upgrade, CompoundTag settings) {
        String mode = settings.getStringOr("filter_mode", UpgradeFilters.defaultMode(upgrade.kind(), ""));
        String match = settings.getStringOr("filter_match", "ITEM");
        block = mode.equals("BLOCK");
        byMod = match.equals("NAMESPACE");
        checkDetails = settings.getBooleanOr("match_components", true);
        checkWear = settings.getBooleanOr("match_damage", false);
        tags = match.equals("TAGS") && !mode.equals("CONTENTS") ? FilterTags.read(settings, "") : null;
        if (upgrade.kind() != UpgradeKind.ADVANCED_PUMP) {
            unrestricted = true;
        } else if (mode.equals("CONTENTS")) {
            unrestricted = false;
            for (var tank : ResourceRuntime.fluids(bag, false))
                if (tank.getAmount() > 0 && !tank.isResourceBlank()) samples.add(new Sample(tank.getResource(), -1));
        } else {
            var examples = bag.filterItems(upgrade);
            for (var fluid : FluidFilters.entries(upgrade))
                if (!fluid.isBlank()) samples.add(new Sample(fluid, -1));
            unrestricted = samples.isEmpty() && examples.isEmpty() && tags == null;
            for (ItemStack item : examples) {
                var storage = ContainerItemContext.withConstant(item.copyWithCount(1)).find(FluidStorage.ITEM);
                if (storage == null) continue;
                for (var view : storage) if (view.getAmount() > 0 && !view.isResourceBlank())
                    samples.add(new Sample(view.getResource(), item.getDamageValue()));
            }
        }
    }

    Predicate<FluidVariant> forHand(ItemStack held) {
        if (!checkWear) return this;
        int wear = held.getDamageValue();
        return fluid -> matches(fluid, wear);
    }

    @Override public boolean test(FluidVariant fluid) { return matches(fluid, -1); }

    private boolean matches(FluidVariant fluid, int wear) {
        if (fluid == null || fluid.isBlank()) return false;
        if (unrestricted) return true;
        if (tags != null) {
            if (tags.ids().isEmpty()) return false;
            if (!tags.matches(BuiltInRegistries.FLUID.wrapAsHolder(fluid.getFluid()))) return block;
            if (samples.isEmpty()) return !block;
        }
        // A nonempty list of invalid containers must never silently disable filtering.
        if (samples.isEmpty()) return false;
        for (Sample sample : samples) {
            if (wear >= 0 && sample.wear() >= 0 && wear != sample.wear()) continue;
            var example = sample.fluid();
            if (tags == null && (byMod ? !namespace(example).equals(namespace(fluid)) : example.getFluid() != fluid.getFluid())) continue;
            if (!checkDetails || example.getComponentsPatch().equals(fluid.getComponentsPatch())) return !block;
        }
        return block;
    }

    private static String namespace(FluidVariant fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getNamespace();
    }
}
