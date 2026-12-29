package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.network.MenuAction;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;

/** Every page belongs to the currently open server menu, including pages opened from another page. */
abstract class BagPage extends Screen {
    static final int WIDTH = 304, HEIGHT = 220, MARGIN = 12, FULL = WIDTH - MARGIN * 2;
    static final int FOOTER = 188;
    final BackpackScreen bagScreen;
    final BackpackMenu menu;
    final Screen previous;
    int left, top;
    private CustomData lastSettings;
    private CompoundTag settings;

    BagPage(BackpackScreen parent, String title) { this(parent, parent, title); }
    BagPage(BagPage parent, String title) { this(parent.bagScreen, parent, title); }

    private BagPage(BackpackScreen bagScreen, Screen previous, String title) {
        super(Component.literal(title));
        this.bagScreen = bagScreen;
        this.menu = bagScreen.getMenu();
        this.previous = previous;
    }

    @Override protected final void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        buildPage();
        updatePage();
    }

    abstract void buildPage();
    void updatePage() {}
    void drawPage(GuiGraphicsExtractor g) {}
    boolean current() {
        return minecraft.player != null && minecraft.player.isAlive() && minecraft.player.containerMenu == menu;
    }
    final CompoundTag settings() {
        var value = menu.bag().stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (lastSettings != value) {
            lastSettings = value;
            settings = value.copyTag();
        }
        return settings;
    }
    @Override public final void tick() {
        if (!current()) minecraft.gui.setScreen(null);
        else updatePage();
    }
    @Override public void onClose() { minecraft.gui.setScreen(current() ? previous : null); }
    @Override public final boolean isPauseScreen() { return false; }
    @Override public final boolean isInGameUi() { return true; }
    final void backToBag() { minecraft.gui.setScreen(current() ? bagScreen : null); }
    final void menuButton(int id) { if (current()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }
    final void send(String action, int value, String text) {
        if (current()) ClientPlayNetworking.send(new MenuAction(menu.containerId, action, 0, value, text));
    }
    final BagButton button(String text, int x, int y, int w, Icon icon, Tone tone, Runnable action) {
        return addRenderableWidget(new BagButton(text, left + x, top + y, w, 20, icon, tone, action));
    }
    final BagButton choice(String title, String detail, int y, Icon icon, Runnable action) {
        return addRenderableWidget(new BagButton(title, left + MARGIN, top + y, FULL, 28, icon, Tone.PAPER, action))
                .left().detail(detail);
    }
    final EditBox field(String text, int x, int y, int w, String initial, int length, String help) {
        var box = addRenderableWidget(new EditBox(font, left + x, top + y, w, 18, Component.literal(text)));
        box.setMaxLength(length);
        box.setValue(initial);
        box.setHint(Component.literal(text));
        box.setTooltip(Tooltip.create(Component.literal(help)));
        return box;
    }
    final void back() {
        if (previous == bagScreen)
            button("Back to bag", MARGIN, FOOTER, FULL, Icon.PREVIOUS, Tone.DARK, this::onClose);
        else {
            button("Back", MARGIN, FOOTER, 136, Icon.PREVIOUS, Tone.DARK, this::onClose);
            button("Back to bag", 156, FOOTER, 136, Icon.BAG, Tone.TEAL, this::backToBag);
        }
    }
    final void pages(int page, int pages, java.util.function.IntConsumer select) {
        if (pages <= 1) {
            back();
            return;
        }
        button("Prev page", 12, FOOTER, 65, Icon.PREVIOUS, Tone.PAPER, () -> {
            select.accept(Math.floorMod(page - 1, pages));
            rebuildWidgets();
        });
        button("Next page", 80, FOOTER, 65, Icon.NEXT, Tone.PAPER, () -> {
            select.accept((page + 1) % pages);
            rebuildWidgets();
        });
        button(previous == bagScreen ? "Back to bag" : "Back", 156, FOOTER, 136, Icon.PREVIOUS, Tone.DARK, this::onClose);
        addRenderableWidget(new net.minecraft.client.gui.components.StringWidget(left + WIDTH - 51, top + 11, 39, 9,
                Component.literal((page + 1) + "/" + pages).withStyle(style -> style.withColor(BackpackStyle.TITLE_TEXT).withoutShadow()), font));
    }
    final void label(GuiGraphicsExtractor g, String text, int x, int y) {
        g.text(font, text, left + x, top + y, BackpackStyle.PANEL_TEXT, false);
    }
    final void centered(GuiGraphicsExtractor g, String text, int y) {
        label(g, text, (WIDTH - font.width(text)) / 2, y);
    }
    @Override public final void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        BackpackStyle.frame(g, left, top, WIDTH, HEIGHT, BackpackStyle.Surface.BODY);
        BackpackStyle.frame(g, left + 4, top + 4, WIDTH - 8, HEIGHT - 8, BackpackStyle.Surface.PANEL);
        BackpackStyle.frame(g, left + 4, top + 4, WIDTH - 8, 21, BackpackStyle.Surface.TITLE);
        g.text(font, font.plainSubstrByWidth(title.getString(), FULL - 21), left + 31, top + 11, BackpackStyle.TITLE_TEXT, false);
        g.fakeItem(menu.bag().stack(), left + MARGIN, top + 6);
        drawPage(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }
}
