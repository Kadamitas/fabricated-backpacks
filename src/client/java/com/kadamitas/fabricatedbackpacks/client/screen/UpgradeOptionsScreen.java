package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/** Show the current choice and its effect together, without requiring a keyboard modifier. */
public final class UpgradeOptionsScreen extends UpgradePage {
    private static final int PAGE_SIZE = 5;
    private final List<String> actions;
    private final List<BagButton> buttons = new ArrayList<>();
    private int page;
    private CustomData observed;
    private CompoundTag preferences;

    UpgradeOptionsScreen(BackpackScreen bag, InstalledUpgrade upgrade) {
        super(bag, upgrade, UpgradeControls.title(upgrade.kind()) + " options");
        actions = UpgradeControls.actions(menu.bag(), upgrade);
    }

    @Override void buildPage() {
        buttons.clear();
        observed = null;
        for (int index = page * PAGE_SIZE; index < Math.min((page + 1) * PAGE_SIZE, actions.size()); index++) {
            String action = actions.get(index);
            buttons.add(choice("", "", 31 + buttons.size() * 31, null, () -> activate(action)));
        }
        pages(page, Math.ceilDiv(actions.size(), PAGE_SIZE), value -> page = value);
    }

    private void activate(String action) {
        if (!current()) return;
        switch (action) {
            case "tags", "input_tags" -> minecraft.gui.setScreen(new FilterTagsScreen(this, action.equals("input_tags")));
            case "fluids" -> minecraft.gui.setScreen(new VoidFluidFiltersScreen(this));
            case "filter_rows" -> minecraft.gui.setScreen(new RuleFilterScreen(this));
            case "slot_rules" -> minecraft.gui.setScreen(new SlotRulesScreen(this));
            default -> act(action);
        }
    }

    @Override void updatePage() {
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return;
        var state = upgrade.stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (observed == state && preferences == settings()) return;
        observed = state;
        preferences = settings();
        var values = state.copyTag();
        for (int row = 0; row < buttons.size(); row++) {
            String action = actions.get(page * PAGE_SIZE + row);
            var presentation = UpgradeControls.presentation(action, kind, action.startsWith("inception_") ? preferences : values);
            var tone = action.equals("void_mode") ? Tone.DANGER : presentation.selected() ? Tone.TEAL : Tone.PAPER;
            var button = buttons.get(row).icon(presentation.icon()).label(presentation.label()).detail(presentation.help()).tone(tone);
            if (action.equals("claim_xp"))
                button.active = com.kadamitas.fabricatedbackpacks.upgrade.CookingRuntime.availableExperience(values) > 0
                        || !values.getCompoundOrEmpty("recipes_used").isEmpty();
        }
    }
}
