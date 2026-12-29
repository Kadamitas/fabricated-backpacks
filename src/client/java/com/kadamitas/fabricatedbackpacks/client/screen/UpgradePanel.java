package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.browser.FluidPresentation;
import com.kadamitas.fabricatedbackpacks.resource.FluidFilters;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.CookingFilters;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Optional;

/** One coordinate system for drawing, clicking, recipe drops and native slot widgets. */
final class UpgradePanel {
    static final class Pages {
        int inventory, items, fuel;
    }
    private record Grid(int first, int size, int columns, int rows, int x, int y, int page) {
        int capacity() { return Math.max(1, columns * rows); }
        int pages() { return Math.max(1, Math.ceilDiv(size, capacity())); }
        int start() { return first + page * capacity(); }
        int end() { return Math.min(first + size, start() + capacity()); }
        int slotX(int index) { return x + (index - start()) % columns * 18; }
        int slotY(int index) { return y + (index - start()) / columns * 18; }
    }
    private final BackpackScreen screen;
    private final BackpackMenu menu;
    private InstalledUpgrade upgrade;
    private InventorySnapshot filterSnapshot;
    private List<FluidVariant> liquids = List.of();
    private final ItemStack[] examples;
    private List<net.minecraft.util.FormattedCharSequence> tips = List.of();
    private boolean hasItems, hasFuel, hasTank;
    private final UpgradeKind kind;
    private final Pages pages;
    private final int x, y, width, height;
    private final boolean cooking, jukebox, narrow;
    private final Grid items, fuel, inventory;
    private final int controlsY, endY;
    private final List<String> actions;
    private BagButton power;
    private StringWidget heading;
    private String lastTip;
    private CustomData observed;
    private net.minecraft.nbt.CompoundTag settings;

    UpgradePanel(BackpackScreen screen, InstalledUpgrade upgrade, Pages pages, int x, int y, int width, int height) {
        this.screen = screen;
        this.menu = screen.getMenu();
        this.upgrade = upgrade;
        this.pages = pages;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        kind = upgrade.kind();
        cooking = kind.family().equals("cooking");
        jukebox = kind.family().equals("jukebox");
        narrow = width < 98;
        actions = UpgradeControls.actions(menu.bag(), upgrade);
        var bag = menu.bag();
        int maxColumns = Math.max(1, (width - 6) / 18);
        int filterColumns = Math.min(bag.filterColumns(upgrade), maxColumns);
        int inventoryColumns = cooking ? 3 : Math.min(bag.inventoryColumns(upgrade), maxColumns);
        int inputs = kind.automaticCooking() ? bag.cookingInputFilters(upgrade) : bag.filterSlots(upgrade);
        int fuels = kind.automaticCooking() ? bag.cookingFuelFilters(upgrade) : 0;
        examples = new ItemStack[inputs + fuels];
        int slots = BackpackMenu.isWorkstation(kind) ? 0 : bag.inventorySlots(upgrade);
        controlsY = y + (narrow && !actions.isEmpty() ? 66 : 46);
        int cursor = controlsY + quickHeight();
        int rows = Math.min(3, Math.ceilDiv(inputs, filterColumns));
        int fuelRows = Math.min(3, Math.ceilDiv(fuels, filterColumns));
        int inventoryRows = Math.min(3, Math.ceilDiv(slots, inventoryColumns));
        while (cursor + gridHeight(rows) + gridHeight(fuelRows) + inventoryHeight(slots, inventoryColumns, inventoryRows) > y + height - 2) {
            if (inventoryRows > 1) inventoryRows--;
            else if (rows > 1 && rows >= fuelRows) rows--;
            else if (fuelRows > 1) fuelRows--;
            else break;
        }
        items = grid(0, inputs, filterColumns, rows, cursor + 16, pages.items);
        cursor += gridHeight(rows);
        inventory = grid(0, slots, inventoryColumns, inventoryRows, cursor + 16, pages.inventory);
        cursor += inventoryHeight(slots, inventoryColumns, inventoryRows);
        fuel = grid(inputs, fuels, filterColumns, fuelRows, cursor + 16, pages.fuel);
        endY = cursor + gridHeight(fuelRows);
        pages.items = items.page();
        pages.inventory = inventory.page();
        pages.fuel = fuel.page();
    }

