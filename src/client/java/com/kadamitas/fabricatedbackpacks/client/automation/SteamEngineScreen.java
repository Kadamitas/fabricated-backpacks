package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineMenu;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Four real machine slots; gauges are read-only projections of native menu data. */
public final class SteamEngineScreen extends AutomationScreen<SteamEngineMenu> {
    private static final String[] SLOT_LABELS = {"fuel", "water_input", "fuel_remainder", "water_remainder"};
    private final DecimalFormat fluidFormat = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private BagButton enabled;
    private boolean wasEnabled;
    private long statusHoverStart;
    public SteamEngineScreen(SteamEngineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SteamEngineMenu.WIDTH, SteamEngineMenu.HEIGHT);
    }
    @Override protected void init() {
        super.init();
        enabled = action(106, 89, 61, () -> click(0));
        updateControl();
    }

    private void updateControl() {
        wasEnabled = menu.enabled();
        enabled.describe(text(wasEnabled ? "pause" : "start"), text(wasEnabled ? "enabled" : "disabled"),
                text(wasEnabled ? "pause.help" : "start.help"), Icon.POWER, wasEnabled ? Tone.TEAL : Tone.GOLD);
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (wasEnabled != menu.enabled()) updateControl();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        BackpackStyle.frame(g, leftPos + 4, topPos + 19, imageWidth - 8, 94, BackpackStyle.Surface.PANEL);
        BackpackStyle.frame(g, leftPos + 3, topPos + 114, imageWidth - 6, 12, BackpackStyle.Surface.TITLE);
        for (var slot : menu.slots) BackpackStyle.slot(g, leftPos + slot.x, topPos + slot.y, false);
        centered(g, text("label.water"), 22, 24, 34);
        centered(g, text("label.energy"), 154, 24, 34);
        centered(g, text("label.bucket"), 58, 24, 38);
        centered(g, text("label.empty"), 118, 24, 36);
        centered(g, text("fuel"), 58, 56, 38);
        centered(g, text("label.left"), 118, 56, 42);
        gauge(g, 14, 36, 16, 48, menu.waterDroplets(), menu.waterCapacityDroplets(), 0xFF438DB8);
        gauge(g, 146, 36, 16, 48, menu.energy(), menu.energyCapacity(), 0xFFD6AC43);
        Icon.NEXT.paint(g, leftPos + 82, topPos + 38, BackpackStyle.PANEL_TEXT);
        Icon.NEXT.paint(g, leftPos + 82, topPos + 70, BackpackStyle.PANEL_TEXT);
        int burn = menu.burnDuration() <= 0 ? 0 : (int) Math.clamp(48L * menu.burnRemaining() / menu.burnDuration(), 0, 48);
        g.fill(leftPos + 64, topPos + 85, leftPos + 112, topPos + 88, 0xFF504237);
        if (burn > 0) g.fill(leftPos + 64, topPos + 85, leftPos + 64 + burn, topPos + 87, 0xFFDC9B43);
        int lamp = menu.active() ? 0xFF73B955 : 0xFF57483A;
        g.fill(leftPos + 10, topPos + 95, leftPos + 17, topPos + 102, 0xFF3E3024);
        g.fill(leftPos + 11, topPos + 96, leftPos + 16, topPos + 101, lamp);
        String status = "status." + menu.status().name().toLowerCase(Locale.ROOT);
        centered(g, text(status), 61, 95, 84);
        if (isHovering(14, 36, 16, 48, mouseX, mouseY)) setWrappedTooltip(g,
                text("water", millibuckets(menu.waterDroplets()), millibuckets(menu.waterCapacityDroplets())), mouseX, mouseY);
        if (isHovering(146, 36, 16, 48, mouseX, mouseY)) setWrappedTooltip(g,
                text("energy", count(menu.energy()), count(menu.energyCapacity())), mouseX, mouseY);
        if (!isHovering(9, 91, 94, 16, mouseX, mouseY)) statusHoverStart = 0;
        else if (statusHoverStart == 0) statusHoverStart = System.nanoTime();
        else if (System.nanoTime() - statusHoverStart >= 420_000_000L)
            setWrappedTooltip(g, text(status + ".help"), mouseX, mouseY);
        if (isHovering(64, 84, 48, 5, mouseX, mouseY)) setWrappedTooltip(g,
                text("burn", count(menu.burnRemaining()), count(menu.burnDuration())), mouseX, mouseY);
        for (int index = 0; index < SLOT_LABELS.length; index++) {
            var slot = menu.slots.get(index);
            if (!slot.hasItem() && isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY))
                setWrappedTooltip(g, text(SLOT_LABELS[index]), mouseX, mouseY);
        }
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractLabels(g, mouseX, mouseY);
        g.text(font, playerInventoryTitle, 8, 116, BackpackStyle.TITLE_TEXT, false);
    }
    private void gauge(GuiGraphicsExtractor g, int x, int y, int width, int height, long amount, long capacity, int color) {
        int gx = leftPos + x, gy = topPos + y;
        g.fill(gx - 1, gy - 1, gx + width + 1, gy + height + 1, 0xFF3E3024);
        g.fill(gx, gy, gx + width, gy + height, 0xFF302E2B);
        int fill = amount <= 0 || capacity <= 0 ? 0 : Math.max(1, (int) Math.min(height, height * (amount / (double) capacity)));
        if (fill > 0) {
            g.fill(gx, gy + height - fill, gx + width, gy + height, color);
            g.fill(gx + 1, gy + height - fill, gx + 2, gy + height, 0x667FFFFF);
        }
        for (int offset = 9; offset < height; offset += 9) g.fill(gx, gy + offset, gx + 3, gy + offset + 1, 0xFFBCAA87);
    }
    private static String count(long value) { return String.format(Locale.ROOT, "%,d", value); }
    private String millibuckets(long droplets) {
        return fluidFormat.format((double) droplets / FluidAmount.DROPLETS_PER_MB);
    }
}
