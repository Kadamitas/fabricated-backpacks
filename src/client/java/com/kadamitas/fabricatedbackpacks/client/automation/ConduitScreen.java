package com.kadamitas.fabricatedbackpacks.client.automation;

import com.mojang.blaze3d.platform.InputConstants;
import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenu;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilter;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterAction;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterMode;
import com.kadamitas.fabricatedbackpacks.client.browser.FluidPresentation;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMode;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitRedstone;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Settings for the physically clicked interface only; filter ghosts never hold actual resources. */
public final class ConduitScreen extends AutomationScreen<ConduitMenu> {
    public record FilterTarget(ConduitKind kind, int slot, ScreenRectangle bounds) {}
    private static final int MAIN_WIDTH = 216, FILTER_WIDTH = 104, FILTER_HEIGHT = 160;
    private final Map<ConduitKind, LaneControls> lanes = new EnumMap<>(ConduitKind.class);
    private final List<GhostButton> ghosts = new ArrayList<>();
    private ConduitKind selectedFilter;
    private BagButton filterMode;
    private ConduitFilter shownFilter;
    private Direction shownFace;

    public ConduitScreen(ConduitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, MAIN_WIDTH, 184);
    }

    private static int row(ConduitKind kind) { return 44 + kind.ordinal() * 45; }

    @Override protected void init() {
        super.init();
        leftPos = (width - MAIN_WIDTH - (selectedFilter == null ? 0 : FILTER_WIDTH - 2)) / 2;
        lanes.clear();
        ghosts.clear();
        shownFilter = null;
        for (ConduitKind kind : RESOURCES) lanes.put(kind, new LaneControls(kind));
        if (selectedFilter != null) {
            int x = filterX() - leftPos, y = filterY() - topPos;
            filterMode = action(x + 7, y + 22, 90, this::cycleFilterMode);
            for (int slot = 0; slot < ConduitFilter.SLOT_COUNT; slot++)
                ghosts.add(addRenderableWidget(new GhostButton(filterX() + 26 + slot % 3 * 18,
                        filterY() + 50 + slot / 3 * 18, slot)));
            var done = action(x + 7, y + 134, 90, () -> showFilter(null));
            done.describe(text("done"), text("done"), text("filter.close"), Icon.PREVIOUS, Tone.DARK);
        }
        updateControls();
    }

    private void showFilter(ConduitKind kind) {
        selectedFilter = kind;
        rebuildWidgets();
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (selectedFilter != null && !menu.installed(selectedFilter)) showFilter(null);
        else updateControls();
    }

    private final class LaneControls {
        final ConduitKind kind;
        final BagButton direction, redstone, filter;
        final ItemStack item;
        Direction face;
        ConduitMode mode;
        ConduitRedstone signal;

        LaneControls(ConduitKind kind) {
            this.kind = kind;
            item = AutomationRegistry.conduit(kind).getDefaultInstance();
            int y = row(kind) + 20;
            boolean energy = kind == ConduitKind.ENERGY;
            direction = action(10, y, energy ? 121 : 69, () -> click(10 + kind.ordinal()));
            filter = energy ? null : action(81, y, 50, () -> showFilter(selectedFilter == kind ? null : kind));
            redstone = action(133, y, 73, () -> click(20 + kind.ordinal()));
        }

        void update(Direction side) {
            boolean installed = menu.installed(kind);
            var nextMode = menu.mode(kind, side);
            var nextSignal = menu.redstone(kind, side);
            if (side == face && nextMode == mode && nextSignal == signal && direction.active == installed) return;
            face = side;
            mode = nextMode;
            signal = nextSignal;
            direction.active = redstone.active = installed;
            if (filter != null) {
                filter.active = installed;
                filter.describe(text("filter.button"), text("filter.open", kindName(kind), faceName(side)),
                        text("filter.choose"), Icon.FILTER, selectedFilter == kind ? Tone.GOLD : Tone.PAPER);
            }
            Icon arrow = switch (mode) {
                case EXTRACT -> Icon.TRANSFER_UP;
                case INSERT -> Icon.TRANSFER_DOWN;
                case BOTH -> Icon.DIRECTION;
                case DISABLED -> Icon.STOP;
            };
            String flow = "flow." + mode.name().toLowerCase(Locale.ROOT);
            Component label = modeLabel(kind);
            direction.describe(installed ? text(flow) : text("missing"), label,
                    label.copy().append("\n").append(text(flow + ".help")), arrow,
                    mode == ConduitMode.DISABLED ? Tone.DARK : Tone.TEAL);
            Icon power = switch (signal) {
                case ALWAYS -> Icon.REPEAT;
                case HIGH -> Icon.POWER;
                case LOW -> Icon.STOP;
            };
            String rule = "signal." + signal.name().toLowerCase(Locale.ROOT);
            var name = redstoneLabel(kind);
            redstone.describe(text(rule), name, name.copy().append("\n").append(text(rule + ".help")),
                    power, signal == ConduitRedstone.ALWAYS ? Tone.PAPER : Tone.GOLD);
        }
    }

    private void updateControls() {
        Direction face = menu.selectedFace();
        for (var lane : lanes.values()) lane.update(face);
        if (selectedFilter == null) return;
        ConduitFilter filter = menu.filter(selectedFilter);
        if (shownFilter == filter && face == shownFace) return;
        shownFilter = filter;
        shownFace = face;
        filterMode.active = menu.installed(selectedFilter);
        String key = filter.mode().name().toLowerCase(Locale.ROOT);
        Icon icon = switch (filter.mode()) {
            case OFF -> Icon.POWER;
            case ALLOW -> Icon.FILTER_ALLOW;
            case BLOCK -> Icon.FILTER_BLOCK;
        };
        var label = filterModeLabel();
        filterMode.describe(text("filter.action." + key), label,
                label.copy().append("\n").append(text("filter.help." + key)), icon, switch (filter.mode()) {
                    case OFF -> Tone.PAPER;
                    case ALLOW -> Tone.TEAL;
                    case BLOCK -> Tone.DANGER;
                });
        ghosts.forEach(GhostButton::refresh);
    }

    public Optional<ConduitKind> selectedFilterKind() { return Optional.ofNullable(selectedFilter); }

    public Optional<ScreenRectangle> filterPanelBounds() {
        return panelVisible() ? Optional.of(new ScreenRectangle(filterX(), filterY(), FILTER_WIDTH, FILTER_HEIGHT)) : Optional.empty();
    }

    public List<FilterTarget> filterTargets() {
        return panelVisible() ? ghosts.stream().map(ghost -> new FilterTarget(selectedFilter, ghost.slot,
                new ScreenRectangle(ghost.getX(), ghost.getY(), ghost.getWidth(), ghost.getHeight()))).toList() : List.of();
    }

    /** Optional ingredient-browser integrations submit only an ID; the server owns the mutation. */
    public boolean acceptItem(int slot, Identifier id) {
        if (id == null || selectedFilter != ConduitKind.ITEM || !validContext()) return false;
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null || item == Items.AIR || !item.isEnabled(minecraft.level.enabledFeatures())) return false;
        return send(ConduitFilterAction.Operation.SET_ENTRY, slot, Optional.of(id));
    }

    public boolean acceptFluid(int slot, Identifier id) {
        if (id == null || selectedFilter != ConduitKind.FLUID || !validContext()) return false;
        return FluidPresentation.canonical(id).map(canonical ->
                send(ConduitFilterAction.Operation.SET_ENTRY, slot, Optional.of(canonical))).orElse(false);
    }

    private boolean validContext() {
        return minecraft != null && minecraft.player != null && minecraft.level != null && minecraft.getConnection() != null
                && minecraft.player.isAlive() && minecraft.player.containerMenu == menu;
    }

    private boolean panelVisible() {
        return selectedFilter != null && validContext() && minecraft.gui.screen() == this && menu.installed(selectedFilter);
    }

    private boolean send(ConduitFilterAction.Operation operation, int index, Optional<Identifier> resource) {
        if (!validContext() || selectedFilter == null || selectedFilter == ConduitKind.ENERGY || !menu.installed(selectedFilter)
                || !ClientPlayNetworking.canSend(ConduitFilterAction.TYPE)) return false;
        int bound = operation == ConduitFilterAction.Operation.SET_MODE ? ConduitFilterMode.values().length : ConduitFilter.SLOT_COUNT;
        if (index < 0 || index >= bound) return false;
        ClientPlayNetworking.send(new ConduitFilterAction(menu.containerId, selectedFilter, operation, index, resource));
        return true;
    }

    private void cycleFilterMode() {
        if (selectedFilter != null) send(ConduitFilterAction.Operation.SET_MODE,
                (menu.filter(selectedFilter).mode().ordinal() + 1) % ConduitFilterMode.values().length, Optional.empty());
    }

    private void openPicker(int slot) {
        if (selectedFilter == null || !validContext()) return;
        ConduitKind kind = selectedFilter;
        if (kind == ConduitKind.ITEM) RecipeBrowserClient.openItemPicker(this,
                () -> validContext() && selectedFilter == kind && menu.installed(kind), id -> acceptItem(slot, id));
        else if (kind == ConduitKind.FLUID) RecipeBrowserClient.openFluidPicker(this,
                () -> validContext() && selectedFilter == kind && menu.installed(kind), id -> acceptFluid(slot, id));
    }

    private int filterX() { return leftPos + MAIN_WIDTH - 2; }
    private int filterY() { return topPos + 20; }

    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        boolean overFilter = selectedFilter != null && mouseX >= filterX() && mouseX < filterX() + FILTER_WIDTH
                && mouseY >= filterY() && mouseY < filterY() + FILTER_HEIGHT;
        return !overFilter && super.hasClickedOutside(mouseX, mouseY, left, top);
    }

    private Component filterModeLabel() {
        return text("filter.mode", kindName(selectedFilter), faceName(menu.selectedFace()),
                text("filter.mode." + menu.filter(selectedFilter).mode().name().toLowerCase(Locale.ROOT)));
    }
    private Component modeLabel(ConduitKind kind) {
        return text("lane_mode", kindName(kind), faceName(menu.selectedFace()),
                text("mode." + menu.mode(kind, menu.selectedFace()).name().toLowerCase(Locale.ROOT)));
    }
    private Component redstoneLabel(ConduitKind kind) {
        return text("lane_redstone", kindName(kind), faceName(menu.selectedFace()),
                text("redstone." + menu.redstone(kind, menu.selectedFace()).name().toLowerCase(Locale.ROOT)));
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        // The plate the player touched owns the side. The compass is a label.
        BackpackStyle.frame(g, leftPos + 7, topPos + 20, 20, 20, BackpackStyle.Surface.PANEL);
        ConduitFaceButton.paintGlyph(g, leftPos + 7, topPos + 20, menu.selectedFace());
        g.text(font, BackpackStyle.fit(text("plate", faceName(menu.selectedFace())), font, MAIN_WIDTH - 40),
                leftPos + 32, topPos + 26, 0xFFFFF2D4, false);
        if (isHovering(7, 20, 200, 20, mouseX, mouseY))
            setWrappedTooltip(g, text("face", faceName(menu.selectedFace())), mouseX, mouseY);
        for (ConduitKind kind : RESOURCES) {
            int y = row(kind);
            BackpackStyle.frame(g, leftPos + 6, topPos + y, MAIN_WIDTH - 12, 43, BackpackStyle.Surface.PANEL);
            g.fakeItem(lanes.get(kind).item, leftPos + 10, topPos + y + 3);
            int count = menu.networkSize(kind);
            Component summary = !menu.installed(kind) ? text("absent") : menu.oversized(kind) ? text("too_large")
                    : count == 0 ? text("finding") : text(count == 1 ? "pipe" : "pipes", count);
            var line = text("connections", resource(kind), summary);
            int color = menu.oversized(kind) ? 0xFF9B251D : BackpackStyle.PANEL_TEXT;
            g.text(font, BackpackStyle.fit(line, font, 104), leftPos + 28, topPos + y + 7, color, false);
            centered(g, text("signal.label"), 169, y + 7, 72);
            if (isHovering(8, y + 2, 124, 17, mouseX, mouseY)) {
                Component label = !menu.installed(kind) ? text("absent") : menu.oversized(kind)
                        ? text("oversized", kindName(kind)) : text("network", kindName(kind), count);
                setWrappedTooltip(g, label, mouseX, mouseY);
            }
        }
        if (selectedFilter != null) {
            int x = filterX() - leftPos + FILTER_WIDTH / 2;
            BackpackStyle.frame(g, filterX(), filterY(), FILTER_WIDTH, FILTER_HEIGHT, BackpackStyle.Surface.PANEL);
            BackpackStyle.frame(g, filterX() + 3, filterY() + 3, FILTER_WIDTH - 6, 15, BackpackStyle.Surface.TITLE);
            centered(g, text(selectedFilter == ConduitKind.ITEM ? "filter.items" : "filter.liquids"), x, 27, 92);
            var current = menu.filter(selectedFilter);
            boolean empty = current.entries().isEmpty();
            String policy = switch (current.mode()) {
                case OFF -> "all";
                case ALLOW -> empty ? "none" : "only";
                case BLOCK -> empty ? "all" : "skip";
            };
            centered(g, text("filter.result." + policy), x, 130, 96);
            centered(g, text(empty ? "filter.add" : "filter.remove"), x, 142, 96);
        }
    }

    @Override protected Component headerTooltip() { return text("conduit_help"); }

    private final class GhostButton extends AbstractButton {
        private final int slot;

        GhostButton(int x, int y, int slot) {
            super(x, y, 16, 16, Component.empty());
            this.slot = slot;
        }

        void refresh() {
            if (selectedFilter == null) return;
            active = menu.installed(selectedFilter);
            Component value = menu.filter(selectedFilter).entry(slot).map(id -> selectedFilter == ConduitKind.ITEM
                    ? BuiltInRegistries.ITEM.getOptional(id).map(Item::getDefaultInstance).map(ItemStack::getHoverName)
                    .orElseGet(() -> Component.literal(id.toString())) : FluidPresentation.name(id)).orElseGet(() -> text("filter.empty"));
            Component label = text("filter.slot", kindName(selectedFilter), faceName(menu.selectedFace()), slot + 1, value);
            setMessage(label);
            var help = label.copy().append("\n").append(text("filter.ghost_help"));
            menu.filter(selectedFilter).entry(slot).ifPresent(id -> help.append("\n").append(id.toString()));
            setTooltip(Tooltip.create(help));
        }

        @Override protected boolean isValidClickButton(MouseButtonInfo button) {
            return button.button() == InputConstants.MOUSE_BUTTON_LEFT || button.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        }

        @Override public void onPress(InputWithModifiers input) {
            if (input instanceof MouseButtonEvent mouse && mouse.button() == InputConstants.MOUSE_BUTTON_RIGHT)
                send(ConduitFilterAction.Operation.CLEAR_ENTRY, slot, Optional.empty());
            else openPicker(slot);
        }

        @Override public boolean keyPressed(KeyEvent event) {
            if (event.key() == InputConstants.KEY_DELETE || event.key() == InputConstants.KEY_BACKSPACE) {
                send(ConduitFilterAction.Operation.CLEAR_ENTRY, slot, Optional.empty());
                return true;
            }
            return super.keyPressed(event);
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
            BackpackStyle.slot(g, getX(), getY(), true);
            var id = selectedFilter == null ? Optional.<Identifier>empty() : menu.filter(selectedFilter).entry(slot);
            g.enableScissor(getX(), getY(), getRight(), getBottom());
            try {
                if (id.isPresent()) {
                    if (selectedFilter == ConduitKind.FLUID) FluidPresentation.draw(g, id.get(), getX(), getY());
                    else g.fakeItem(BuiltInRegistries.ITEM.getOptional(id.get()).map(Item::getDefaultInstance)
                            .orElseGet(Items.BARRIER::getDefaultInstance), getX(), getY());
                } else {
                    g.fill(getX() + 7, getY() + 4, getX() + 9, getY() + 12, 0xFFC9B990);
                    g.fill(getX() + 4, getY() + 7, getX() + 12, getY() + 9, 0xFFC9B990);
                }
            } finally { g.disableScissor(); }
            if ((isHovered() || isFocused())) g.outline(getX() - 1, getY() - 1, 18, 18, 0xFFFFD375);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput narration) { defaultButtonNarrationText(narration); }
    }
    private static Component kindName(ConduitKind kind) {
        return Component.translatable("item.fabricated_backpacks." + kind.name().toLowerCase(Locale.ROOT) + "_conduit");
    }
}
