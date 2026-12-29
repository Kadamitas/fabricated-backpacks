package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.upgrade.CookingRuntime;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeEngine;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeFilters;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton.Icon;
import net.minecraft.nbt.CompoundTag;
import java.util.ArrayList;
import java.util.List;

final class UpgradeControls {
    private UpgradeControls() {}
    static String title(UpgradeKind kind) {
        return switch (kind) {
            case SMELTING -> "Smelt";
            case AUTO_SMELTING -> "Auto-smelt";
            case SMOKING -> "Smoke";
            case AUTO_SMOKING -> "Auto-smoke";
            case BLASTING -> "Blast";
            case AUTO_BLASTING -> "Auto-blast";
            default -> switch (kind.family()) {
                case "void" -> "Trash";
                case "inception" -> "Inner bags";
                case "alchemy" -> "Potions";
                case "compacting" -> "Pack blocks";
                case "everlasting" -> "Protection";
                case "tool_swapper" -> "Tool swap";
                case "mob_catcher" -> "Mob catcher";
                case "xp_pump" -> "XP pump";
                case "stack" -> "Stack size";
                default -> Character.toUpperCase(kind.family().charAt(0)) + kind.family().substring(1);
            };
        };
    }
    static String title(UpgradeKind kind, int available, net.minecraft.client.gui.Font font) {
        String full = title(kind);
        if (font.width(full) <= available) return full;
        return switch (kind.family()) {
            case "cooking" -> full.replace("Auto-", "");
            case "tool_swapper" -> "Tools";
            case "mob_catcher" -> "Catch";
            case "inception" -> "Bags";
            case "everlasting" -> "Protect";
            case "compacting" -> "Pack";
            case "stack" -> "Stacks";
            case "stonecutter" -> "Cut stone";
            default -> full;
        };
    }
    static List<String> actions(BagInventory bag, InstalledUpgrade upgrade) {
        UpgradeKind kind = upgrade.kind();
        if (kind.family().equals("cooking") && bag.filterSlots(upgrade) > 0)
            return List.of("toggle", "input_filter_mode", "fuel_filter_mode", "input_filter_match", "input_match_damage",
                    "input_match_components", "input_tag_match", "input_tags", "claim_xp");
        List<String> actions = new ArrayList<>();
        if (kind.family().equals("jukebox")) actions.addAll(kind.advanced() ? List.of("play", "stop", "previous", "next", "shuffle", "repeat") : List.of("play", "stop"));
        if (UpgradeEngine.canToggle(kind)) actions.add("toggle");
        if (kind.family().equals("cooking")) actions.add("claim_xp");
        if (kind.family().equals("alchemy") || kind == UpgradeKind.ADVANCED_REFILL) actions.add("slot_rules");
        if (kind.hasItemRules()) actions.add("filter_rows");
        actions.addAll(switch (kind.family()) {
            case "filter" -> List.of("filter_direction");
            case "inception" -> List.of("inception_outer_inventory", "inception_inner_upgrades", "inception_nested_first");
            case "magnet" -> List.of("magnet_items", "magnet_xp");
            case "feeding" -> kind.advanced() ? List.of("hunger_mode", "feed_when_hurt") : List.of();
            case "void" -> List.of("void_mode", "work_in_gui", "fluids");
            case "compacting" -> List.of("work_in_gui");
            case "tool_swapper" -> kind.advanced() ? List.of("tool_mode", "swap_weapons") : List.of();
            case "alchemy" -> kind.advanced() ? List.of("alchemy_targets", "alchemy_match_duration", "alchemy_match_amplifier", "alchemy_match_all", "alchemy_all_missing") : List.of();
            case "tank" -> List.of("container");
            case "battery" -> List.of("container", "external_output");
            case "pump" -> kind.advanced() ? List.of("direction", "handlers", "hands", "held_bags", "world") : List.of("direction", "handlers");
            case "xp_pump" -> List.of("direction", "store", "take", "store_all", "take_all", "target_up", "target_down", "levels_up", "levels_down", "mending");
            default -> List.of();
        });
        if (bag.filterSlots(upgrade) > 0 && !kind.family().equals("cooking")) {
            actions.add("filter_mode");
            if (kind.advanced()) actions.addAll(List.of("filter_match", "match_damage", "match_components", "tag_match", "tags"));
        }
        return List.copyOf(actions);
    }

    record Presentation(Icon icon, String label, String help, boolean selected) {}

