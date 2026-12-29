package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.item.BackpackDisplay;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A view of the open bag. Clicks select a physical spot and never pick up a stack. */
final class FrontPocketScreen extends BagPage {
    private static final int ROWS = 3;
    private final List<Spot> spots = new ArrayList<>();
    private final int columns, size, perPage, pages;
    private int page, choice;
    private EditBox slot;
    private BagButton apply;
    private InventorySnapshot memory;

    FrontPocketScreen(BagPage parent) {
        super(parent, "Decorate my bag");
        columns = menu.bag().columns();
        size = menu.bag().getContainerSize();
        perPage = columns * ROWS;
        pages = Math.ceilDiv(size, perPage);
        choice = Math.clamp(showing() + 1, 0, size);
        page = pageOf(choice);
    }

    private int showing() { return settings().getIntOr("display_slot", -1); }
    private int pageOf(int number) { return Math.max(0, number - 1) / perPage; }

    @Override void buildPage() {
        spots.clear();
        int start = page * perPage;
        for (int i = 0; i < perPage && start + i < size; i++) {
            int x = left + (WIDTH - columns * 18) / 2 + i % columns * 18;
            spots.add(new Spot(start + i, x, top + 43 + i / columns * 18));
        }
        if (pages > 1) {
            arrow(14, "Previous spots", Icon.PREVIOUS, -1);
            arrow(268, "Next spots", Icon.NEXT, 1);
        }
        button("−", 42, 120, 23, null, Tone.PAPER, () -> change(-1)).hint("Previous spot");
        slot = field("Spot", 70, 121, 41, choice < 0 ? "" : Integer.toString(choice), 4,
                "Choose 1 to " + size + " from left to right. Use 0 to hide the picture.");
        slot.setResponder(value -> choice = value.matches("[0-9]{1,4}") ? Integer.parseInt(value) : -1);
        button("+", 116, 120, 23, null, Tone.PAPER, () -> change(1)).hint("Next spot");
        apply = button("Show item", 144, 120, 87, null, Tone.TEAL, () -> select(choice))
                .hint("Show the item from the spot you typed. The item stays in your bag.");
        button("Hide", 236, 120, 56, null, Tone.DARK, () -> select(0));
        button("Turn", 12, 145, 84, Icon.REPEAT, Tone.PAPER, () -> send("display_rotation", 0, "")).hint("Turn the item 45 degrees.");
        button("Pull out", 101, 145, 92, Icon.PLUS, Tone.PAPER, () -> send("display_depth", 1, "")).hint("Move the item a tiny bit away from the bag.");
        button("Push in", 198, 145, 94, Icon.MINUS, Tone.PAPER, () -> send("display_depth", -1, "")).hint("Move the item a tiny bit into the pocket.");
        back();
    }

    private void arrow(int x, String label, Icon icon, int delta) {
        addRenderableWidget(new BackpackIconButton(left + x, top + 59, 22, 22, Component.literal(label), icon, () -> {
            page = Math.floorMod(page + delta, pages);
            rebuildWidgets();
        }));
    }

    private void select(int number) {
        if (number < 0 || number > size) return;
        preview(number);
        send("display_slot", number - 1, "");
    }

    private void change(int delta) { preview(Math.clamp(choice + delta, 0, size)); }
    private void preview(int number) {
        slot.setValue(Integer.toString(number));
        if (number > 0 && pageOf(number) != page) {
            page = pageOf(number);
            rebuildWidgets();
        }
    }

    @Override void updatePage() {
        apply.active = choice >= 0 && choice <= size;
        var saved = menu.bag().stack().getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY);
        for (var spot : spots) spot.refresh(memory != saved);
        memory = saved;
    }

    @Override void drawPage(GuiGraphicsExtractor g) {
        label(g, "Click an item to show it on your bag.", 12, 31);
        if (pages > 1) label(g, (page + 1) + "/" + pages, 263, 31);
        int current = showing();
        for (var spot : spots) spot.draw(g, spot.index == current);
        if (choice > 0 && choice <= size) {
            var stored = menu.bag().getItem(choice - 1);
            var item = BackpackDisplay.displayItem(menu.bag().stack(), choice - 1, stored);
            if (!item.isEmpty()) g.fakeItem(item, left + 12, top + 100);
            String name = item.isEmpty() ? "This spot is empty"
                    : (stored.isEmpty() ? "Saved spot: " : "") + item.getHoverName().getString();
            label(g, font.plainSubstrByWidth(name, 256), 34, 104);
        } else label(g, choice == 0 ? "The item stays in your bag." : "Choose a spot from 1 to " + size + ".", 12, 104);
        label(g, "Spot", 12, 126);
        centered(g, (current < 0 ? "Hidden" : "Showing spot " + (current + 1)) + "   •   " + settings().getIntOr("display_rotation", 0)
                + "°   •   Depth " + settings().getIntOr("display_depth", 0), 172);
    }

    private final class Spot {
        final int index;
        final BackpackIconButton button;
        ItemStack source;
        boolean saved;

        Spot(int index, int x, int y) {
            this.index = index;
            button = addRenderableWidget(new BackpackIconButton(x, y, 18, 18, Component.empty(), Icon.GENERIC,
                    () -> select(index + 1)).setEmbedded(true));
        }

        void refresh(boolean memoryChanged) {
            var stored = menu.bag().getItem(index);
            if (stored == source && saved == stored.isEmpty() && !memoryChanged) return;
            source = stored;
            saved = stored.isEmpty();
            var item = BackpackDisplay.displayItem(menu.bag().stack(), index, stored);
            button.setVisible(!item.isEmpty());
            if (!item.isEmpty()) {
                button.setItem(item);
                button.setMessage(Component.literal(stored.isEmpty() ? "Show saved " : "Show ")
                        .append(item.getHoverName()).append(" from spot " + (index + 1)));
            }
        }

        void draw(GuiGraphicsExtractor g, boolean selected) {
            int x = button.getX(), y = button.getY();
            BackpackStyle.slot(g, x + 1, y + 1, button.isVisible() && saved);
            if (button.isVisible() && (button.isHovered() || button.isFocused())) g.outline(x, y, 18, 18, 0xFFFFFFFF);
            else if (selected) g.outline(x, y, 18, 18, 0xFFFFCC4A);
        }
    }
}
