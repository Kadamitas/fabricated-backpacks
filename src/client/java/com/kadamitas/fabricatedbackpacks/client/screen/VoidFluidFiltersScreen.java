package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.resource.FluidFilters;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.ArrayList;
import java.util.List;

final class VoidFluidFiltersScreen extends UpgradePage {
    private static final int PAGE_SIZE = 6;
    private final List<BagButton> rows = new ArrayList<>();
    private final List<BagButton> clear = new ArrayList<>();
    private int page;
    private List<?> observed;

    VoidFluidFiltersScreen(UpgradePage parent) { super(parent, "Choose liquids for the trash"); }

    @Override void buildPage() {
        rows.clear();
        clear.clear();
        observed = null;
        int count = menu.selected().map(upgrade -> menu.bag().filterSlots(upgrade)).orElse(0);
        int pages = Math.max(1, Math.ceilDiv(count, PAGE_SIZE));
        page = Math.clamp(page, 0, pages - 1);
        for (int index = page * PAGE_SIZE; index < Math.min(count, (page + 1) * PAGE_SIZE); index++) {
            int row = index;
            int y = 55 + rows.size() * 22;
            rows.add(button("", 12, y, FULL - 61, Icon.DROP, Tone.PAPER, () -> pick(row)).left());
            clear.add(button("Clear", WIDTH - 69, y, 57, Icon.MINUS, Tone.DARK, () -> act("fluid_filter:" + row)));
        }
        pages(page, pages, value -> page = value);
    }

    private void pick(int row) {
        if (!menu.getCarried().isEmpty()) act("fluid_filter:" + row);
        else RecipeBrowserClient.openFluidPicker(this, this::current,
                id -> RecipeBrowserClient.selectExample(id, menu.containerId, row, true));
    }

    @Override void updatePage() {
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return;
        var liquids = FluidFilters.entries(upgrade);
        if (observed == liquids) return;
        observed = liquids;
        for (int i = 0; i < rows.size(); i++) {
            int row = page * PAGE_SIZE + i;
            var description = ResourceRuntime.fluidFilterDescription(menu.bag(), menu.selectedSlot(), row).getString();
            rows.get(i).label(description).hint(description);
            clear.get(i).active = menu.getCarried().isEmpty() && row < liquids.size() && !liquids.get(row).isBlank();
        }
    }
    @Override void drawPage(GuiGraphicsExtractor g) {
        label(g, "Pick a liquid or click with a full bucket.", 12, 31);
        label(g, "Trash can destroy liquids for good.", 12, 42);
    }
}