    private int quickHeight() {
        if (jukebox) return kind.advanced() ? 42 : 22;
        if (kind.automaticCooking()) return 0;
        return actions.contains("toggle") || actions.contains("container") || BackpackMenu.isWorkstation(kind) ? 22 : 0;
    }
    private static int gridHeight(int rows) { return rows == 0 ? 0 : 18 + rows * 18; }
    private int inventoryHeight(int size, int columns, int rows) {
        if (cooking) return 42;
        return gridHeight(rows) + (kind == UpgradeKind.TANK ? 11 : 0) + (size > rows * columns ? 18 : 0);
    }
    private Grid grid(int first, int size, int columns, int rows, int y, int page) {
        int maxPage = size == 0 ? 0 : (size - 1) / (columns * rows);
        return new Grid(first, size, columns, rows, x + (width - columns * 18) / 2 + 1, y, Math.clamp(page, 0, maxPage));
    }

    ScreenRectangle bounds() { return screen.bounds(x, y, width, height); }
    Optional<ScreenRectangle> ghostBounds(int index) {
        Grid grid = index < fuel.first() ? items : fuel;
        return index < grid.start() || index >= grid.end() ? Optional.empty()
                : Optional.of(screen.bounds(grid.slotX(index), grid.slotY(index), 16, 16));
    }

    private Component name() {
        return upgrade.stack().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                ? upgrade.stack().getHoverName() : Component.literal(UpgradeControls.title(kind, width - (width >= 80 ? 28 : 9), screen.getFont()));
    }