    static Presentation presentation(String action, UpgradeKind kind, CompoundTag settings) {
        String prefix = action.startsWith("input_") ? "input_" : action.startsWith("fuel_") ? "fuel_" : "";
        String key = action.equals("toggle") ? "enabled" : action;
        String operation = action.substring(prefix.length());
        String subject = prefix.isEmpty() ? "" : prefix.equals("input_") ? "Food and ore  •  " : "Fuel  •  ";
        String label = label(operation, kind);
        String value;
        String help = help(operation, kind);
        boolean pump = kind == UpgradeKind.ADVANCED_PUMP;
        Icon icon = actionIcon(action);
        boolean on = false;
        switch (operation) {
            case "filter_mode" -> {
                String mode = settings.getStringOr(key, UpgradeFilters.defaultMode(kind, prefix));
                if (mode.equals("BLOCK")) {
                    icon = Icon.FILTER_BLOCK;
                    value = "Skip these";
                    help = pump ? "Move any liquid except the ones you picked." : "Use everything except the items you picked.";
                } else if (mode.equals("CONTENTS")) {
                    icon = Icon.FILTER_CONTENTS;
                    value = kind.hasItemRules() ? "Saved spots" : pump ? "Match tanks" : kind.family().equals("deposit") ? "Match the chest" : "Match the bag";
                    help = kind.hasItemRules() ? "Only use items that have saved spots in the bag." : pump ? "Move only liquids already in your bag’s tanks." : "Use the items already in the destination.";
                } else {
                    icon = Icon.FILTER_ALLOW;
                    value = "Only these";
                    help = pump ? "Leave empty to move any liquid." : prefix.equals("fuel_") ? "Leave empty to use any fuel."
                            : prefix.equals("input_") ? "Pick items first so the bag knows what to cook."
                            : "Use only the items you picked.";
                }
            }
            case "filter_match" -> {
                String mode = settings.getStringOr(key, "ITEM");
                icon = switch (mode) {
                    case "NAMESPACE" -> Icon.MATCH_MOD;
                    case "TAGS" -> Icon.MATCH_TAGS;
                    default -> pump ? Icon.DROP : Icon.MATCH_ITEM;
                };
                value = switch (mode) {
                    case "NAMESPACE" -> "Same mod";
                    case "TAGS" -> pump ? "Liquid groups" : "Item groups";
                    default -> pump ? "Same liquid" : "Same item";
                };
            }
            case "match_damage", "match_components" -> {
                on = settings.getBooleanOr(key, pump && operation.equals("match_components"));
                icon = operation.equals("match_damage") ? on ? Icon.MATCH_DAMAGE : Icon.IGNORE_DAMAGE
                        : on ? Icon.MATCH_COMPONENTS : Icon.IGNORE_COMPONENTS;
                if (pump) icon = operation.equals("match_damage") ? Icon.DAMAGE : Icon.COMPONENTS;
                value = on ? "On" : "Off";
            }
            case "tag_match" -> value = settings.getStringOr(key, "ANY").equals("ALL") ? "All groups" : "Any group";
            case "claim_xp" -> value = Integer.toString(CookingRuntime.availableExperience(settings));
            case "target_up", "target_down" -> value = "Level " + settings.getIntOr("target", 10);
            case "levels_up", "levels_down" -> value = Integer.toString(settings.getIntOr("levels", 1));
            default -> {
                Boolean initial = booleanDefault(key);
                on = initial != null && settings.getBooleanOr(key, initial);
                value = initial == null ? valueName(settings.getStringOr(key, enumDefault(key)), key)
                        : on ? "On" : "Off";
            }
        }
        return new Presentation(icon, subject + label + (value.isEmpty() ? "" : "  •  " + value), help, on);
    }

    private static String valueName(String value, String key) {
        return switch (value) {
            case "BOTH" -> key.equals("alchemy_targets") ? "Players and mobs" : "In and out";
            case "INPUT", "input" -> "Into bag";
            case "OUTPUT", "output" -> "Out of bag";
            case "keep" -> "Keep target level";
            case "OFF", "off" -> "Off";
            case "ALL" -> "All discs";
            case "ONE" -> "One disc";
            case "STORAGE_OVERFLOW" -> "When bag is full";
            case "SLOT_OVERFLOW" -> "When stack is full";
            case "ALWAYS" -> "Always";
            case "HALF" -> "Half a serving";
            case "FULL" -> "Full serving";
            case "ANY" -> "Any hunger";
            case "AUTO" -> "Automatic";
            case "MANUAL" -> "By hand";
            case "ONLY_TOOLS" -> "Tools only";
            case "PLAYERS" -> "Players";
            case "NONPLAYERS" -> "Mobs";
            default -> "";
        };
    }

