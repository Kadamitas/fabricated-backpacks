package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.upgrade.AlchemyRuntime;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public final class SlotRulesScreen extends UpgradePage {
    private static final int PAGE_SIZE = 6;
    private final boolean alchemy;
    private final List<Row> rows = new ArrayList<>();
    private int page;
    private record Row(int slot, BagButton condition, BagButton lower, BagButton higher) {}

    SlotRulesScreen(UpgradePage parent) {
        super(parent, parent.kind.family().equals("alchemy") ? "When to drink" : "Where to refill");
        alchemy = kind.family().equals("alchemy");
    }
    @Override void buildPage() {
        rows.clear();
        int count = menu.selected().map(upgrade -> menu.bag().filterSlots(upgrade)).orElse(0);
        int pages = Math.max(1, Math.ceilDiv(count, PAGE_SIZE));
        page = Math.clamp(page, 0, pages - 1);
        for (int slot = page * PAGE_SIZE; slot < Math.min(count, (page + 1) * PAGE_SIZE); slot++) {
            int selected = slot, y = 47 + rows.size() * 23;
            var condition = button("", 12, y, alchemy ? 206 : FULL, null, Tone.PAPER,
                    () -> act((alchemy ? "alchemy_condition:" : "refill_target:") + selected)).left()
                    .hint(alchemy ? "Click to change when this potion is used." : "Click to choose which spot to refill.");
            var lower = alchemy ? button("−", 224, y, 31, null, Tone.PAPER, () -> act("alchemy_health:" + selected + ":-5"))
                    .hint("Wait for 5% less health before drinking.") : null;
            var higher = alchemy ? button("+", 261, y, 31, null, Tone.PAPER, () -> act("alchemy_health:" + selected + ":5"))
                    .hint("Drink with 5% more health left.") : null;
            rows.add(new Row(slot, condition, lower, higher));
        }
        pages(page, pages, value -> page = value);
    }
    @Override void updatePage() {
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return;
        var settings = menu.bag().settings(upgrade);
        for (var row : rows) {
            int slot = row.slot();
            var item = menu.bag().ghost(upgrade, slot);
            String setting = settings.getStringOr((alchemy ? "alchemy_condition_" : "refill_target_") + slot,
                    alchemy ? AlchemyRuntime.defaultCondition(item).name() : "ANY");
            int health = settings.getIntOr("alchemy_health_" + slot, 75);
            row.condition().active = !item.isEmpty();
            row.condition().item(item).label((slot + 1) + ". " + (item.isEmpty() ? "Pick an item first" : describe(setting, health)));
            if (alchemy) {
                boolean hurt = !item.isEmpty() && setting.equals("HURT");
                row.lower().active = hurt && health > 0;
                row.higher().active = hurt && health < 100;
            }
        }
    }
    private static String describe(String condition, int health) {
        return switch (condition) {
            case "NEVER" -> "Never";
            case "ALWAYS" -> "Always";
            case "UNDER_WATER" -> "Under water";
            case "ON_FIRE" -> "On fire";
            case "FALLING" -> "While falling";
            case "MINING" -> "While mining";
            case "SPRINTING" -> "While running";
            case "HURT" -> "Health below " + health + "%";
            case "NEGATIVE_EFFECT" -> "With a harmful effect";
            case "ANY" -> "Any free spot";
            case "MAIN_HAND" -> "Main hand";
            case "OFF_HAND" -> "Other hand";
            default -> condition.startsWith("HOTBAR_") ? "Hotbar spot " + condition.substring(7) : "Choose";
        };
    }
    @Override void drawPage(GuiGraphicsExtractor g) { label(g, "First pick items in the blue boxes on the bag.", 12, 32); }
}
