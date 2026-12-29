package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.menu.EquipmentMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import static com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle.Surface;

public final class EquipmentScreen extends AbstractContainerScreen<EquipmentMenu> {
    public EquipmentScreen(EquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 190);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(new BagButton("Done", leftPos + 7, topPos + 164, 162, 20,
                null, BagButton.Tone.TEAL, this::onClose));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        BackpackStyle.frame(g, leftPos, topPos, imageWidth, imageHeight, Surface.BODY);
        BackpackStyle.frame(g, leftPos + 4, topPos + 4, 168, 16, Surface.TITLE);
        BackpackStyle.frame(g, leftPos + 4, topPos + 20, 168, 62, Surface.PANEL);
        for (var slot : menu.slots) BackpackStyle.slot(g, leftPos + slot.x, topPos + slot.y, false);
        if (!menu.getSlot(0).hasItem()) {
            Icon.BAG.paint(g, leftPos + 84, topPos + 39, 0xffffdf94);
            Icon.NEXT.paint(g, leftPos + 66, topPos + 39, BackpackStyle.TITLE_TEXT);
            Icon.PREVIOUS.paint(g, leftPos + 102, topPos + 39, BackpackStyle.TITLE_TEXT);
        }
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        centered(g, title, 8);
        centered(g, Component.translatable(menu.getSlot(0).hasItem()
                ? "screen.fabricated_backpacks.wearing" : "screen.fabricated_backpacks.put_on"), 24);
        centered(g, Component.translatable("screen.fabricated_backpacks.armor_kept"), 56);
        g.text(font, "Your items", 8, 70, BackpackStyle.PANEL_TEXT, false);
    }

    private void centered(GuiGraphicsExtractor g, Component label, int y) {
        g.text(font, label, (imageWidth - font.width(label)) / 2, y, BackpackStyle.PANEL_TEXT, false);
    }
}