    private static String label(String action, UpgradeKind kind) {
        return switch (action) {
            case "toggle" -> title(kind);
            case "filter_mode" -> kind.hasItemRules() ? "Filter list" : "Use";
            case "filter_rows" -> "Pick items to filter";
            case "filter_match" -> "Match by";
            case "match_damage" -> kind == UpgradeKind.ADVANCED_PUMP ? "Check held container wear" : "Check wear";
            case "match_components" -> kind == UpgradeKind.ADVANCED_PUMP ? "Check liquid details" : "Check item details";
            case "tag_match" -> "Require";
            case "tags" -> kind == UpgradeKind.ADVANCED_PUMP ? "Choose liquid groups" : "Choose item groups";
            case "filter_direction" -> "Check items going";
            case "inception_outer_inventory" -> "Use bags inside";
            case "inception_inner_upgrades" -> "Use their upgrades";
            case "inception_nested_first" -> "Try inner bags first";
            case "magnet_items" -> "Pull in items";
            case "magnet_xp" -> "Pull in XP";
            case "hunger_mode" -> "Eat when missing";
            case "feed_when_hurt" -> "Eat sooner when hurt";
            case "void_mode" -> "Destroy items";
            case "work_in_gui" -> "Work with bag open";
            case "fluids" -> "Choose liquids";
            case "tool_mode" -> "Switch tools";
            case "swap_weapons" -> "Switch weapons";
            case "alchemy_targets" -> "Use potions on";
            case "alchemy_match_duration" -> "Check time left";
            case "alchemy_match_amplifier" -> "Check strength";
            case "alchemy_match_all" -> "Check all effects";
            case "alchemy_all_missing" -> "Need all effects missing";
            case "container" -> kind == UpgradeKind.TANK ? "Use bucket" : "Move power";
            case "external_output" -> "Power nearby machines";
            case "direction" -> kind == UpgradeKind.XP_PUMP ? "Move XP" : "Move liquid";
            case "handlers" -> "Use nearby tanks";
            case "hands" -> "Use held containers";
            case "held_bags" -> "Include held bags";
            case "world" -> "Use liquid blocks";
            case "claim_xp" -> "Collect cooking XP";
            case "store" -> "Store XP";
            case "take" -> "Take XP";
            case "store_all" -> "Store all XP";
            case "take_all" -> "Take all XP";
            case "target_up" -> "Raise target";
            case "target_down" -> "Lower target";
            case "levels_up" -> "Move more levels";
            case "levels_down" -> "Move fewer levels";
            case "slot_rules" -> kind.family().equals("alchemy") ? "When to drink" : "Where to refill";
            default -> Character.toUpperCase(action.charAt(0)) + action.substring(1);
        };
    }

