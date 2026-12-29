package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.time.Duration;

/** Text is the primary affordance. A small glyph or item helps readers recognize the same action elsewhere. */
public final class BagButton extends Button {
    public enum Tone {
        PAPER(0xfff4ddb4, 0xfffff3d0, 0xffb48856, 0xff38261c, 0xff794324),
        GOLD(0xfff6be58, 0xffffdf8c, 0xffb86d22, 0xff382311, 0xff663916),
        TEAL(0xff22645f, 0xff4c9684, 0xff153d3b, 0xfffff7dd, 0xffa3f4d3),
        DARK(0xff56362b, 0xff89543d, 0xff2c1d19, 0xfffff2d4, 0xffffc766),
        DANGER(0xff8a322a, 0xffbf6047, 0xff581d19, 0xffffedcf, 0xffffcb8b),
        DISABLED(0xffb29e88, 0xffcbbba1, 0xff816e5e, 0xff4b4039, 0xff62554d);
        final int fill, light, dark, text, symbol;
        Tone(int fill, int light, int dark, int text, int symbol) {
            this.fill = fill;
            this.light = light;
            this.dark = dark;
            this.text = text;
            this.symbol = symbol;
        }
    }

    private Component caption;
    private Tone tone;
    private Icon icon;
    private ItemStack item = ItemStack.EMPTY;
    private String detail = "";
    private boolean leftAligned;

    BagButton(String label, int x, int y, int w, int h, Icon icon, Tone tone, Runnable action) {
        super(x, y, w, h, Component.literal(label), ignored -> action.run(), DEFAULT_NARRATION);
        this.icon = icon;
        this.tone = tone;
        setTooltipDelay(Duration.ofMillis(420));
    }

    public static BagButton control(Component text, int x, int y, int width, int height, Icon icon, Runnable action) {
        return new BagButton(text.getString(), x, y, width, height, icon, Tone.PAPER, action);
    }

    /** A short visible action can keep a longer, unambiguous name for narration. */
    public Component caption() { return caption == null ? getMessage() : caption; }
    public void describe(Component action, Component name, Component explanation, Icon icon, Tone tone) {
        caption = action;
        setMessage(name);
        this.icon = icon;
        this.tone = tone;
        setTooltip(Tooltip.create(explanation));
    }

    BagButton hint(String help) {
        setTooltip(help == null || help.isBlank() ? null : Tooltip.create(Component.literal(help)));
        return this;
    }
    BagButton left() { leftAligned = true; return this; }
    BagButton item(ItemStack value) { item = value; return this; }
    BagButton detail(String value) { detail = value; return this; }
    BagButton icon(Icon value) { icon = value; return this; }
    BagButton tone(Tone value) { tone = value; return this; }
    BagButton label(String value) {
        if (!getMessage().getString().equals(value)) setMessage(Component.literal(value));
        return this;
    }

    @Override protected MutableComponent createNarrationMessage() {
        var message = super.createNarrationMessage();
        return detail.isEmpty() ? message : message.append(". " + detail);
    }

    @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        var colors = active ? tone : Tone.DISABLED;
        boolean hot = active && (isHovered() || isFocused());
        int w = getWidth(), h = getHeight(), x = getX(), y = getY();
        BackpackStyle.bevel(graphics, x, y, w, h, colors.fill, colors.light, colors.dark, 0xff332018);
        if (hot) {
            graphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0x20ffffff);
            graphics.outline(x, y, w, h, 0xfffff9dd);
            graphics.outline(x + 1, y + 1, w - 2, h - 2, 0xff422b22);
        }

        int iconSize = !item.isEmpty() ? 16 : icon == null ? 0 : icon.size();
        int textWidth = font.width(caption());
        int padding = w < 64 ? 2 : 3;
        if (!leftAligned && textWidth + iconSize + 2 + 2 * padding > w) iconSize = 0;
        int gutter = iconSize == 0 ? 0 : iconSize + (leftAligned ? 6 : 2);
        int start = x + (leftAligned ? 6 : Math.max(padding, (w - textWidth - gutter) / 2));
        if (iconSize > 0) {
            int iconY = y + (h - iconSize) / 2;
            if (item.isEmpty()) icon.paint(graphics, start, iconY, colors.symbol);
            else graphics.fakeItem(item, start, iconY);
        }
        int textX = start + gutter;
        int textY = y + (h - font.lineHeight) / 2 + 1 - (detail.isEmpty() ? 0 : 5);
        int limit = Math.max(1, x + w - padding - textX);
        graphics.text(font, BackpackStyle.fit(caption(), font, limit, textWidth), textX, textY, colors.text, false);
        if (!detail.isEmpty())
            graphics.text(font, font.plainSubstrByWidth(detail, limit), textX, textY + 10, colors.symbol, false);
    }
}