    void addWidgets() {
        int inset = width >= 80 ? 24 : 5;
        heading = screen.heading(name(), x + inset, y + 8, width - inset - 4, BackpackStyle.PANEL_TEXT);
        heading.setTooltip(Tooltip.create(upgrade.stack().getHoverName()));
        boolean pair = !narrow && !actions.isEmpty();
        int backWidth = pair ? 36 : width - 8;
        screen.button("Back", x + 4, y + 24, backWidth, 19, Icon.PREVIOUS, Tone.DARK,
                () -> screen.menuButton(BackpackMenu.CLOSE_UPGRADE)).hint("Show all the upgrades on your bag.");
        if (!actions.isEmpty())
            screen.button("Options", x + (pair ? 42 : 4), y + (pair ? 24 : 45), width - (pair ? 46 : 8), 19,
                    Icon.GEAR, Tone.TEAL, () -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new UpgradeOptionsScreen(screen, upgrade)))
                    .hint("See what this upgrade does and change how it works.");
        if (BackpackMenu.isWorkstation(kind)) {
            screen.button("Open", x + 4, controlsY, width - 8, 19, Icon.ITEMS, Tone.TEAL,
                    () -> screen.send("workstation", 0, 0, "")).hint("Open the " + UpgradeControls.title(kind).toLowerCase(java.util.Locale.ROOT) + " in your bag.");
        } else if (jukebox) {
            pair("Play", Icon.PLAY, "play", "Stop", Icon.STOP, "stop", controlsY);
            if (kind.advanced()) pair("Prev", Icon.PREVIOUS, "previous", "Next", Icon.NEXT, "next", controlsY + 20);
        } else if (actions.contains("toggle") && !kind.automaticCooking()) {
            power = screen.button("On", x + 4, controlsY, width - 8, 19, Icon.POWER, Tone.TEAL,
                    () -> action("toggle")).hint("Turn this upgrade on or off.");
        } else if (actions.contains("container")) {
            var state = UpgradeControls.presentation("container", kind, menu.bag().settings(upgrade));
            String label = screen.getFont().width(state.label()) > width - 14
                    ? (kind == UpgradeKind.TANK ? "Bucket" : "Power") : state.label();
            screen.button(label, x + 4, controlsY, width - 8, 19, Icon.TRANSFER, Tone.TEAL,
                    () -> action("container")).hint(state.help());
        }
        filterPager(items, false);
        filterPager(fuel, true);
        if (inventory.pages() > 1) {
            int bar = inventoryBottom() + 1;
            for (int step : new int[]{-1, 1}) {
                boolean next = step > 0;
                String label = (next ? "Next slots " : "Previous slots ") + (inventory.page() + 1) + "/" + inventory.pages();
                screen.icon(label, x + (next ? width - 19 : 4), bar, 15, next ? Icon.NEXT : Icon.PREVIOUS, () -> {
                    pages.inventory = Math.floorMod(inventory.page() + step, inventory.pages());
                    screen.rebuildPanel();
                });
            }
        }
        menu.setAuxiliaryWindow(inventory.start(), inventory.capacity());
        for (int index = inventory.start(); index < inventory.end(); index++) {
            screen.move(menu.slots.get(menu.auxiliaryStart() + index), slotX(index), inventory.slotY(index) + (kind == UpgradeKind.TANK && index >= 2 ? 11 : 0));
        }
        refresh();
    }

    private int inventoryBottom() {
        return inventory.y() + inventory.rows() * 18 + (kind == UpgradeKind.TANK ? 11 : 0);
    }
    private int slotX(int index) {
        if (cooking) return x + width * (index * 2 + 1) / 6 - 8;
        if ((kind == UpgradeKind.TANK || kind == UpgradeKind.BATTERY) && inventory.columns() == 2)
            return x + width * (index % 2 * 2 + 1) / 4 - 8;
        return inventory.slotX(index);
    }
    private void action(String action) { screen.send("upgrade", 0, 0, action); }
    private void pair(String first, Icon firstIcon, String firstAction, String last, Icon lastIcon, String lastAction, int y) {
        int firstWidth = (width - 6) / 2;
        screen.button(first, x + 2, y, firstWidth, 18, firstIcon, Tone.PAPER, () -> action(firstAction))
                .hint(UpgradeControls.presentation(firstAction, kind, menu.bag().settings(upgrade)).help());
        screen.button(last, x + 4 + firstWidth, y, width - 6 - firstWidth, 18, lastIcon, Tone.PAPER, () -> action(lastAction))
                .hint(UpgradeControls.presentation(lastAction, kind, menu.bag().settings(upgrade)).help());
    }
    private void filterPager(Grid grid, boolean fuelList) {
        if (grid.pages() <= 1) return;
        String label = (fuelList ? "Fuel filters " : cooking ? "Input filters " : "Filters ") + (grid.page() + 1) + "/" + grid.pages();
        screen.icon(label, x + width - 18, grid.y() - 16, 14, Icon.NEXT, () -> {
            int next = (grid.page() + 1) % grid.pages();
            if (fuelList) pages.fuel = next;
            else pages.items = next;
            screen.rebuildPanel();
        });
    }

    void bind(InstalledUpgrade replacement) {
        upgrade = replacement;
        heading.setMessage(name().copy().withStyle(style -> style.withColor(BackpackStyle.PANEL_TEXT).withoutShadow()));
        heading.setTooltip(Tooltip.create(upgrade.stack().getHoverName()));
        refresh();
    }

    void refresh() {
        var snapshot = upgrade.stack().getOrDefault(BagComponents.FILTERS, InventorySnapshot.EMPTY);
        var direct = kind == UpgradeKind.ADVANCED_PUMP ? FluidFilters.entries(upgrade) : List.<FluidVariant>of();
        boolean changedFilters = snapshot != filterSnapshot || direct != liquids;
        liquids = direct;
        if (changedFilters) {
            filterSnapshot = snapshot;
            for (int i = items.start(); i < items.end(); i++) examples[i] = menu.bag().ghost(upgrade, i);
            for (int i = fuel.start(); i < fuel.end(); i++) examples[i] = menu.bag().ghost(upgrade, i);
        }
        var value = upgrade.stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        boolean tank = (kind.family().equals("pump") || kind == UpgradeKind.XP_PUMP) && menu.bag().has(UpgradeKind.TANK);
        if (observed == value && !changedFilters && hasTank == tank) return;
        hasTank = tank;
        settings = value.copyTag();
        if (changedFilters) {
            int split = kind.automaticCooking() ? CookingFilters.saved(settings).inputs() : Integer.MAX_VALUE;
            hasItems = !liquids.isEmpty() || snapshot.entries().stream().anyMatch(entry -> entry.slot() < split);
            hasFuel = snapshot.entries().stream().anyMatch(entry -> entry.slot() >= split);
        }
        boolean on = settings.getBooleanOr("enabled", true);
        if (power != null) power.label(on ? "On" : "Off").tone(on ? Tone.TEAL : Tone.DARK);
        String tip = tip();
        if (!tip.equals(lastTip)) {
            lastTip = tip;
            tips = screen.getFont().split(Component.literal(tip), width - 12);
            int available = y + height - endY - 8;
            if (tips.size() * 10 > available && items.size() > 0)
                tips = screen.getFont().split(Component.literal("Pick items here."), width - 12);
            if (tips.size() * 10 > available) tips = List.of();
        }
        observed = value;
    }
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        refresh();
        int left = bounds().left(), top = bounds().top();
        BackpackStyle.frame(g, left, top, width, height, BackpackStyle.Surface.PANEL);
        if (width >= 80) g.fakeItem(upgrade.stack(), left + 4, top + 4);
        drawFilters(g, items, false, mouseX, mouseY);
        drawFilters(g, fuel, true, mouseX, mouseY);
        if (inventory.size() > 0) drawInventory(g);
        int lineY = top + endY - y + 6;
        for (var line : tips) {
            g.text(screen.getFont(), line, left + 6, lineY, BackpackStyle.PANEL_TEXT, false);
            lineY += 10;
        }
    }

    private String tip() {
        return switch (kind.family()) {
            case "cooking" -> settings.getBooleanOr("enabled", true) ? kind.automaticCooking()
                    ? "Pick what to cook in the blue boxes." : "Put food or ore in the first box and fuel in the next."
                    : "Off. Turn on in Options.";
            case "tank" -> narrow ? "Put buckets on top." : "Put buckets on top. Take them from the boxes below.";
            case "battery" -> "Drain items on the left. Charge them on the right.";
            case "tool_swapper" -> kind.advanced() ? "Choose the tools you want the bag to use." : "Keep tools in your bag. It picks one for the block you hit.";
            case "jukebox" -> !settings.getBooleanOr("enabled", true) ? "Off. Turn on in Options."
                    : settings.getBooleanOr("playing", false) ? "Playing a disc. Press Stop to end it." : "Add a disc, then press Play.";
            case "pump" -> !hasTank ? "Add a tank to hold liquids."
                    : !kind.advanced() ? "Put your bag next to a tank to move liquid."
                    : settings.getStringOr("filter_match", "").equals("TAGS") ? "Choose liquid groups in Options."
                    : "Click a blue box to pick a liquid. Right-click to clear it.";
            case "xp_pump" -> hasTank ? "Use Options to store or take XP." : "Add a tank to store XP.";
            case "stack" -> "This changes how many items fit in each spot.";
            case "everlasting" -> "Protects your dropped bag.";
            case "infinity" -> "Take copies of the items in this bag.";
            case "inception" -> "Put more bags in this one.";
            case "mob_catcher" -> "Right-click a caught mob in your bag to let it out.";
            case "void" -> "Be careful! Items sent to the trash are gone for good.";
            case "crafting", "anvil", "stonecutter", "smithing" -> "Use this tool from your bag.";
            default -> "Click a blue box to pick an item. Right-click to clear it.";
        };
    }

    private void drawFilters(GuiGraphicsExtractor g, Grid grid, boolean fuelList, int mouseX, int mouseY) {
        if (grid.size() == 0) return;
        boolean shortName = width - (grid.pages() > 1 ? 19 : 4) < 66;
        String title;
        if (!kind.hasItemRules()) {
            String prefix = fuelList ? "fuel_" : cooking ? "input_" : "";
            String mode = settings.getStringOr(prefix + "filter_mode",
                    com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters.defaultMode(kind, prefix));
            String what = fuelList ? "fuel" : cooking ? "input" : kind == UpgradeKind.ADVANCED_PUMP ? "liquids" : "these";
            title = switch (mode) {
                case "CONTENTS" -> fuelList ? "Bag fuel" : kind == UpgradeKind.ADVANCED_PUMP ? "Match tanks" : "Match bag";
                case "BLOCK" -> "Skip " + what;
                default -> cooking && !fuelList ? "Cook these" : "Only " + what;
            };
            if (shortName) title = fuelList ? "Fuel" : cooking ? "Cook" : mode.equals("BLOCK") ? "Skip" : mode.equals("CONTENTS") ? "Match" : "Pick";
            if (settings.getStringOr(prefix + "filter_match", "").equals("TAGS"))
                title = shortName ? "Groups" : mode.equals("BLOCK") ? "Skip groups" : "Use groups";
            else if (!mode.equals("CONTENTS") && !(fuelList ? hasFuel : hasItems)) {
                if (fuelList) title = shortName ? "Fuel" : "Any fuel";
                else if (kind == UpgradeKind.ADVANCED_PUMP) title = shortName ? "Any" : "Any liquid";
                else if (mode.equals("BLOCK")) title = shortName ? "Skip" : "Skip these";
                else if (cooking) title = shortName ? "Cook" : "Pick food or ore";
            }
        } else title = shortName ? "Pick" : switch (kind.family()) {
            case "refill" -> "Refill these";
            case "alchemy" -> "Potions";
            default -> "Liquids";
        };
        int labelWidth = width - (grid.pages() > 1 ? 23 : 10);
        text(g, title, x + 5, grid.y() - 12, labelWidth);
        for (int index = grid.start(); index < grid.end(); index++) {
            var bounds = screen.bounds(grid.slotX(index), grid.slotY(index), 16, 16);
            BackpackStyle.slot(g, bounds.left(), bounds.top(), true);
            var ghost = examples[index];
            var liquid = index < liquids.size() ? liquids.get(index) : null;
            boolean filled = liquid != null && !liquid.isBlank();
            if (filled) FluidPresentation.draw(g, liquid, bounds.left(), bounds.top());
            else if (ghost.isEmpty()) Icon.PLUS.paint(g, bounds.left() + 4, bounds.top() + 4, 0xffaadfdb);
            else g.fakeItem(ghost, bounds.left(), bounds.top());
            if (bounds.containsPoint(mouseX, mouseY)) {
                String example = filled ? com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime.fluidFilterDescription(menu.bag(), upgrade.slot(), index).getString()
                        : ghost.isEmpty() ? "" : ghost.getHoverName().getString();
                String help = !example.isEmpty() ? example + "\nClick to change. Right-click to clear."
                        : kind == UpgradeKind.ADVANCED_PUMP ? "Pick a liquid, or click with a full bucket."
                        : "Click to pick an item. It stays yours.";
                screen.showHint(g, help);
            }
        }
    }

    private void drawInventory(GuiGraphicsExtractor g) {
        int caption = inventory.y() - 12;
        if (cooking) {
            String[] labels = width < 78 ? new String[]{"In", "Fuel", "Out"} : new String[]{"Cook", "Fuel", "Done"};
            for (int i = 0; i < 3; i++) center(g, labels[i], slotX(i) + 8, caption, width / 3 + 1);
            progress(g, inventory.y() + 19, settings.getIntOr("cook_progress", 0), settings.getIntOr("cook_total", 200),
                    settings.getBooleanOr("burning", false) ? 0xffdc6829 : 0xff785a3a);
        } else if (jukebox) {
            center(g, "Discs", x + width / 2, caption, width - 8);
            if (settings.getBooleanOr("playing", false)) {
                int active = settings.getIntOr("active_slot", -1);
                if (active >= inventory.start() && active < inventory.end()) {
                    var bounds = screen.bounds(slotX(active), inventory.slotY(active), 16, 16);
                    g.outline(bounds.left() - 1, bounds.top() - 1, 18, 18, 0xff54db80);
                }
                long start = settings.getLongOr("song_started", 0), end = settings.getLongOr("song_finish", 1);
                var level = net.minecraft.client.Minecraft.getInstance().level;
                progress(g, inventory.y() - 5, level == null ? 0 : level.getGameTime() - start, end - start, 0xff166553);
            }
        } else if (kind == UpgradeKind.TANK || kind == UpgradeKind.BATTERY) {
            center(g, "Drain", slotX(0) + 8, caption, width / 2 - 1);
            center(g, kind == UpgradeKind.TANK || width < 78 ? "Fill" : "Charge", slotX(1) + 8, caption, width / 2 - 1);
            if (kind == UpgradeKind.TANK) for (int i = 0; i < 2; i++) {
                var arrow = screen.bounds(slotX(i) + 4, inventory.y() + 18, 9, 9);
                Icon.TRANSFER_DOWN.paint(g, arrow.left(), arrow.top(), BackpackStyle.PANEL_TEXT);
            }
        } else center(g, "Items", x + width / 2, caption, width - 8);
        if (inventory.pages() > 1) {
            String count = (inventory.page() + 1) + "/" + inventory.pages();
            int available = width - 40;
            center(g, screen.getFont().width(count) > available ? Integer.toString(inventory.page() + 1) : count,
                    x + width / 2, inventoryBottom() + 5, available);
        }
    }
    private void progress(GuiGraphicsExtractor g, int row, long amount, long capacity, int color) {
        var bar = screen.bounds(x + 5, row, width - 10, 3);
        int end = bar.left() + (int) Math.clamp((double) bar.width() * amount / Math.max(1, capacity), 0, bar.width());
        g.fill(bar.left(), bar.top(), bar.right(), bar.bottom(), 0xff6e503b);
        if (end > bar.left()) g.fill(bar.left(), bar.top(), end, bar.bottom(), color);
    }
    private void center(GuiGraphicsExtractor g, String text, int center, int row, int max) {
        text(g, text, center - Math.min(screen.getFont().width(text), max) / 2, row, max);
    }
    private void text(GuiGraphicsExtractor g, String value, int x, int y, int max) {
        var bounds = screen.bounds(x, y, max, 9);
        var font = screen.getFont();
        g.text(font, font.plainSubstrByWidth(value, max), bounds.left(), bounds.top(), BackpackStyle.PANEL_TEXT, false);
    }
}