    private static String help(String action, UpgradeKind kind) {
        return switch (action) {
            case "toggle" -> "Pause or start this upgrade. Your choices stay.";
            case "play" -> "Play the first disc.";
            case "stop" -> "Stop the music. Your discs stay here.";
            case "previous" -> "Go back to the last disc you heard.";
            case "next" -> "Skip to the next disc.";
            case "shuffle" -> "Play the rest in a random order.";
            case "repeat" -> "Play once, repeat every disc, or repeat one.";
            case "filter_rows" -> "Limit the items you picked in the blue boxes.";
            case "filter_match" -> kind == UpgradeKind.ADVANCED_PUMP ? "Compare liquid type, mod or group." : "Match by item, mod or group, like logs.";
            case "match_damage" -> kind == UpgradeKind.ADVANCED_PUMP ? "Compare wear when using a held container." : "Tools must have the same wear.";
            case "match_components" -> kind == UpgradeKind.ADVANCED_PUMP ? "Check details like a custom liquid name." : "Check names, enchantments and potion effects.";
            case "tag_match" -> "Match one group or all the groups you chose.";
            case "tags" -> kind == UpgradeKind.ADVANCED_PUMP ? "Pick a group of liquids, like water." : "Choose groups of items, like logs.";
            case "filter_direction" -> "Choose which way the filter works.";
            case "inception_outer_inventory" -> "Let items move to and from the bags inside.";
            case "inception_inner_upgrades" -> "Let upgrades in the bags inside do their jobs.";
            case "inception_nested_first" -> "Try the bags inside before the outer bag.";
            case "magnet_items" -> "Pull nearby dropped items into the bag.";
            case "magnet_xp" -> "Pull in little green experience orbs.";
            case "hunger_mode" -> "Wait until you need this much of the food.";
            case "feed_when_hurt" -> "Eat if hurt and hungry, even a little.";
            case "void_mode" -> "Items that go in the trash are gone for good.";
            case "work_in_gui" -> "Keep working while you look in your bag.";
            case "fluids" -> "Pick which liquids the trash rule checks.";
            case "tool_mode" -> "Decide when the bag picks a tool for you.";
            case "swap_weapons" -> "Pick a weapon when you attack.";
            case "alchemy_targets" -> "Choose who can get potion effects.";
            case "alchemy_match_duration" -> "Check how long an effect will last.";
            case "alchemy_match_amplifier" -> "Check how strong an effect is.";
            case "alchemy_match_all" -> "Every effect on the potion must pass.";
            case "alchemy_all_missing" -> "Wait until all the effects have worn off.";
            case "container" -> kind == UpgradeKind.TANK ? "Click with a container to fill or empty it."
                    : "Click with a tool or battery to move power.";
            case "external_output" -> "Put the bag down to send power next door.";
            case "direction" -> kind == UpgradeKind.XP_PUMP ? "Store XP, take XP, stay at one level or stop."
                    : "Fill or empty the bag's tank.";
            case "handlers" -> "Move liquid to or from a tank next door.";
            case "hands" -> "Move liquid to or from containers in your hands.";
            case "held_bags" -> "Let the pump use other bags in your hands too.";
            case "world" -> "Pick up or place liquid in the world.";
            case "claim_xp" -> "Take earned XP. Leftover bits stay in the bag.";
            case "store" -> "Put some of your XP into a tank.";
            case "take" -> "Take some XP back from a tank.";
            case "store_all" -> "Store as much XP as fits.";
            case "take_all" -> "Take as much XP as you can.";
            case "target_up", "target_down" -> "Change the level the pump aims for.";
            case "levels_up", "levels_down" -> "Set how many levels Store or Take moves.";
            case "mending" -> "Use XP to fix gear with Mending.";
            case "slot_rules" -> "Set a different rule for each item you pick.";
            default -> "";
        };
    }

    private static Boolean booleanDefault(String key) {
        return switch (key) {
            case "enabled", "external_output", "magnet_items", "magnet_xp", "feed_when_hurt", "swap_weapons",
                    "handlers", "hands", "held_bags", "mending", "inception_outer_inventory", "inception_inner_upgrades",
                    "inception_nested_first", "alchemy_match_duration", "alchemy_match_amplifier",
                    "alchemy_match_all", "alchemy_all_missing" -> true;
            case "shuffle", "work_in_gui", "world", "grid_refill" -> false;
            default -> null;
        };
    }

    private static String enumDefault(String key) {
        return switch (key) {
            case "filter_direction", "alchemy_targets" -> "BOTH";
            case "void_mode" -> "STORAGE_OVERFLOW";
            case "hunger_mode" -> "HALF";
            case "tool_mode" -> "AUTO";
            case "repeat" -> "OFF";
            case "direction" -> "input";
            case "result_destination" -> "STORAGE";
            default -> "";
        };
    }

    private static Icon actionIcon(String action) {
        return switch (action) {
            case "play" -> Icon.PLAY;
            case "stop" -> Icon.STOP;
            case "previous" -> Icon.PREVIOUS;
            case "next" -> Icon.NEXT;
            case "shuffle" -> Icon.SHUFFLE;
            case "repeat" -> Icon.REPEAT;
            case "toggle", "mending" -> Icon.POWER;
            case "container", "claim_xp", "store", "take", "store_all", "take_all" -> Icon.TRANSFER;
            case "tags", "input_tags" -> Icon.TAG;
            case "direction", "filter_direction", "external_output" -> Icon.DIRECTION;
            case "target_up", "levels_up" -> Icon.PLUS;
            case "target_down", "levels_down" -> Icon.MINUS;
            case "slot_rules", "filter_rows" -> Icon.MEMORY;
            default -> Icon.FILTER;
        };
    }

}
