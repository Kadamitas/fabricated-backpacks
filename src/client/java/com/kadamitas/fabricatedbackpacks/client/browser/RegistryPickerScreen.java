package com.kadamitas.fabricatedbackpacks.client.browser;

import com.mojang.blaze3d.platform.InputConstants;
import com.kadamitas.fabricatedbackpacks.browser.BrowserQuery;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import net.minecraft.client.gui.components.Button;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A registry picker only: selecting an entry never grants an item or transfers a resource. */
public final class RegistryPickerScreen extends Screen {
    enum Kind { ITEM, FLUID }
    private final Screen previous;
    private final Kind kind;
    private final BooleanSupplier live;
    private final Consumer<Identifier> selected;
    private final List<EntryButton> entries = new ArrayList<>();
    private EditBox search;
    private Button previousPage, nextPage;
    private final int ghostSlot;
    private List<Identifier> matches = List.of();
    private String query = "";
    private int left, top, panelWidth, panelHeight, columns, rows, gridX, gridY, page;
    private int cellWidth, cellHeight;
    private boolean showNames;
    private Object seenIndex;
    private long seenVersion = -1;
    private boolean invalidQuery;

    RegistryPickerScreen(Screen previous, Kind kind, BooleanSupplier live, Consumer<Identifier> selected, int ghostSlot) {
        super(text(kind == Kind.ITEM ? "picker.item" : "picker.fluid"));
        this.previous = Objects.requireNonNull(previous);
        this.kind = Objects.requireNonNull(kind);
        this.live = Objects.requireNonNull(live);
        this.ghostSlot = ghostSlot;
        this.selected = Objects.requireNonNull(selected);
    }

    void beginIndex(Minecraft client) {
        if (kind == Kind.ITEM) RecipeBrowserClient.index().begin(client);
        else RecipeBrowserClient.fluids().begin(client);
    }

