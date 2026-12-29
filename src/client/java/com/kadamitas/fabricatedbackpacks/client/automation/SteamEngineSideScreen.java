package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineSideMenu;
import com.kadamitas.fabricatedbackpacks.automation.engine.EngineSideMode;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Native machine-side settings: only synchronized modes, never virtual resource slots. */
public final class SteamEngineSideScreen extends AutomationScreen<SteamEngineSideMenu> {
    private static final Map<ConduitKind, ItemStack> RESOURCE_ICONS = Map.of(
            ConduitKind.ITEM, Items.CHEST.getDefaultInstance(),
            ConduitKind.FLUID, Items.WATER_BUCKET.getDefaultInstance(),
            ConduitKind.ENERGY, Items.REDSTONE.getDefaultInstance());
    private final Map<Direction, ConduitFaceButton> faces = new EnumMap<>(Direction.class);
    private final Map<ConduitKind, BagButton> modes = new EnumMap<>(ConduitKind.class);
    private final Map<ConduitKind, EngineSideMode> shown = new EnumMap<>(ConduitKind.class);
    private Direction currentFace;

    public SteamEngineSideScreen(SteamEngineSideMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 268, 192);
    }

    @Override protected void init() {
        super.init();
        faces.clear();
        modes.clear();
        shown.clear();
        currentFace = null;
        for (Direction face : FACES) {
            int col = face.ordinal() % 3, row = face.ordinal() / 3;
            var button = new ConduitFaceButton(leftPos + 8 + col * 85, topPos + 35 + row * 23,
                    text("face", faceName(face)), face, () -> click(face.ordinal()));
            faces.put(face, addRenderableWidget(button));
        }
        for (ConduitKind kind : RESOURCES)
            modes.put(kind, action(124, 98 + kind.ordinal() * 29, 132, () -> click(10 + kind.ordinal())));
        updateControls();
    }


    @Override protected void containerTick() {
        super.containerTick();
        updateControls();
    }

    private void updateControls() {
        Direction face = menu.selectedFace();
        if (face != currentFace) {
            currentFace = face;
            shown.clear();
            faces.forEach((side, button) -> button.selected(side == face));
        }
        for (ConduitKind kind : RESOURCES) {
            var mode = menu.mode(kind, face);
            if (shown.put(kind, mode) == mode) continue;
            String key = "engine." + mode.name().toLowerCase(Locale.ROOT);
            Icon icon = switch (mode) {
                case INPUT -> Icon.TRANSFER_DOWN;
                case OUTPUT -> Icon.TRANSFER_UP;
                case BOTH -> Icon.DIRECTION;
                case DISABLED -> Icon.STOP;
            };
            modes.get(kind).describe(text(key), modeLabel(kind), text(key + ".help"), icon,
                    mode == EngineSideMode.DISABLED ? Tone.DARK : Tone.TEAL);
        }
    }

    private Component modeLabel(ConduitKind kind) {
        return text("lane_mode", text("resource." + kind.name().toLowerCase(Locale.ROOT)),
                faceName(menu.selectedFace()),
                text("engine_mode." + menu.mode(kind, menu.selectedFace()).name().toLowerCase(Locale.ROOT)));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        centered(g, text("sides.pick"), imageWidth / 2, 22, imageWidth - 12, 0xFFFFF2D4);
        centered(g, text("sides.change", faceName(menu.selectedFace())), imageWidth / 2, 82, imageWidth - 12, 0xFFFFF2D4);
        for (ConduitKind kind : RESOURCES) {
            int y = 95 + kind.ordinal() * 29;
            BackpackStyle.frame(g, leftPos + 8, topPos + y, imageWidth - 16, 26, BackpackStyle.Surface.PANEL);
            g.fakeItem(RESOURCE_ICONS.get(kind), leftPos + 15, topPos + y + 5);
            g.text(font, kind == ConduitKind.FLUID ? text("label.water") : resource(kind),
                    leftPos + 39, topPos + y + 9, BackpackStyle.PANEL_TEXT, false);
            if (isHovering(12, y + 2, 110, 22, mouseX, mouseY))
                setWrappedTooltip(g, modeLabel(kind), mouseX, mouseY);
        }
    }
}
