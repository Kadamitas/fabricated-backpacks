package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.network.MenuAction;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

import java.util.ArrayList;
import java.util.List;

/** Start with recognizable tasks. Detailed choices are one page deeper. */
public final class BackpackSettingsScreen extends BagPage {
    private EditBox name;
    private String draft;

    public BackpackSettingsScreen(BackpackScreen previous) { super(previous, "Bag settings"); }

    @Override void buildPage() {
        name = field("Bag name", 12, 43, 200, draft == null ? menu.bag().stack().getHoverName().getString() : draft,
                50, "Type a name for this bag. Leave it empty to use its old name.");
        name.setResponder(value -> draft = value);
        button("Rename", 218, 42, 74, null, Tone.TEAL, () -> {
            send("rename", 0, name.getValue());
            backToBag();
        }).hint("Use the name on the left. Clear the box first to use the default name.");
        choice("Organize my bag", "Sort, save spots and pin items in place.", 69, Icon.SORT,
                () -> minecraft.gui.setScreen(new StorageToolsScreen(this)));
        choice("Decorate my bag", "Show an item on the front pocket.", 100, Icon.BAG,
                () -> minecraft.gui.setScreen(new FrontPocketScreen(this)));
        choice("How my bag works", "Search, upgrades, moving items and sharing.", 131, Icon.SETTINGS,
                () -> minecraft.gui.setScreen(new Behavior(this)));
        button("Wear a bag", 12, 162, 136, Icon.BAG, Tone.PAPER, () ->
                ClientPlayNetworking.send(new MenuAction(-1, "equipment", 0, 0, "")))
                .hint("Put a backpack on or take it off. Your armor stays on.");
        button("Saved settings", 156, 162, 136, Icon.MEMORY, Tone.PAPER, () ->
                minecraft.gui.setScreen(new SavedSettingsScreen(this))).hint("Save these choices or copy them to another bag.");
        back();
    }
    @Override void drawPage(GuiGraphicsExtractor g) { label(g, "Bag name", 12, 30); }

    private static final class Behavior extends BagPage {
        private record Toggle(String key, String label, boolean initial, BagButton button) {}
        private final List<Toggle> toggles = new ArrayList<>();

        Behavior(BagPage parent) { super(parent, "How my bag works"); }
        @Override void buildPage() {
            toggles.clear();
            toggle("keep_search", "Remember my search", true, "Find the same items when I open this bag again.", Icon.SEARCH);
            toggle("keep_tab", "Reopen my upgrade", true, "Start on the upgrade I last used.", Icon.GEAR);
            toggle("shift_into_tab", "Fill upgrades first", false, "Shift-click tries the open upgrade before the bag.", Icon.TRANSFER_UP);
            toggle("memory_components", "Exact matches", false, "Saved spots also check names, wear and powers.", Icon.MEMORY);
            toggle("share_access", "Share my worn bag", false, "Nearby players can open it and take items.", Icon.BAG);
            back();
        }
        private void toggle(String key, String name, boolean initial, String detail, Icon icon) {
            var button = choice(name, detail, 31 + toggles.size() * 31, icon, () -> send("setting", 0, key));
            if (key.equals("share_access"))
                button.hint("Only players who can see you can open the bag. Your server must also allow sharing.");
            toggles.add(new Toggle(key, name, initial, button));
        }
        @Override void updatePage() {
            for (var toggle : toggles) {
                boolean on = settings().getBooleanOr(toggle.key(), toggle.initial());
                toggle.button().label(toggle.label() + (on ? "  •  On" : "  •  Off"))
                        .tone(on ? toggle.key().equals("share_access") ? Tone.DANGER : Tone.TEAL : Tone.PAPER);
            }
        }
    }
}