    @Override protected void init() {
        panelWidth = Math.min(284, width - 12);
        panelHeight = Math.min(242, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        gridY = top + 62;
        entries.clear();
        addRenderableWidget(BagButton.control(text("picker.back"), left + panelWidth - 56, top + 4, 51, 18, Icon.PREVIOUS, this::onClose));
        if (ghostSlot >= 0)
            addRenderableWidget(BagButton.control(Component.literal("Recipes"), left + panelWidth - 118, top + 4, 60, 18,
                    Icon.BOOK, () -> { if (validContext()) RecipeBrowserClient.openForGhost(previous, ghostSlot); }));
        Component help = Component.translatable("browser.fabricated_backpacks.search_hint");
        search = addRenderableWidget(new EditBox(font, left + 46, top + 27, panelWidth - 54, 18, help));
        search.setMaxLength(BrowserQuery.MAX_LENGTH);
        search.setHint(text(kind == Kind.ITEM ? "picker.search_items" : "picker.search_fluids"));
        search.setTooltip(Tooltip.create(help));
        search.setValue(query);
        search.setResponder(value -> { query = value; page = 0; refreshEntries(); });
        previousPage = addRenderableWidget(BagButton.control(text("picker.previous"), left + 8, top + panelHeight - 24, 86, 18,
                Icon.PREVIOUS, () -> { page--; refreshEntries(); }));
        nextPage = addRenderableWidget(BagButton.control(text("picker.next"), left + panelWidth - 94, top + panelHeight - 24, 86, 18,
                Icon.NEXT, () -> { page++; refreshEntries(); }));
        refreshEntries();
        setFocused(search);
        search.setFocused(true);
    }

    @Override public void tick() {
        if (!validContext()) { minecraft.gui.setScreen(null); return; }
        beginIndex(minecraft);
        Object index = kind == Kind.ITEM ? RecipeBrowserClient.index() : RecipeBrowserClient.fluids();
        long version = kind == Kind.ITEM ? RecipeBrowserClient.index().version() : RecipeBrowserClient.fluids().version();
        if (index != seenIndex || version != seenVersion) {
            seenIndex = index;
            seenVersion = version;
            refreshEntries();
        }
    }

    private boolean validContext() {
        return minecraft != null && minecraft.player != null && minecraft.level != null && minecraft.getConnection() != null
                && minecraft.player.isAlive() && live.getAsBoolean();
    }

    @Override public void onClose() { minecraft.gui.setScreen(validContext() ? previous : null); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean isInGameUi() { return true; }

    private void choose(Identifier id) {
        if (validContext()) selected.accept(id);
        onClose();
    }

    private void refreshEntries() {
        if (search == null || previousPage == null || nextPage == null) return;
        for (EntryButton entry : entries) removeWidget(entry);
        entries.clear();
        invalidQuery = false;
        try {
            matches = kind == Kind.ITEM ? RecipeBrowserClient.index().search(query).stream().map(BrowserClientIndex.BrowserItem::id).toList()
                    : RecipeBrowserClient.fluids().search(query).stream().map(BrowserFluidIndex.Entry::id).toList();
        } catch (IllegalArgumentException invalid) {
            matches = List.of();
            invalidQuery = true;
        }
        // Keep large item lists compact, then show names when a search or the liquid list is short.
        int namedRows = Math.max(1, (panelHeight - 92) / 25);
        showNames = kind == Kind.FLUID || matches.size() <= namedRows * 2;
        cellHeight = showNames ? 25 : 18;
        columns = showNames ? matches.size() <= namedRows ? 1 : 2 : Math.max(1, (panelWidth - 16) / 18);
        cellWidth = showNames ? (panelWidth - 16) / columns : 18;
        rows = Math.max(1, (panelHeight - 92) / cellHeight);
        gridX = left + (panelWidth - columns * cellWidth) / 2;
        int perPage = columns * rows;
        int pages = Math.ceilDiv(matches.size(), perPage);
        page = Math.clamp(page, 0, Math.max(0, pages - 1));
        int start = page * perPage;
        for (int index = start; index < Math.min(matches.size(), start + perPage); index++) {
            int cell = index - start;
            entries.add(addRenderableWidget(new EntryButton(gridX + cell % columns * cellWidth,
                    gridY + cell / columns * cellHeight, matches.get(index))));
        }
        previousPage.visible = pages > 1;
        nextPage.visible = pages > 1;
        previousPage.active = page > 0;
        nextPage.active = page + 1 < pages;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX >= gridX && mouseX < gridX + columns * cellWidth && mouseY >= gridY
                && mouseY < gridY + rows * cellHeight && vertical != 0) {
            page += vertical > 0 ? -1 : 1;
            refreshEntries();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            setFocused(search); search.setFocused(true); return true;
        }
        return super.keyPressed(event);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xC011171D);
        BackpackStyle.frame(graphics, left, top, panelWidth, panelHeight, BackpackStyle.Surface.BODY);
        BackpackStyle.frame(graphics, left + 3, top + 3, panelWidth - 6, 20, BackpackStyle.Surface.TITLE);
        graphics.text(font, title, left + 8, top + 9, BackpackStyle.TITLE_TEXT, false);
        graphics.text(font, text("picker.find"), left + 8, top + 32, BackpackStyle.TEXT, false);
        graphics.text(font, text("picker.help"), left + 8, top + 49, BackpackStyle.TEXT, false);
        int pages = Math.ceilDiv(matches.size(), columns * rows);
        String position = pages <= 1 ? "" : (page + 1) + " / " + pages;
        graphics.text(font, position, left + (panelWidth - font.width(position)) / 2,
                top + panelHeight - 19, BackpackStyle.TEXT, false);
        if (matches.isEmpty()) {
            boolean building = kind == Kind.ITEM ? RecipeBrowserClient.index().itemsBuilding() : RecipeBrowserClient.fluids().building();
            Component message = invalidQuery ? Component.translatable("browser.fabricated_backpacks.query_too_complex")
                    : text(building ? "picker.loading" : "picker.empty");
            graphics.textWithWordWrap(font, message, left + 10, gridY + 5, panelWidth - 20, BackpackStyle.TEXT, false);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private final class EntryButton extends AbstractButton {
        private final Identifier id;
        private final ItemStack item;
        private final List<Component> tooltip;

        EntryButton(int x, int y, Identifier id) {
            super(x, y, showNames ? cellWidth - 1 : 18, showNames ? cellHeight - 2 : 18, kind == Kind.ITEM ? RecipeBrowserClient.index().item(id).getHoverName() : FluidPresentation.name(id));
            this.id = id;
            item = kind == Kind.ITEM ? RecipeBrowserClient.index().item(id) : ItemStack.EMPTY;
            if (kind == Kind.FLUID) tooltip = FluidPresentation.tooltip(id);
            else {
                var lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, item));
                if (lines.stream().noneMatch(line -> line.getString().equals(id.toString())))
                    lines.add(Component.literal(id.toString()).withStyle(ChatFormatting.DARK_GRAY));
                tooltip = List.copyOf(lines);
            }
            var fullTooltip = Component.empty();
            for (var line : tooltip) {
                if (!fullTooltip.getSiblings().isEmpty()) fullTooltip.append("\n");
                fullTooltip.append(line);
            }
            setTooltip(Tooltip.create(fullTooltip));
        }

        @Override public void onPress(InputWithModifiers input) { choose(id); }

        @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX() + (showNames ? 5 : 1);
            int y = getY() + (getHeight() - 16) / 2;
            if (showNames) {
                BackpackStyle.frame(graphics, getX(), getY(), getWidth(), getHeight(), BackpackStyle.Surface.PANEL);
                graphics.text(font, BackpackStyle.fit(getMessage(), font, getWidth() - 31),
                        x + 21, getY() + 8, BackpackStyle.PANEL_TEXT, false);
            }
            BackpackStyle.slot(graphics, x, y, true);
            graphics.enableScissor(x, y, x + 16, y + 16);
            try {
                if (kind == Kind.ITEM) graphics.fakeItem(item, x, y);
                else FluidPresentation.draw(graphics, id, x, y);
            } finally { graphics.disableScissor(); }
            if (isHovered() || isFocused()) graphics.outline(getX(), getY(), getWidth(), getHeight(), 0xFFFFF3CC);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput narration) { defaultButtonNarrationText(narration); }
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("automation.fabricated_backpacks." + key, arguments);
    }
}
