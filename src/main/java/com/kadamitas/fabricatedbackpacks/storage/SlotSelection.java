package com.kadamitas.fabricatedbackpacks.storage;

import net.minecraft.nbt.CompoundTag;

import java.util.BitSet;

/** Bounded slot numbers from settings, including saves made with a larger inventory. */
public final class SlotSelection {
    private SlotSelection() {}

    public static BitSet read(CompoundTag settings, String key, int size) {
        var result = new BitSet(size);
        settings.getIntArray(key).ifPresent(slots -> {
            for (int slot : slots) if (slot >= 0 && slot < size) result.set(slot);
        });
        return result;
    }
}
