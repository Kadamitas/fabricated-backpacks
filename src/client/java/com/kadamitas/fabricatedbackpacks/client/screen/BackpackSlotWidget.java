package com.kadamitas.fabricatedbackpacks.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

/** The native widget owns drag previews, focus, tooltips and narration. Fit large stored counts inside the cell. */
final class BackpackSlotWidget extends SlotWidget {
    private final boolean storage;
    private final boolean upgrade;
    private boolean preview;

    BackpackSlotWidget(Slot slot, Minecraft client, int width, int left, int top, boolean storage, boolean upgrade) {
        super(slot, client, width, left, top, (cell, stack) -> tooltip(client, stack));
        this.storage = storage;
        this.upgrade = upgrade;
    }

    private static Tooltip tooltip(Minecraft client, ItemStack stack) {
        var lines = new ArrayList<>(Screen.getTooltipFromItem(client, stack));
        if (stack.getCount() > stack.getMaxStackSize())
            lines.add(Component.literal("Stored: " + NumberFormat.getIntegerInstance(Locale.ROOT).format(stack.getCount())));
        return Tooltip.createForItem(lines, stack);
    }

    @Override public boolean isMouseOver(double x, double y) {
        if (!upgrade) return super.isMouseOver(x, y);
        // Adjacent rail cells are sixteen pixels apart, without the usual one-pixel border.
        return isActive() && x >= getX() + 1 && x < getX() + 17 && y >= getY() + 1 && y < getY() + 17;
    }

    @Override public void overrideItemToRender(ItemStack stack, String count) {
        preview = stack != null;
        super.overrideItemToRender(stack, count);
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        if (!storage || preview || !slot().isActive() || slot().getItem().getCount() <= 999) {
            super.extractWidgetRenderState(graphics);
            return;
        }
        ItemStack item = slot().getItem();
        int x = getX() + 1, y = getY() + 1;
        var font = minecraft.font;
        extractSlotHighlight(graphics, SLOT_HIGHLIGHT_BACK_SPRITE);
        graphics.item(item, x, y);
        graphics.itemDecorations(font, item.copyWithCount(1), x, y);
        String count = Integer.toString(item.getCount());
        float scale = Math.min(0.65f, 15f / Math.max(1, font.width(count)));
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 17, y + 17 - font.lineHeight * scale).scale(scale);
        graphics.text(font, count, -font.width(count), 0, 0xffffffff, true);
        graphics.pose().popMatrix();
        extractSlotHighlight(graphics, SLOT_HIGHLIGHT_FRONT_SPRITE);
    }
}
