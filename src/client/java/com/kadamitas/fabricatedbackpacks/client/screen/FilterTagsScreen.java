package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.upgrade.FilterTags;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Browse the server's synced tags, keeping raw tag IDs available for data packs. */
public final class FilterTagsScreen extends UpgradePage {
    private static final List<String> COMMON = List.of("minecraft:water", "minecraft:lava", "minecraft:logs",
            "minecraft:planks", "minecraft:wool", "minecraft:pickaxes", "minecraft:flowers", "minecraft:coal_ores");
    private final Map<String, ItemStack> examples = new LinkedHashMap<>();
    private final BagButton[] rows = new BagButton[4];
    private final String prefix;
    private final boolean liquids;
    private CustomData observed;
    private List<String> results = List.of();
    private Set<String> selected = Set.of();
    private BagButton use, apply, prev, next;
    private String input = "";
    private int page, pages;
    private String status = "";

    FilterTagsScreen(UpgradePage parent, boolean cookingInput) {
        super(parent, parent.kind == UpgradeKind.ADVANCED_PUMP ? "Choose liquid groups" : "Choose item groups");
        prefix = cookingInput ? "input_" : "";
        liquids = kind == UpgradeKind.ADVANCED_PUMP;
        if (liquids) BuiltInRegistries.FLUID.getTags().filter(group -> group.size() > 0).forEach(group ->
                examples.put(group.key().location().toString(), BuiltInRegistries.ITEM.getValue(group.get(0).value().getBucket()).getDefaultInstance()));
        else BuiltInRegistries.ITEM.getTags().filter(group -> group.size() > 0).forEach(group ->
                examples.put(group.key().location().toString(), group.get(0).value().getDefaultInstance()));
    }

    @Override void buildPage() {
        observed = null;
        field(liquids ? "Find water, lava..." : "Find logs, wool...", 12, 46, 190, input, 140,
                "Search by name or enter the full tag ID.").setResponder(value -> {
            input = value;
            page = 0;
            search();
        });
        apply = button("Add tag", 208, 45, 84, null, Tone.PAPER, () -> toggle(query()));
        use = button("Use groups", 12, 67, 106, Icon.TAG, Tone.TEAL, () -> act(prefix + "use_groups"));
        for (int i = 0; i < rows.length; i++) {
            int row = i;
            rows[i] = button("", 12, 90 + row * 24, FULL, null, Tone.PAPER,
                    () -> toggle(results.get(page * rows.length + row))).left();
        }
        prev = button("Prev page", 12, FOOTER, 65, Icon.PREVIOUS, Tone.PAPER, () -> turn(-1));
        next = button("Next page", 80, FOOTER, 65, Icon.NEXT, Tone.PAPER, () -> turn(1));
        button("Back", 156, FOOTER, 136, Icon.PREVIOUS, Tone.DARK, this::onClose);
    }

    private void turn(int step) { page = Math.floorMod(page + step, pages); refresh(); }
    private void toggle(String id) { act(prefix + "tag:" + id); }
    private String query() { return input.strip().toLowerCase(Locale.ROOT).replaceFirst("^#", ""); }
    private String name(String id) {
        var tag = Identifier.tryParse(id);
        if (tag == null || tag.getPath().isEmpty()) return id;
        String path = tag.getPath().replace('_', ' ').replace('/', ' ');
        String fallback = Character.toUpperCase(path.charAt(0)) + path.substring(1);
        String key = "tag." + (liquids ? "fluid." : "item.") + tag.getNamespace() + "." + tag.getPath().replace('/', '.');
        String label = Component.translatableWithFallback(key, fallback).getString();
        return tag.getNamespace().equals("minecraft") ? label : label + " (" + tag.getNamespace() + ")";
    }
    private void search() {
        String query = query();
        var choices = new ArrayList<>(examples.keySet());
        for (String id : selected) if (!examples.containsKey(id)) choices.add(id);
        choices.removeIf(id -> !id.contains(query) && !name(id).toLowerCase(Locale.ROOT).contains(query));
        choices.sort(Comparator.<String>comparingInt(id -> {
            if (selected.contains(id)) return -1;
            int common = COMMON.indexOf(id);
            return common < 0 ? COMMON.size() : common;
        }).thenComparing(Comparator.naturalOrder()));
        results = choices;
        pages = Math.max(1, Math.ceilDiv(results.size(), rows.length));
        page = Math.min(page, pages - 1);
        apply.label(selected.contains(query) ? "Remove tag" : "Add tag")
                .hint("For a full tag ID, like " + (liquids ? "minecraft:water" : "minecraft:logs"))
                .active = query.contains(":") && Identifier.tryParse(query) != null && allowed(query);
        refresh();
    }
    private boolean allowed(String id) { return selected.contains(id) || selected.size() < FilterTags.LIMIT; }

    private void refresh() {
        prev.active = next.active = pages > 1;
        for (int i = 0; i < rows.length; i++) {
            int index = page * rows.length + i;
            rows[i].setVisible(index < results.size());
            if (index >= results.size()) continue;
            String id = results.get(index);
            boolean picked = selected.contains(id);
            String label = (picked ? "Remove  •  " : "Add  •  ") + name(id);
            rows[i].item(examples.getOrDefault(id, ItemStack.EMPTY)).icon(picked ? Icon.MINUS : Icon.PLUS)
                    .label(label).tone(picked ? Tone.TEAL : Tone.PAPER).hint(id).active = allowed(id);
        }
    }

    @Override void updatePage() {
        var upgrade = menu.selected().orElse(null);
        if (upgrade == null) return;
        var state = upgrade.stack().getOrDefault(BagComponents.SETTINGS, CustomData.EMPTY);
        if (observed == state) return;
        observed = state;
        var settings = state.copyTag();
        selected = FilterTags.read(settings, prefix).ids();
        boolean active = settings.getStringOr(prefix + "filter_match", "ITEM").equals("TAGS");
        if (!active) status = "Choose groups, then turn on Use groups.";
        else if (!selected.isEmpty()) {
            String fallback = com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters.defaultMode(kind, prefix);
            status = settings.getStringOr(prefix + "filter_mode", fallback).equals("BLOCK")
                    ? "Skip the groups you picked." : "Use only the groups you picked.";
        } else if (liquids) status = "Choose a group to move liquid.";
        else status = settings.getStringOr(prefix + "tag_match", "ANY").equals("ALL")
                    ? "All groups with no picks matches every item." : "Pick a group for this filter.";
        use.label(active ? "Groups  •  On" : "Use groups").tone(active ? Tone.TEAL : Tone.GOLD)
                .hint(active ? "Go back to matching single " + (liquids ? "liquids." : "items.") : "Use your chosen groups for matching.")
                .active = active || !selected.isEmpty();
        search();
    }

    @Override void drawPage(GuiGraphicsExtractor g) {
        label(g, selected.size() == FilterTags.LIMIT ? "List full. Remove a group to add another."
                : status, 12, 32);
        label(g, selected.size() + " picked", 127, 73);
        label(g, "Page " + (page + 1) + "/" + pages, 215, 73);
        if (results.isEmpty()) centered(g, "No groups found. Try a shorter name.", 129);
    }
}
