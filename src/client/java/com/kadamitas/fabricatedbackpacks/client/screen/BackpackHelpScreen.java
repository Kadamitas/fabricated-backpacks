package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** An illustrated, optional guide. Use the player's rebound keys rather than assuming the defaults. */
final class BackpackHelpScreen extends BagPage {
    private final ItemStack apple = new ItemStack(Items.APPLE);
    private final ItemStack upgrade = new ItemStack(BackpackRegistry.item(UpgradeKind.MAGNET));
    private final String[][] steps = {
            {"Pack an item", "Click an item. Click a space in the bag.", "Shift-click moves it in one go."},
            {"Wear a bag", "Go to Settings and pick Wear a bag.", "Put your bag in the top box."},
            {"Add a power", "Put an upgrade in a + box on the left.", "Pick its name on the right to use it."}
    };
    BackpackHelpScreen(BackpackScreen bag) { super(bag, "How to use your bag"); }
    @Override void buildPage() { back(); }
    private String keys() {
        return "Open bag [" + key("open") + "]     Wear [" + key("equipment") + "]     Recipes [" + key("browser") + "]";
    }
    private String key(String key) {
        return KeyMapping.createNameSupplier("key.fabricated_backpacks." + key).get().getString();
    }
    @Override public Component getNarrationMessage() {
        var result = title.copy();
        for (String[] step : steps) result.append(". " + String.join(". ", step));
        return result.append(". " + keys());
    }
    @Override void drawPage(GuiGraphicsExtractor g) {
        for (int i = 0; i < steps.length; i++) {
            int y = 31 + 46 * i;
            BackpackStyle.frame(g, left + 10, top + y, WIDTH - 20, 43, BackpackStyle.Surface.PANEL);
            int x = left + 17, itemY = top + y + 13;
            g.fakeItem(i == 0 ? apple : i == 1 ? menu.bag().stack() : upgrade, x, itemY);
            Icon.NEXT.paint(g, x + 20, itemY + 4, BackpackStyle.TITLE_TEXT);
            if (i == 0) g.fakeItem(menu.bag().stack(), x + 34, itemY);
            else if (i == 1) BackpackStyle.slot(g, x + 34, itemY, false);
            else BackpackStyle.emptyUpgradeSlot(g, x + 34, itemY);
            g.text(font, steps[i][0], left + 75, top + y + 6, 0xff164b44, false);
            label(g, steps[i][1], 75, y + 18);
            label(g, steps[i][2], 75, y + 29);
        }
        centered(g, font.plainSubstrByWidth(keys(), FULL), 174);
    }
}
