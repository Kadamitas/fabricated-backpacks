package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Make the scope explicit before a click can move an entire inventory. */
final class MoveItemsScreen extends BagPage {
    private final boolean intoBag;

    MoveItemsScreen(BackpackScreen bag, boolean intoBag) {
        super(bag, intoBag ? "Put items in the bag" : "Take items out of the bag");
        this.intoBag = intoBag;
    }

    @Override void buildPage() {
        choice("Only matching items", intoBag ? "Add more of what the bag already holds." : "Take more of the things you already have.",
                54, Icon.FILTER, () -> move(false));
        choice(intoBag ? "Pack everything" : "Take everything", "Move as much as will fit.",
                86, intoBag ? Icon.TRANSFER_UP : Icon.TRANSFER_DOWN, () -> move(true));
        back();
    }
    @Override void drawPage(GuiGraphicsExtractor g) {
        centered(g, intoBag ? "What should go into your bag?" : "What should come out of your bag?", 34);
        centered(g, "Your hotbar and armor stay put.", 130);
        centered(g, intoBag ? "Saved spots count as matches too." : "Pinned items and infinite supplies stay in the bag.", 144);
        centered(g, "You can also Shift-click one stack at a time.", 166);
    }
    private void move(boolean all) {
        send(intoBag ? "bulk_store" : "bulk_take", all ? 1 : 0, "");
        backToBag();
    }
}
