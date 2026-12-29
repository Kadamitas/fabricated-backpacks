package com.kadamitas.fabricatedbackpacks.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.client.mixin.ContainerScreenAccess;
import com.kadamitas.fabricatedbackpacks.network.MenuAction;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.domain.BackpackLayout;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;

public final class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    // Vanilla permits at most 128 changed-slot hashes per click packet. Leave room
    // for the backpack item and component-bearing slots that accompany a drag.
    private static final int MAX_DRAG_SLOTS = 120;
    private EditBox search;
    private BagButton findButton, sortButton, putIn, takeOut, done;
    private Button previousPage, nextPage;
    private StringWidget backpackHeading, noResults;
    private String query = "";
    private int upgradePage;
    private ViewState view;
    private List<InstalledUpgrade> displayedUpgrades = List.of();
    private int requestedRows = -1;
    private int contentWidth, contentHeight;
    private int sidebarWidth;
    private boolean searchExpanded;
    private UpgradePanel panel;
    private UpgradePanel.Pages panelPages = new UpgradePanel.Pages();
    private final Map<Integer, Button> upgradeTabs = new HashMap<>();
    private final Map<Integer, net.minecraft.world.entity.LivingEntity> capturedPreviews = new HashMap<>();
    private final ItemStack sampleItem = new ItemStack(net.minecraft.world.item.Items.APPLE);
    private CustomData observedSettings = CustomData.EMPTY;
    private ListTag captures = new ListTag();
    private int[] noSort = new int[0];
    private int noSortColor;
    private boolean customClick;
    private boolean cancelNextRelease;
    private boolean searchInitialized;
    private String sentQuery = "";
    private int searchDebounce;
    private String sentMask = "";
    private final StorageSearch storageSearch = new StorageSearch();
    private CustomData slotSettings;
    private CustomData controlSettings;
    private int shownEditMode;
    private static final int BAR = BackpackLayout.TOOLBAR_HEIGHT;

    public BackpackScreen(BackpackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, preferredWidth(menu), menu.imageHeight());
    }

    private static int preferredWidth(BackpackMenu menu) {
        return menu.layout().tabX() + Math.max(122, menu.panelWidth() + 22);
    }

    /** The actual bounds can change after a resize or a server-synchronized upgrade swap. */
    public ScreenRectangle contentBounds() {
        return new ScreenRectangle(leftPos, topPos, contentWidth, contentHeight);
    }

    @Override protected void init() {
        boolean focusSearch = search != null && search.isFocused();
        cancelQuickCraft();
        super.init();
        upgradeTabs.clear();
        int slots = menu.bag().upgrades().getContainerSize();
        int railSize = slots > 10 ? 9 : 10;
        int railPages = Math.max(1, Math.ceilDiv(slots, railSize));
        upgradePage = Math.clamp(upgradePage, 0, railPages - 1);
        displayedUpgrades = menu.bag().installedUpgrades();
        var upgrades = displayedUpgrades.stream().filter(it -> it.slot() / railSize == upgradePage).toList();
        int tabX = menu.layout().tabX();
        contentWidth = Math.min(width - 4, preferredWidth(menu));
        sidebarWidth = contentWidth - tabX;
        contentHeight = Math.max(menu.imageHeight(), Math.min(height - 8, BAR + Math.max(184, 24 + upgrades.size() * 19)));
        leftPos = (width - contentWidth) / 2;
        topPos = (height - contentHeight) / 2;
        menu.setUpgradeWindow(upgradePage * railSize, railSize);
        if (!searchInitialized) {
            var initial = menu.preferences();
            query = initial.getBooleanOr("keep_search", true) ? initial.getStringOr("last_search", "") : "";
            searchInitialized = true;
            sentQuery = query;
            searchExpanded = !query.isBlank();
        }
        addToolbar();
        addStorageHeader(focusSearch);
        addItemActions();
        if (railPages > 1) icon("More upgrades " + (upgradePage + 1) + "/" + railPages,
                4, menu.layout().upgradeSlotY(railSize - 1) + 18, 16, Icon.NEXT,
                () -> { upgradePage = (upgradePage + 1) % railPages; rebuildWidgets(); });
        int offset = sidebarWidth >= 110 && upgrades.size() > 1 ? 22 : 0;
        panel = menu.selected().map(installed -> new UpgradePanel(this, installed, panelPages,
                tabX + offset, BAR, sidebarWidth - offset, contentHeight - BAR)).orElse(null);
        addUpgrades(upgrades, offset);
        if (panel != null) panel.addWidgets();
        layoutInventory();
        view = viewState();
        controlSettings = null;
        refreshStorageView(true);
        refreshControls();
        requestRows();
    }

    private void addToolbar() {
        int extra = (contentWidth - 4 - 4 * 2 - (42 + 42 + 61 + 64 + 43)) / 5;
        int x = 2;
        findButton = button("Find", x, 2, 42 + extra, 20, Icon.SEARCH, Tone.PAPER, this::toggleSearch);
        x += findButton.getWidth() + 2;
        sortButton = button("Sort", x, 2, 42 + extra, 20, Icon.SORT, Tone.PAPER, this::sort);
        x += sortButton.getWidth() + 2;
        x += button("Recipes", x, 2, 61 + extra, 20, Icon.BOOK, Tone.PAPER, this::openBrowser)
                .hint("Look up items and how to make them.").getWidth() + 2;
        x += button("Settings", x, 2, 64 + extra, 20, Icon.GEAR, Tone.PAPER, () -> minecraft.gui.setScreen(new BackpackSettingsScreen(this)))
                .hint("Name, organize, decorate, wear or share your bag.").getWidth() + 2;
        button("Help", x, 2, contentWidth - x - 2, 20, Icon.HELP, Tone.GOLD,
                () -> minecraft.gui.setScreen(new BackpackHelpScreen(this))).hint("How to pack items, wear a bag and use upgrades.");
    }

    private void addStorageHeader(boolean focusSearch) {
        int x = menu.storageX();
        boolean pages = menu.bag().rows() > menu.visibleRows();
        int headerWidth = menu.storageWidth() - 16 - (pages ? 63 : 0);
        previousPage = nextPage = null;
        if (pages) {
            int end = menu.layout().tabX() - 6;
            previousPage = icon("Previous page", end - 59, BAR + 3, 16, Icon.PREVIOUS,
                    () -> menuButton(BackpackMenu.PREVIOUS_PAGE));
            nextPage = icon("Next page", end - 16, BAR + 3, 16, Icon.NEXT, () -> menuButton(1));
        }
        backpackHeading = heading(menu.bag().stack().getHoverName(), x, BAR + 7, headerWidth, BackpackStyle.TITLE_TEXT);
        noResults = heading(Component.literal("No matches. Try a shorter name."), x, menu.storageY() + 5,
                menu.storageWidth() - 16, 0xfffff2ce);
        search = addRenderableWidget(new EditBox(font, leftPos + x - 1, topPos + BAR + 3, headerWidth + 2, 16,
                Component.translatable("screen.fabricated_backpacks.search")));
        search.setMaxLength(120);
        search.setValue(query);
        search.setHint(Component.literal("Type an item name"));
        search.setTooltip(Tooltip.create(Component.translatable("screen.fabricated_backpacks.search_hint")));
        search.setTooltipDelay(java.time.Duration.ofMillis(650));
        search.setResponder(value -> {
            query = value;
            searchDebounce = 5;
            refreshStorageView(false);
        });
        showSearch(focusSearch && searchExpanded);
    }

    private void addItemActions() {
        int bar = menu.layout().inventoryTitleY() + 2;
        int end = menu.layout().tabX() - 6;
        putIn = button("Put in", end - 109, bar, 48, 19, Icon.TRANSFER_UP, Tone.TEAL, () -> moveItems(true))
                .hint("Pack several items. Shift-click to pack all. Your hotbar stays put.");
        takeOut = button("Take out", end - 59, bar, 59, 19, Icon.TRANSFER_DOWN, Tone.TEAL, () -> moveItems(false))
                .hint("Take several items. Shift-click to take all that fit.");
        done = button("Done", end - 43, bar, 43, 19, null, Tone.TEAL,
                () -> menuButton(BackpackMenu.FINISH_EDIT)).hint("Stop marking spots and move items again.");
    }

    private void moveItems(boolean intoBag) {
        if (!menu.getCarried().isEmpty()) return;
        if (minecraft.hasShiftDown()) send(intoBag ? "bulk_store" : "bulk_take", 0, 1, "");
        else minecraft.gui.setScreen(new MoveItemsScreen(this, intoBag));
    }

    private void addUpgrades(List<InstalledUpgrade> upgrades, int offset) {
        if (panel != null && offset == 0) return;
        int x = menu.layout().tabX();
        int step = Math.min(24, (contentHeight - BAR - 24) / Math.max(1, upgrades.size()));
        int y = panel == null ? BAR + 20 : BAR + 2;
        for (var upgrade : upgrades) {
            int slot = upgrade.slot();
            Runnable open = () -> menuButton(1000 + slot);
            String full = upgrade.stack().getHoverName().getString();
            Button tab;
            if (panel == null) {
                var button = button(UpgradeControls.title(upgrade.kind(), sidebarWidth - 14, font), x + 4, y, sidebarWidth - 8,
                        step - 1, Icon.GEAR, Tone.PAPER, open).hint(full);
                if (sidebarWidth >= 86) button.item(upgrade.stack()).left();
                tab = button;
                y += step;
            } else {
                tab = icon(full, x + 1, y, 20, Icon.GENERIC, open).setItem(upgrade.stack()).setSelected(slot == menu.selectedSlot());
                y += 20;
            }
            upgradeTabs.put(slot, tab);
        }
    }

    private void toggleSearch() {
        searchExpanded = !searchExpanded;
        if (!searchExpanded) search.setValue("");
        showSearch(searchExpanded);
    }
    private void showSearch(boolean focus) {
        findButton.label(searchExpanded ? "Clear" : "Find").tone(searchExpanded ? Tone.TEAL : Tone.PAPER)
                .hint(searchExpanded ? "Clear the search and show every item." : "Find an item in your bag. Ctrl+F also works.");
        search.visible = searchExpanded;
        backpackHeading.visible = !searchExpanded;
        if (focus || getFocused() == search) setFocused(focus ? search : null);
        search.setFocused(focus);
    }

    private void requestRows() {
        int rows = BackpackLayout.rowsForViewport(menu.bag().rows(), height, menu.bag().upgrades().getContainerSize());
        if (requestedRows != rows) {
            requestedRows = rows;
            menuButton(200 + rows);
        }
    }

    private record ViewState(int page, BackpackLayout layout,
                             int selected, UpgradeKind kind, int inventory, int inventoryColumns,
                             int inputs, int fuel, int filterColumns) {}

    private ViewState viewState() {
        // Only the open panel depends on individual filter and inventory sizes.
        var bag = menu.bag();
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return new ViewState(menu.page(), menu.layout(),
                menu.selectedSlot(), null, 0, 0, 0, 0, 0);
        var cooking = upgrade.kind().automaticCooking() ? bag.cookingFilters(upgrade) : null;
        return new ViewState(menu.page(), menu.layout(), menu.selectedSlot(), upgrade.kind(),
                bag.inventorySlots(upgrade), bag.inventoryColumns(upgrade),
                cooking == null ? bag.filterSlots(upgrade) : cooking.inputs(), cooking == null ? 0 : cooking.fuel(),
                bag.filterColumns(upgrade));
    }

    private void layoutInventory() {
        for (Slot slot : menu.slots) {
            if (slot.container == menu.bag().upgrades()) {
                int railSize = menu.bag().upgrades().getContainerSize() > 10 ? 9 : 10;
                move(slot, menu.layout().upgradeSlotX(), menu.layout().upgradeSlotY(slot.getContainerSlot() % railSize));
            }
            else if (slot.container == minecraft.player.getInventory()) {
                int index = slot.getContainerSlot();
                if (index < 9) move(slot, menu.inventoryX() + index * 18, menu.inventoryY() + 58);
                else if (index < 36) move(slot, menu.inventoryX() + (index - 9) % 9 * 18, menu.inventoryY() + (index - 9) / 9 * 18);
            }
        }
    }

    @Override protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int x, int y) {
        if (slot.container == menu.bag() && slot.getItem().getCount() > 999) {
            graphics.item(slot.getItem(), slot.x, slot.y);
            graphics.itemDecorations(font, slot.getItem().copyWithCount(1), slot.x, slot.y);
            String count = Integer.toString(slot.getItem().getCount());
            float scale = Math.min(0.65f, 15f / Math.max(1, font.width(count)));
            graphics.pose().pushMatrix();
            graphics.pose().translate(slot.x + 17, slot.y + 17 - font.lineHeight * scale).scale(scale);
            graphics.text(font, count, -font.width(count), 0, 0xffffffff, true);
            graphics.pose().popMatrix();
        } else super.extractSlot(graphics, slot, x, y);
    }
    @Override protected List<Component> getTooltipFromContainerItem(ItemStack item) {
        List<Component> tooltip = new ArrayList<>(super.getTooltipFromContainerItem(item));
        if (item.getCount() > item.getMaxStackSize()) tooltip.add(Component.literal("Stored: " + java.text.NumberFormat.getIntegerInstance(java.util.Locale.ROOT).format(item.getCount())));
        return tooltip;
    }
    void move(Slot slot, int x, int y) {
        var position = (com.kadamitas.fabricatedbackpacks.client.mixin.SlotPositionAccess) slot;
        position.fabricatedBackpacks$x(x);
        position.fabricatedBackpacks$y(y);
    }
    StringWidget heading(Component text, int x, int y, int width, int color) {
        final int maxHeadingWidth = width;
        var label = new StringWidget(leftPos + x, topPos + y, width, font.lineHeight,
                text.copy().withStyle(style -> style.withColor(color).withoutShadow()), font) {
            @Override public void visitLines(ActiveTextCollector collector) {
                var line = BackpackStyle.fit(getMessage(), font, maxHeadingWidth);
                // Native clipping appends an unstyled ellipsis, so apply the no-shadow rule after clipping too.
                collector.accept(getX(), getY() + (getHeight() - font.lineHeight) / 2,
                        sink -> line.accept((index, style, codePoint) -> sink.accept(index,
                                (style.getColor() == null ? style.withColor(color) : style).withoutShadow(), codePoint)));
            }
        }.setMaxWidth(width);
        label.setTooltip(Tooltip.create(text));
        return addRenderableWidget(label);
    }
    BagButton button(String label, int x, int y, int w, int h, Icon glyph, Tone tone, Runnable action) {
        return addRenderableWidget(new BagButton(label, leftPos + x, topPos + y, w, h, glyph, tone, action));
    }
    BackpackIconButton icon(String label, int x, int y, int size, Icon glyph, Runnable action) {
        return addRenderableWidget(new BackpackIconButton(leftPos + x, topPos + y, size, size, Component.literal(label), glyph, action));
    }
    void menuButton(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }
    void rebuildPanel() { rebuildWidgets(); }
    ScreenRectangle bounds(int x, int y, int w, int h) { return new ScreenRectangle(leftPos + x, topPos + y, w, h); }

    private void sort() {
        menuButton(switch (menu.preferences().getStringOr("sort_order", "name")) {
            case "count" -> 3;
            case "mod" -> 4;
            case "tags" -> 5;
            default -> 0;
        });
    }
    void send(String action, int index, int value, String text) { ClientPlayNetworking.send(new MenuAction(menu.containerId, action, index, value, text)); }
    private void openBrowser() { com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient.open(this); }

    /** Visible interaction bounds in screen coordinates, shared by rendering, input and acceptance tests. */
    public Optional<ScreenRectangle> ghostBounds(int physicalGhostIndex) {
        return panel == null ? Optional.empty() : panel.ghostBounds(physicalGhostIndex);
    }

    public Optional<ScreenRectangle> resourceBounds(int upgradeSlot) {
        if (menu.filtering()) return Optional.empty();
        List<InstalledUpgrade> resources = menu.bag().resourceUpgrades();
        int firstColumn = menu.bag().columns() - resources.size() * 2;
        for (int index = 0; index < resources.size(); index++) if (resources.get(index).slot() == upgradeSlot) {
            return Optional.of(new ScreenRectangle(leftPos + menu.storageX() + (firstColumn + index * 2) * 18 + 9,
                    topPos + menu.storageY(), 16, menu.visibleRows() * 18 - 2));
        }
        return Optional.empty();
    }

    public Optional<ScreenRectangle> upgradeTabBounds(int upgradeSlot) {
        return Optional.ofNullable(upgradeTabs.get(upgradeSlot))
                .filter(button -> button.visible)
                .map(button -> new ScreenRectangle(button.getX(), button.getY(), button.getWidth(), button.getHeight()));
    }

    public Optional<ScreenRectangle> upgradePanelBounds() {
        return panel == null ? Optional.empty() : Optional.of(panel.bounds());
    }

    private static boolean contains(ScreenRectangle bounds, double x, double y) {
        return x >= bounds.left() && x < bounds.right() && y >= bounds.top() && y < bounds.bottom();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        pointerX = mouseX;
        pointerY = mouseY;
        refreshLayout();
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        var layout = menu.layout();
        BackpackStyle.frame(graphics, leftPos, topPos, contentWidth, BAR, BackpackStyle.Surface.BODY);
        int body = leftPos + layout.storagePanelX(), divider = topPos + layout.inventoryTitleY();
        BackpackStyle.frame(graphics, body, topPos + BAR, menu.storageWidth(), layout.inventoryTitleY() + 22 - BAR, BackpackStyle.Surface.BODY);
        BackpackStyle.frame(graphics, leftPos + menu.inventoryX() - 8, divider + 20, 176, 86, BackpackStyle.Surface.BODY);
        BackpackStyle.frame(graphics, body + 3, topPos + BAR + 3, menu.storageWidth() - 6, 17, BackpackStyle.Surface.TITLE);
        BackpackStyle.frame(graphics, body + 3, divider + 1,
                menu.storageWidth() - 6, 21, menu.editMode() == 0 ? BackpackStyle.Surface.PANEL : BackpackStyle.Surface.TITLE);
        if (menu.bag().upgrades().getContainerSize() > 0) {
            int count = Math.min(menu.bag().upgrades().getContainerSize() > 10 ? 9 : 10,
                    menu.bag().upgrades().getContainerSize() - upgradePage * 9);
            BackpackStyle.frame(graphics, leftPos, topPos + BAR + 2, 24, count * 16 + 8, BackpackStyle.Surface.RAIL);
        }
        if (panel == null) drawUpgradeList(graphics);
        else panel.draw(graphics, mouseX, mouseY);
        for (Slot slot : menu.slots) if (slot.isActive()) {
            if (slot.container == menu.bag().upgrades() && !slot.hasItem()) {
                BackpackStyle.emptyUpgradeSlot(graphics, leftPos + slot.x, topPos + slot.y);
                if (isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY))
                    showHint(graphics, "Put an upgrade here. Shift-click one to add it.");
            } else BackpackStyle.slot(graphics, leftPos + slot.x, topPos + slot.y, false);
        }
        refreshDecorations();
        for (int slot : noSort) {
            if (slot < 0 || slot >= menu.bag().getContainerSize()) continue;
            Slot display = menu.slots.get(slot);
            if (display.isActive()) graphics.outline(leftPos + display.x - 1, topPos + display.y - 1, 18, 18, noSortColor);
        }
        for (var entry : menu.bag().stack().getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY).entries()) {
            if (entry.slot() < 0 || entry.slot() >= menu.bag().getContainerSize()) continue;
            Slot display = menu.slots.get(entry.slot());
            if (!display.isActive()) continue;
            graphics.outline(leftPos + display.x - 1, topPos + display.y - 1, 18, 18, 0xff568f9b);
            if (display.getItem().isEmpty()) {
                graphics.fakeItem(entry.create(), leftPos + display.x, topPos + display.y);
                graphics.fill(leftPos + display.x, topPos + display.y, leftPos + display.x + 16, topPos + display.y + 16, 0x88888785);
            }
        }
        if (!menu.filtering()) {
            drawResources(graphics, mouseX, mouseY);
            drawCaptures(graphics, mouseX, mouseY);
        }
    }
    private void drawResources(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<InstalledUpgrade> resources = menu.bag().resourceUpgrades();
        for (InstalledUpgrade upgrade : resources) {
            ScreenRectangle bounds = resourceBounds(upgrade.slot()).orElseThrow();
            int x = bounds.left(), y = bounds.top(), width = bounds.width(), height = bounds.height();
            boolean tank = upgrade.kind() == UpgradeKind.TANK;
            long amount = tank ? ResourceRuntime.tankStoredMb(menu.bag(), upgrade.slot()) : ResourceRuntime.batteryStored(menu.bag(), upgrade.slot());
            long capacity = tank ? ResourceRuntime.tankCapacityMb(menu.bag(), upgrade.slot()) : ResourceRuntime.batteryCapacity(menu.bag(), upgrade.slot());
            var fluid = tank ? ResourceRuntime.tankFluid(menu.bag(), upgrade.slot()) : null;
            boolean experience = tank && !fluid.isBlank() && fluid.getFluid() == ExperienceFluid.INSTANCE;
            int color = experience ? ExperienceFluid.TINT : tank && !fluid.isBlank() ? FluidVariantRendering.getColor(fluid) | 0xff000000 : 0xffeeb94e;
            graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xff282522);
            graphics.fill(x, y, x + width, y + height, tank ? 0xff555b5c : 0xff252528);
            int fill = amount == 0 ? 0 : (int) Math.clamp((double) amount / Math.max(1, capacity) * height, 1, height);
            if (fill > 0) graphics.fill(x + 2, y + height - fill, x + width - 2, y + height, color);
            for (int line = 3; line < height - 2; line += 8) {
                graphics.fill(x + 1, y + line, x + 4, y + line + 1, 0xffdbc16a);
                graphics.fill(x + width - 4, y + line, x + width - 1, y + line + 1, 0xffdbc16a);
                graphics.fill(x + 4, y + line, x + width - 4, y + line + 1, 0x225e6869);
            }
            graphics.fill(x + 1, y + 1, x + 2, y + height - 1, 0xffa5acad);
            if (contains(bounds, mouseX, mouseY)) {
                String name = experience ? Component.translatable("fluid.fabricated_backpacks.experience").getString() : tank ? fluid.isBlank() ? "Empty tank" : FluidVariantRendering.getTooltip(fluid).stream()
                        .findFirst().map(Component::getString).orElse("Fluid") : "Stored energy";
                showHint(graphics, name + "  " + amount + " / " + capacity + (tank ? " mB" : " E")
                        + "\nClick with " + (tank ? "a container to move liquid." : "an item to move power."));
            }
        }
    }
    private void refreshDecorations() {
        var settings = menu.bag().stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (settings == observedSettings) return;
        var tag = settings.copyTag();
        var updated = tag.getListOrEmpty("captured_entities");
        if (!captures.equals(updated)) capturedPreviews.clear();
        captures = updated;
        noSort = tag.getIntArray("no_sort").orElseGet(() -> new int[0]);
        noSortColor = 0xff000000 | tag.getIntOr("no_sort_color", 0xdb8c39) & 0xffffff;
        observedSettings = settings;
    }

    private ScreenRectangle captureBounds(CompoundTag capture) {
        int visible = menu.visibleRows();
        int row = capture.getIntOr("y", 0) - menu.page() * visible;
        int start = Math.max(0, row);
        int end = Math.min(visible, row + capture.getIntOr("height", 1));
        if (start >= end) return null;
        return new ScreenRectangle(menu.storageX() + capture.getIntOr("x", 0) * 18, menu.storageY() + start * 18,
                capture.getIntOr("width", 1) * 18 - 2, (end - start) * 18 - 2);
    }

    private void drawCaptures(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int index = 0; index < captures.size(); index++) {
            var capture = captures.getCompoundOrEmpty(index);
            var bounds = captureBounds(capture);
            if (bounds == null) continue;
            int x = bounds.left(), y = bounds.top(), width = bounds.width(), height = bounds.height();
            graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, 0xff7b8873);
            graphics.outline(leftPos + x, topPos + y, width, height, 0xff344c39);
            if (minecraft.level != null) {
                var preview = capturedPreviews.get(index);
                if (preview == null) {
                    var loaded = net.minecraft.world.entity.EntityType.loadEntityRecursive(capture.getCompoundOrEmpty("entity"), minecraft.level,
                            new net.minecraft.world.entity.EntitySpawnRequest(net.minecraft.world.entity.EntitySpawnReason.LOAD, false),
                            net.minecraft.world.entity.EntityProcessor.NOP);
                    if (loaded instanceof net.minecraft.world.entity.LivingEntity living) { preview = living; capturedPreviews.put(index, living); }
                }
                if (preview != null) net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(graphics,
                        leftPos + x + 2, topPos + y + 2, leftPos + x + width - 2, topPos + y + height - 2,
                        Math.max(8, Math.min(35, (int) (height / Math.max(1.0, preview.getBbHeight())))), 0.1f, mouseX, mouseY, preview);
            }
            if (isHovering(x, y, width, height, mouseX, mouseY)) showHint(graphics,
                    capture.getStringOr("name", "Captured mob") + "\nRight-click to let it out in front of you.");
        }
    }
    private int pointerX, pointerY;

    void showHint(GuiGraphicsExtractor g, String text) {
        g.setTooltipForNextFrame(font, font.split(Component.literal(text), Math.min(width - 24, 200)), pointerX, pointerY);
    }

    private void drawUpgradeList(GuiGraphicsExtractor g) {
        int x = leftPos + menu.layout().tabX(), y = topPos + BAR;
        int h = contentHeight - BAR;
        int center = x + sidebarWidth / 2;
        BackpackStyle.frame(g, x, y, sidebarWidth, h, BackpackStyle.Surface.PANEL);
        boolean empty = upgradeTabs.isEmpty();
        boolean narrow = sidebarWidth < 92;
        String title = !empty ? "Upgrades" : narrow ? "Quick tip" : "Pack your bag";
        BackpackStyle.frame(g, x + 3, y + 3, sidebarWidth - 6, 16, BackpackStyle.Surface.TITLE);
        g.text(font, title, center - font.width(title) / 2, y + 7, BackpackStyle.TITLE_TEXT, false);
        int next = upgradeTabs.values().stream().mapToInt(Button::getBottom).max().orElse(y + 18) + 9;
        if (empty) {
            g.fakeItem(sampleItem, center - 24, next);
            Icon.NEXT.paint(g, center - 4, next + 4, BackpackStyle.TITLE_TEXT);
            g.fakeItem(menu.bag().stack(), center + 9, next);
            next = paragraph(g, center, next + 23, "Click an item, then a space in your bag.");
            next = paragraph(g, center, next + 6, "Shift-click moves it in one go.");
        }
        if (menu.bag().upgrades().getContainerSize() > 0 && next + (narrow ? 68 : 52) <= y + h) {
            g.fill(x + 9, next + 3, x + sidebarWidth - 9, next + 4, 0xffb98759);
            BackpackStyle.emptyUpgradeSlot(g, center - 8, next + 11);
            paragraph(g, center, next + 32, narrow ? "Add upgrades on the left." : "Put upgrades in the + spots on the left.");
        }
    }
    private int paragraph(GuiGraphicsExtractor g, int center, int y, String text) {
        for (var line : font.split(Component.literal(text), sidebarWidth - 12)) {
            g.text(font, line, center - font.width(line) / 2, y, BackpackStyle.PANEL_TEXT, false);
            y += 10;
        }
        return y;
    }
    @Override protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        String label = switch (menu.editMode()) {
            case 1 -> "Click to save a spot";
            case 2 -> "Click to pin or unpin";
            default -> "Your items";
        };
        graphics.text(font, label, menu.storageX(), menu.layout().inventoryTitleY() + 8, BackpackStyle.TITLE_TEXT, false);
        if (nextPage != null) {
            String count = (menu.page() + 1) + "/" + menu.pages();
            if (font.width(count) > 26) count = Integer.toString(menu.page() + 1);
            graphics.text(font, count, menu.layout().tabX() - 35 - font.width(count) / 2, BAR + 7, BackpackStyle.TITLE_TEXT, false);
        }
    }
    private void refreshStorageView(boolean initializing) {
        var bag = menu.bag();
        var settings = bag.stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        String mask = storageSearch.mask(minecraft, bag, query);
        boolean maskChanged = !sentMask.equals(mask);
        if (!initializing && !maskChanged && slotSettings == settings) return;
        slotSettings = settings;
        if (maskChanged) {
            cancelQuickCraft();
            menu.storageView(mask);
            send("storage_view", 0, 0, mask);
            sentMask = mask;
        }
        if (initializing || maskChanged) {
            int columns = bag.columns(), rows = menu.visibleRows();
            int x = menu.storageX(), y = menu.storageY();
            for (int index = 0; index < bag.getContainerSize(); index++) {
                int rank = menu.storageRank(index);
                move(menu.slots.get(index), rank < 0 ? -20000 : x + rank % columns * 18,
                        rank < 0 ? -20000 : y + rank / columns % rows * 18);
            }
        }
        noResults.visible = menu.filtering() && menu.filteredSize() == 0;
        if (nextPage != null) {
            previousPage.active = nextPage.active = menu.pages() > 1;
            String count = "Page " + (menu.page() + 1) + " of " + menu.pages();
            previousPage.setTooltip(Tooltip.create(Component.literal("Previous page. " + count)));
            nextPage.setTooltip(Tooltip.create(Component.literal("Next page. " + count)));
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        refreshLayout();
        cancelNextRelease = false;
        customClick = false;
        refreshDecorations();
        if (!menu.filtering()) for (int index = 0; index < captures.size(); index++) {
            var bounds = captureBounds(captures.getCompoundOrEmpty(index));
            if (bounds != null && isHovering(bounds.left(), bounds.top(), bounds.width(), bounds.height(), event.x(), event.y())) {
                beginCustomClick(event);
                if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) send("release_mob", index, 0, "");
                return true;
            }
        }
        var resources = menu.filtering() ? List.<InstalledUpgrade>of() : menu.bag().resourceUpgrades();
        for (InstalledUpgrade resource : resources)
            if (resourceBounds(resource.slot()).filter(bounds -> contains(bounds, event.x(), event.y())).isPresent()) {
                beginCustomClick(event);
                send("resource_container", resource.slot(), 0, "");
                return true;
            }
        InstalledUpgrade upgrade = menu.selected().orElse(null);
        if (upgrade != null) for (int index = 0, size = menu.bag().filterSlots(upgrade); index < size; index++) {
            if (ghostBounds(index).filter(bounds -> contains(bounds, event.x(), event.y())).isPresent()) {
                beginCustomClick(event);
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && menu.getCarried().isEmpty()) {
                    com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient.chooseExample(this, index);
                    return true;
                }
                send("ghost", index, event.button() == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : 0, ""); return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        // The synchronized layout can grow after the initial screen opens.
        return mouseX < leftPos || mouseY < topPos || mouseX >= leftPos + contentWidth || mouseY >= topPos + contentHeight;
    }
    @Override protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        // The compact rail has no two-pixel gutters; vanilla's expanded bounds would overlap its neighbors.
        if (x == menu.layout().upgradeSlotX() && width == 16 && height == 16)
            return mouseX >= leftPos + x && mouseX < leftPos + x + width
                    && mouseY >= topPos + y && mouseY < topPos + y + height;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }
    private void beginCustomClick(MouseButtonEvent event) {
        // Reset vanilla's last-slot/double-click state for these non-slot controls.
        // Otherwise returning a cursor item to its previous slot can collect it again.
        super.mouseClicked(event, false);
        customClick = true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (access().fabricatedBackpacks$isQuickCrafting() && quickCraftSlots.size() >= MAX_DRAG_SLOTS) return true;
        return super.mouseDragged(event, deltaX, deltaY);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (cancelNextRelease) { cancelNextRelease = false; customClick = false; return true; }
        if (customClick) { customClick = false; return true; }
        return super.mouseReleased(event);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            if (!searchExpanded) toggleSearch();
            setFocused(search);
            search.setFocused(true);
            return true;
        }
        if (search.isFocused() && event.key() == InputConstants.KEY_RETURN) {
            clearFocus();
            return true;
        }
        if (search.isFocused() && event.key() != InputConstants.KEY_ESCAPE) return search.keyPressed(event);
        return super.keyPressed(event);
    }
    private ContainerScreenAccess access() { return (ContainerScreenAccess) (Object) this; }
    private void cancelQuickCraft() {
        if (access().fabricatedBackpacks$isQuickCrafting() || !quickCraftSlots.isEmpty()) cancelNextRelease = true;
        access().fabricatedBackpacks$setQuickCrafting(false);
        quickCraftSlots.clear();
    }
    private void refreshLayout() {
        // Initial menu contents can arrive between a client tick and the next rendered frame.
        ViewState next = viewState();
        if (next.equals(view) && refreshUpgradeItems(menu.bag().installedUpgrades())) return;
        if (view == null || view.selected() != next.selected() || view.kind() != next.kind()) {
            panelPages = new UpgradePanel.Pages();
        }
        rebuildWidgets();
    }
    /** Inventory synchronization replaces stacks even when no slot moved. Keep keyboard focus and drags intact. */
    private boolean refreshUpgradeItems(List<InstalledUpgrade> installed) {
        if (displayedUpgrades == installed) return true;
        if (displayedUpgrades.size() != installed.size()) return false;
        for (int index = 0; index < installed.size(); index++) {
            var before = displayedUpgrades.get(index);
            var after = installed.get(index);
            if (before.slot() != after.slot() || before.kind() != after.kind()) return false;
        }
        for (int index = 0; index < installed.size(); index++) {
            var upgrade = installed.get(index);
            if (displayedUpgrades.get(index).stack() == upgrade.stack()) continue;
            var button = upgradeTabs.get(upgrade.slot());
            if (button instanceof BackpackIconButton icon) icon.setItem(upgrade.stack()).setMessage(upgrade.stack().getHoverName());
            if (button instanceof BagButton tab) {
                tab.hint(upgrade.stack().getHoverName().getString());
                if (sidebarWidth >= 86) tab.item(upgrade.stack());
            }
            if (panel != null && menu.selectedSlot() == upgrade.slot()) panel.bind(upgrade);
        }
        displayedUpgrades = installed;
        return true;
    }

    @Override protected void containerTick() {
        refreshLayout();
        refreshStorageView(false);
        if (searchDebounce > 0 && --searchDebounce == 0) flushSearch();
        refreshControls();
    }

    private void refreshControls() {
        if (panel != null) panel.refresh();
        putIn.active = takeOut.active = menu.getCarried().isEmpty();
        var preferences = menu.bag().stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (controlSettings == preferences && shownEditMode == menu.editMode()) return;
        controlSettings = preferences;
        shownEditMode = menu.editMode();
        boolean editing = shownEditMode != 0;
        putIn.visible = !editing;
        takeOut.visible = !editing;
        done.visible = editing;
        var options = preferences.copyTag();
        String order = StorageToolsScreen.orderName(options.getStringOr("sort_order", "name"));
        sortButton.hint("Sort the whole bag by " + order + ". Change this in Settings.");
        var name = menu.bag().stack().getHoverName();
        if (!name.getString().equals(backpackHeading.getMessage().getString())) {
            backpackHeading.setMessage(name.copy().withStyle(style -> style.withColor(BackpackStyle.TITLE_TEXT).withoutShadow()));
            backpackHeading.setTooltip(Tooltip.create(name));
        }
    }
    private void flushSearch() {
        if (!sentQuery.equals(query) && minecraft.player != null && minecraft.player.containerMenu == menu) {
            send("search", 0, 0, query);
            sentQuery = query;
        }
    }
    @Override public void removed() {
        flushSearch();
        super.removed();
    }
}
