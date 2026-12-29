package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.browser.BrowserQuery;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.Arrays;
import java.util.stream.Collectors;

/** A menu-local search over physical slots. Timed tooltip text can change without an inventory write. */
final class StorageSearch {
    private String text = "";
    private BrowserQuery query;
    private boolean tooltips;
    private InventorySnapshot contents;
    private InventorySnapshot memory;
    private CustomData settings;
    private int reserved;
    private String mask = "";

    String mask(Minecraft client, BagInventory bag, String input) {
        if (input.isBlank()) return "";
        var stack = bag.stack();
        var current = stack.getOrDefault(BagComponents.CONTENTS, InventorySnapshot.EMPTY);
        var ghosts = stack.getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY);
        var preferences = stack.getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (!text.equals(input)) {
            text = input;
            query = BrowserQuery.parse(input);
            tooltips = query.terms().stream().anyMatch(term -> term.field() == BrowserQuery.Field.TOOLTIP);
        } else if (!tooltips && contents == current && memory == ghosts && settings == preferences
                && reserved == bag.reservedColumns()) {
            return mask;
        }
        contents = current;
        memory = ghosts;
        settings = preferences;
        reserved = bag.reservedColumns();
        char[] bits = new char[bag.getContainerSize()];
        Arrays.fill(bits, '0');
        for (int slot = 0; slot < bits.length; slot++) {
            ItemStack item = bag.getItem(slot);
            if (!item.isEmpty() && !bag.blocked(slot) && matches(client, item)) bits[slot] = '1';
        }
        for (var entry : ghosts.entries()) {
            int slot = entry.slot();
            if (slot >= 0 && slot < bits.length && bag.getItem(slot).isEmpty() && !bag.blocked(slot)
                    && matches(client, entry.create())) bits[slot] = '1';
        }
        mask = new String(bits);
        return mask;
    }

    private boolean matches(Minecraft client, ItemStack item) {
        var id = BuiltInRegistries.ITEM.getKey(item.getItem());
        String tooltip = tooltips ? item.getTooltipLines(Item.TooltipContext.of(client.level), client.player, TooltipFlag.NORMAL)
                .stream().map(Component::getString).collect(Collectors.joining(" ")) : "";
        return query.matches(new BrowserQuery.SearchText(
                item.getHoverName().getString() + " " + id, id.getNamespace(), tooltip));
    }
}
