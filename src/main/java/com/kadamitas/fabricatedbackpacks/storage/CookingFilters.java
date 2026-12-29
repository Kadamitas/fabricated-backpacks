package com.kadamitas.fabricatedbackpacks.storage;

import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig;
import net.minecraft.nbt.CompoundTag;

/** Fuel ghosts follow the input ghosts. Older inventories retain their original split. */
public record CookingFilters(int inputs, int fuel) {
    public static CookingFilters saved(CompoundTag tag) {
        return new CookingFilters(Math.clamp(tag.getIntOr("cooking_input_filter_slots", 8), 1, 32),
                Math.clamp(tag.getIntOr("cooking_fuel_filter_slots", 4), 1, 32));
    }

    public CookingFilters expand(UpgradeConfig.Cooking rules) {
        return new CookingFilters(Math.max(inputs, rules.inputFilters()), Math.max(fuel, rules.fuelFilters()));
    }

    public int size() { return inputs + fuel; }

    public int mapSlot(int slot, CookingFilters target) {
        if (slot < inputs) return slot < target.inputs ? slot : -1;
        int offset = slot - inputs;
        return offset < Math.min(fuel, target.fuel) ? target.inputs + offset : -1;
    }

    public void write(CompoundTag tag) {
        tag.putInt("cooking_input_filter_slots", inputs);
        tag.putInt("cooking_fuel_filter_slots", fuel);
    }
}
