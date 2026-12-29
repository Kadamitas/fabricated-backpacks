package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton.Tone;
import com.kadamitas.fabricatedbackpacks.settings.SettingsRuntime;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

import java.util.ArrayList;
import java.util.List;

/** Personal copies and server data packs use the same preview but have different write permissions. */
final class SavedSettingsScreen extends BagPage {
    private EditBox name;
    private BagButton previousName, nextName, save, preview, load, delete, export;
    private String draft = "";
    private List<String> names = List.of();
    private net.minecraft.nbt.CompoundTag observed;

    SavedSettingsScreen(BagPage parent) { super(parent, "Saved settings"); }

    @Override void buildPage() {
        previousName = button("Prev", 12, 55, 46, Icon.PREVIOUS, Tone.PAPER, () -> cycle(-1)).hint("Previous saved name");
        name = field("Name this setup", 64, 56, 176, draft, 80, "Name your save or type a server name like pack:mining.");
        name.setResponder(value -> draft = value);
        nextName = button("Next", 246, 55, 46, Icon.NEXT, Tone.PAPER, () -> cycle(1)).hint("Next saved name");
        save = button("Save", 12, 80, 65, Icon.MEMORY, Tone.TEAL, () -> {
            if (names.contains(draft)) confirm("Replace this save?", "Replace", "template_save");
            else send("template_save", 0, draft);
        }).hint("Save these settings for use on other bags. Start with a letter or number.");
        preview = button("Preview", 81, 80, 71, Icon.SEARCH, Tone.PAPER, () -> send("template_preview", 0, draft))
                .hint("See how many spots and upgrades are in this save.");
        load = button("Load", 156, 80, 65, null, Tone.PAPER, () -> confirm("Change this bag's settings?", "Load", "template_load"))
                .hint("Replace this bag's settings with your saved choices.");
        delete = button("Delete", 225, 80, 67, null, Tone.DANGER, () -> confirm("Delete this save?", "Delete", "template_delete"))
                .hint("Remove a personal save. The bag and its items stay as they are.");
        button("Make my default", 12, 136, 136, Icon.MEMORY, Tone.PAPER, () -> confirm("Use these choices on other bags?", "Save defaults", "defaults_save"))
                .hint("Use my choices for search, upgrades, matching, sharing and sorting on new bags.");
        button("Use my defaults", 156, 136, 136, Icon.SETTINGS, Tone.PAPER, () -> confirm("Use my usual choices?", "Use defaults", "defaults_use"))
                .hint("Use my saved preferences on this bag, including sharing.");
        export = button("Export server data pack", 12, 161, FULL, Icon.TRANSFER, Tone.PAPER,
                () -> confirm("Export these settings?", "Export", "template_export"))
                .hint("Server operators can export these settings under the name above.");
        back();
    }
    private void cycle(int offset) {
        int current = names.indexOf(draft);
        if (!names.isEmpty()) name.setValue(names.get(current == -1 && offset < 0 ? names.size() - 1 :
                Math.floorMod(current + offset, names.size())));
    }
    private void confirm(String question, String action, String packet) {
        String selected = packet.startsWith("defaults_") ? "" : draft;
        boolean loading = packet.equals("template_load");
        if (loading) send("template_preview", 0, selected);
        minecraft.gui.setScreen(new BagPage(this, question) {
            private BagButton apply;
            @Override void buildPage() {
                button("Cancel", 12, FOOTER, 136, Icon.PREVIOUS, Tone.DARK, this::onClose);
                apply = button(action, 156, FOOTER, 136, null, Tone.DANGER, () -> {
                    send(packet, 0, selected);
                    onClose();
                });
            }
            @Override void updatePage() {
                apply.active = !loading || settings().getStringOr("template_preview", "").startsWith(selected + ": ");
            }
            @Override void drawPage(GuiGraphicsExtractor g) {
                if (!selected.isEmpty()) centered(g, font.plainSubstrByWidth(selected, FULL), 48);
                if (!apply.active) {
                    centered(g, "Waiting for the server to check this save.", 98);
                    return;
                }
                centered(g, switch (packet) {
                    case "template_delete" -> "You will lose this saved setup.";
                    case "template_load" -> "This will replace this bag’s settings.";
                    case "template_export" -> "This creates a data pack on the server.";
                    case "defaults_save" -> "Bags without their own choices will use these.";
                    case "defaults_use" -> "This bag will use your usual choices.";
                    default -> "You will lose the old settings with this name.";
                }, 73);
                if (loading || packet.startsWith("defaults_")) {
                    String key = loading ? "ui_preview_share" : packet.equals("defaults_use") ? "ui_default_share" : "share_access";
                    boolean sharing = settings().getBooleanOr(key, false);
                    boolean defaults = packet.equals("defaults_save");
                    String warning = sharing ? "Sharing will be ON" : "Sharing will be OFF";
                    String text = warning + (defaults ? " by default." : " for this bag.");
                    g.text(font, text, left + (WIDTH - font.width(text)) / 2, top + 99, sharing ? 0xff8a2616 : 0xff15544e, false);
                    if (sharing) centered(g, "Nearby players can take items while you wear it.", 113);
                }
                centered(g, "Items and liquids stay in your bag.", 148);
            }
        });
    }
    @Override void updatePage() {
        if (observed != settings()) {
            observed = settings();
            var saved = observed.getListOrEmpty("template_names");
            names = new ArrayList<>();
            for (int i = 0; i < saved.size(); i++) saved.getString(i).ifPresent(names::add);
        }
        nextName.active = previousName.active = !names.isEmpty();
        save.active = SettingsRuntime.validName(draft);
        boolean operator = settings().getBooleanOr("ui_export", false);
        export.label(operator ? "Export server data pack" : "Export server data pack (operators only)");
        export.active = operator && save.active;
        preview.active = load.active = names.contains(draft);
        delete.active = save.active && load.active;
    }
    @Override void drawPage(GuiGraphicsExtractor g) {
        centered(g, "Copy settings between bags. Your items stay put.", 31);
        label(g, "Save name", 12, 44);
        String summary = settings().getStringOr("template_preview", "");
        if (summary.startsWith(draft + ": ")) summary = summary.substring(draft.length() + 2);
        else if (draft.isEmpty()) summary = "Type a name or pick an old save.";
        else if (!save.active && !load.active) summary = "Use 1 to 48 letters, numbers, spaces, _ or -.";
        else summary = load.active ? "Pick Preview to check this save." : "Pick Save to keep these settings.";
        centered(g, font.plainSubstrByWidth(summary, FULL), 107);
        label(g, "My usual choices", 12, 124);
    }
}
