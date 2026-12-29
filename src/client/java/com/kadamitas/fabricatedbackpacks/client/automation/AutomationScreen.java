package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** The engine, its side controls and conduit settings share a header and native menu actions. */
abstract class AutomationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    AutomationScreen(M menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title, width, height);
    }

    protected static final ConduitKind[] RESOURCES = ConduitKind.values();
    protected static final Direction[] FACES = Direction.values();

    protected final BagButton action(int x, int y, int width, Runnable press) {
        return addRenderableWidget(BagButton.control(Component.empty(), leftPos + x, topPos + y, width, 20, null, press));
    }

    protected static Component resource(ConduitKind kind) {
        return text("label." + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    protected final void centered(GuiGraphicsExtractor g, Component line, int x, int y, int available) {
        centered(g, line, x, y, available, BackpackStyle.PANEL_TEXT);
    }

    protected final void centered(GuiGraphicsExtractor g, Component line, int x, int y, int available, int color) {
        var label = BackpackStyle.fit(line, font, available);
        g.text(font, label, leftPos + x - font.width(label) / 2, topPos + y, color, false);
    }

    protected final void click(int action) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    protected static Component text(String key, Object... arguments) {
        return Component.translatable("automation.fabricated_backpacks." + key, arguments);
    }

    protected static Component faceName(Direction face) { return text("face." + face.getName()); }

    protected final void setWrappedTooltip(GuiGraphicsExtractor graphics, Component message, int mouseX, int mouseY) {
        int maxWidth = Math.clamp(width - 24, 1, 260);
        graphics.setTooltipForNextFrame(font, font.split(message, maxWidth), mouseX, mouseY);
    }

    protected Component headerTooltip() { return title; }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        BackpackStyle.frame(g, leftPos, topPos, imageWidth, imageHeight, BackpackStyle.Surface.BODY);
        BackpackStyle.frame(g, leftPos + 3, topPos + 3, imageWidth - 6, 13, BackpackStyle.Surface.TITLE);
        if (isHovering(3, 3, imageWidth - 6, 13, mouseX, mouseY))
            setWrappedTooltip(g, headerTooltip(), mouseX, mouseY);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int titleWidth = imageWidth - 16;
        var line = BackpackStyle.fit(title, font, titleWidth);
        FormattedCharSequence visible = sink -> line.accept((index, style, codePoint) ->
                sink.accept(index, style.withoutShadow(), codePoint));
        // Clip glyph overhang while preserving the full title for narration.
        g.enableScissor(8, 4, 8 + titleWidth, 16);
        try {
            g.text(font, visible, 8, 6, BackpackStyle.TITLE_TEXT, false);
        } finally {
            g.disableScissor();
        }
    }
}
