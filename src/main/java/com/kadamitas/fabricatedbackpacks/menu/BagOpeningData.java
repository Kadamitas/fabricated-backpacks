package com.kadamitas.fabricatedbackpacks.menu;

import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

public record BagOpeningData(ItemStack stack, int inventorySlot, BlockPos position, int source) {
    public static final int INVENTORY = 0, PLACED = 1, EQUIPPED = 2, LEASED = 3;
    public static final StreamCodec<RegistryFriendlyByteBuf, BagOpeningData> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, BagOpeningData::openingStack, ByteBufCodecs.VAR_INT, BagOpeningData::inventorySlot,
            BlockPos.STREAM_CODEC, BagOpeningData::position, ByteBufCodecs.VAR_INT, BagOpeningData::source, BagOpeningData::new);

    // Slot sync and BagSettings already send contents, upgrades and memory. Sending them in
    // the opening packet too can overflow Forge's 32,600-byte limit for nested backpacks.
    private ItemStack openingStack() {
        ItemStack result = new ItemStack(stack.getItem());
        for (var key : List.of(BagComponents.CONTENTS, BagComponents.UPGRADES)) {
            InventorySnapshot snapshot = stack.get(key);
            if (snapshot != null) result.set(key, new InventorySnapshot(snapshot.size(), List.of()));
        }
        if (stack.has(BagComponents.IDENTITY)) result.set(BagComponents.IDENTITY, stack.get(BagComponents.IDENTITY));
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null) result.set(DataComponents.CUSTOM_NAME, Component.literal(name.getString(256)));
        var settings = stack.getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY).copyTag();
        var initial = new CompoundTag();
        initial.putBoolean("keep_search", settings.getBooleanOr("keep_search", true));
        initial.putBoolean("keep_tab", settings.getBooleanOr("keep_tab", true));
        initial.putInt("last_tab", settings.getIntOr("last_tab", -1));
        String search = settings.getStringOr("last_search", "");
        initial.putString("last_search", search.substring(0, Math.min(120, search.length())));
        result.set(BagComponents.SETTINGS, CustomData.of(initial));
        return result;
    }
}
