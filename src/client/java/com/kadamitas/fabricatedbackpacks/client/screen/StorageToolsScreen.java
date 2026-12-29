package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

public final class StorageToolsScreen extends BagPage {
    private BagButton order;
    StorageToolsScreen(BagPage parent) { super(parent, "Organize my bag"); }

    @Override void buildPage() {
        order = button("Sort by", 12, 30, FULL, Icon.SORT, Tone.TEAL, () -> menuButton(10))
                .hint("Change what the Sort button on your bag does.");
        String[] labels = {"Name", "Most first", "Mod", "Tag"};
        String[] hints = {"A to Z", "Big stacks first", "Group by the mod that adds the item", "Group by Minecraft item tags"};
        int[] actions = {0, 3, 4, 5};
        for (int i = 0; i < labels.length; i++) {
            int action = actions[i];
            button(labels[i], 12 + i * 71, 53, 67, null, Tone.PAPER, () -> {
                menuButton(action);
                backToBag();
            }).hint("Sort now. " + hints[i] + ".");
        }
        button("Pick spots", 12, 91, 90, Icon.MEMORY, Tone.TEAL, () -> edit(BackpackMenu.REMEMBER_SPOTS))
                .hint("Click an item in your bag to save its spot. Right-click to forget it.");
        button("Save filled", 106, 91, 92, null, Tone.PAPER, () -> menuButton(6))
                .hint("Save a spot for every item in the bag.");
        button("Forget all", 202, 91, 90, null, Tone.PAPER, () -> menuButton(7))
                .hint("Forget every saved spot. Your items stay in your bag.");
        button("Pin spots", 12, 130, 90, Icon.PLUS, Tone.TEAL, () -> edit(BackpackMenu.PIN_SPOTS))
                .hint("Click a spot to pin it. Click again to unpin it.");
        button("Pin all", 106, 130, 92, null, Tone.PAPER, () -> menuButton(8))
                .hint("Keep everything in place when you sort or take items out in bulk.");
        button("Unpin all", 202, 130, 90, null, Tone.PAPER, () -> menuButton(9))
                .hint("Let sorting move every spot again. This keeps saved spots.");
        button("Change pin color", 12, 157, FULL, Icon.SETTINGS, Tone.PAPER,
                () -> minecraft.gui.setScreen(new PinColor(this)));
        back();
    }
    private void edit(int mode) {
        menuButton(mode);
        backToBag();
    }
    static String orderName(String key) {
        return switch (key) {
            case "count" -> "Most first";
            case "mod" -> "Mod";
            case "tags" -> "Tag";
            default -> "Name";
        };
    }
    @Override void updatePage() {
        order.label("Sort button  •  " + orderName(settings().getStringOr("sort_order", "name")) + "   (change)");
    }
    @Override void drawPage(GuiGraphicsExtractor g) {
        label(g, "Save spots for the same item next time", 12, 79);
        label(g, "Pin spots to keep them still when sorting", 12, 118);
    }

    private static final class PinColor extends BagPage {
        private EditBox color;
        private BagButton apply;
        PinColor(BagPage parent) { super(parent, "Pin color"); }

        @Override void buildPage() {
            String[] labels = {"Gold", "Green", "Blue", "Pink"};
            String[] colors = {"#DB8C39", "#9AE86A", "#63D6FF", "#FF94BD"};
            for (int i = 0; i < colors.length; i++) {
                String value = colors[i];
                button(labels[i], 12 + i * 71, 61, 67, null, Tone.PAPER, () -> {
                    color.setValue(value);
                    apply();
                });
            }
            color = field("Custom color", 12, 110, 148, "#%06X".formatted(settings().getIntOr("no_sort_color", 0xdb8c39) & 0xffffff),
                    7, "Use six color digits, like #DB8C39.");
            apply = button("Use color", 166, 109, 126, null, Tone.TEAL, this::apply);
            back();
        }
        private void apply() { send("no_sort_color", 0, color.getValue()); }
        @Override void updatePage() { apply.active = color.getValue().matches("#?[0-9a-fA-F]{6}"); }
        @Override void drawPage(GuiGraphicsExtractor g) {
            label(g, "Pick a color for pinned spots.", 12, 36);
            label(g, "Or enter a color code", 12, 96);
            BackpackStyle.slot(g, left + 13, top + 148, false);
            g.outline(left + 12, top + 147, 18, 18, 0xff000000 | settings().getIntOr("no_sort_color", 0xdb8c39));
            label(g, apply.active ? "Current pin color" : "Use six digits like #DB8C39.", 40, 153);
        }
    }
}
