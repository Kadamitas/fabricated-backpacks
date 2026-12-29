package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Mark examples without moving the items or changing any per-row targets and conditions. */
final class RuleFilterScreen extends UpgradePage {
    private static final int PAGE_SIZE = 6;
    private final List<BagButton> rows = new ArrayList<>();
    private int page;
    private String description = "";

    RuleFilterScreen(UpgradePage previous) { super(previous, "Pick items to filter"); }

    @Override void buildPage() {
        rows.clear();
        int count = menu.selected().map(upgrade -> menu.bag().filterSlots(upgrade)).orElse(0);
        int pages = Math.max(1, Math.ceilDiv(count, PAGE_SIZE));
        page = Math.clamp(page, 0, pages - 1);
        for (int slot = page * PAGE_SIZE; slot < Math.min(count, (page + 1) * PAGE_SIZE); slot++) {
            int row = slot;
            rows.add(button("", 12, 48 + rows.size() * 23, FULL, null, Tone.PAPER, () -> act("filter_row:" + row)).left());
        }
        pages(page, pages, value -> page = value);
    }

    @Override void updatePage() {
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return;
        var state = menu.bag().settings(upgrade);
        var selected = UpgradeFilters.filterRows(menu.bag(), upgrade, state);
        boolean usesRows = !state.getStringOr("filter_mode", "BLOCK").equals("CONTENTS")
                && (!state.getStringOr("filter_match", "ITEM").equals("TAGS")
                || state.getBooleanOr("match_damage", false) || state.getBooleanOr("match_components", false));
        description = !usesRows ? "Your filter uses groups or saved spots instead." :
                state.getStringOr("filter_mode", "BLOCK").equals("BLOCK") ? "Skip items on this list." : "Use only items on this list.";
        for (int i = 0; i < rows.size(); i++) {
            int row = page * PAGE_SIZE + i;
            var item = menu.bag().ghost(upgrade, row);
            boolean marked = selected.get(row) && !item.isEmpty();
            String label = item.isEmpty() ? "Pick an item in the blue boxes first" :
                    (marked ? "On list  •  " : "Add  •  ") + item.getHoverName().getString();
            rows.get(i).item(item).label((row + 1) + ". " + label).tone(marked ? Tone.TEAL : Tone.PAPER).active = usesRows && !item.isEmpty();
        }
    }
    @Override void drawPage(GuiGraphicsExtractor g) { label(g, description, 12, 32); }
}
