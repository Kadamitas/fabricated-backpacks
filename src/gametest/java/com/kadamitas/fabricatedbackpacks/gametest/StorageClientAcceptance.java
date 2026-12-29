package com.kadamitas.fabricatedbackpacks.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.kadamitas.fabricatedbackpacks.client.browser.RegistryPickerScreen;
import com.kadamitas.fabricatedbackpacks.client.mixin.ContainerScreenAccess;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackSettingsScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.StorageToolsScreen;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Set;

import static com.kadamitas.fabricatedbackpacks.gametest.BackpackClientGameTests.*;
import static com.kadamitas.fabricatedbackpacks.gametest.BackpackTestSupport.*;

/** Actual storage search, bulk settings and modifier-key transfer acceptance in the rendered client. */
final class StorageClientAcceptance {
    private StorageClientAcceptance() {}

    /** A short standalone path for checking the first-use menus and a small window. */
    static void firstOpen(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var player = player(world);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, bag(BackpackTier.LEATHER).stack());
            player.getInventory().setItem(9, new ItemStack(Items.APPLE, 5));
            player.getInventory().setItem(10, new ItemStack(Items.EMERALD, 3));
            player.getInventory().setItem(11, new ItemStack(Items.OAK_LOG, 12));
            player.getInventory().setItem(12, new ItemStack(BackpackRegistry.item(UpgradeKind.ADVANCED_MAGNET)));
            var large = bag(BackpackTier.NETHERITE, UpgradeKind.ADVANCED_PUMP, UpgradeKind.TANK, UpgradeKind.AUTO_SMELTING,
                    UpgradeKind.ADVANCED_JUKEBOX, UpgradeKind.ADVANCED_REFILL, UpgradeKind.ADVANCED_ALCHEMY);
            large.setItem(large.getContainerSize() - 1, new ItemStack(Items.DIAMOND, 7));
            player.getInventory().setItem(2, large.stack());
            player.inventoryMenu.broadcastChanges();
        });
        world.getConnection().waitForClientboundPackets();
        hideCaptureHud(context, true);
        context.getInput().lookAt(new net.minecraft.core.BlockPos(0, 80, 4));
        context.getInput().pressKey(InputConstants.KEY_B);
        context.waitForScreen(BackpackScreen.class);
        ConfiguredClientAcceptance.awaitLayout(context);
        capture(context, "first-open");
        clickButton(context, "Help");
        capture(context, "quick-guide");
        clickButton(context, "Back to bag");
        clickPlayerSlot(context, 9);
        clickSlot(context, 0);
        world.getServer().waitFor(server -> player(world).containerMenu.getSlot(0).getItem().getCount() == 5);
        searchBrowser(context, "apple");
        capture(context, "find-apples");
        clickButton(context, "Clear");
        context.waitFor(client -> !((BackpackScreen) client.gui.screen()).getMenu().filtering());
        clickButton(context, "Put in");
        capture(context, "move-items");
        clickButton(context, "Back to bag");
        clickButton(context, "Settings");
        capture(context, "bag-settings");
        clickButton(context, "Decorate my bag");
        clickButton(context, "Show Apple from spot 1");
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntOr("display_slot", -1) == 0);
        clickButton(context, "Hide");
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntOr("display_slot", 0) == -1);
        clickButton(context, "+");
        clickButton(context, "Show item");
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntOr("display_slot", -1) == 0);
        clickButton(context, "Pull out");
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntOr("display_depth", 0) == 1);
        clickButton(context, "Push in");
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntOr("display_depth", -1) == 0);
        capture(context, "front-pocket");
        clickButton(context, "Back");
        clickButton(context, "How my bag works");
        capture(context, "bag-preferences");
        clickButton(context, "Share my worn bag  •  Off");
        context.waitFor(client -> ((BackpackMenu) client.player.containerMenu).bag().settings().getBooleanOr("share_access", false));
        clickButton(context, "Back");
        clickButton(context, "Saved settings");
        capture(context, "saved-settings");
        searchBrowser(context, "Adventures");
        clickButton(context, "Save");
        clickButton(context, "Load");
        context.waitFor(client -> ((BackpackMenu) client.player.containerMenu).bag().settings()
                .getStringOr("template_preview", "").startsWith("Adventures: "));
        check(context.computeOnClient(client -> ((BackpackMenu) client.player.containerMenu).bag().settings()
                .getBooleanOr("ui_preview_share", false)), "A template with sharing on must warn that others can take items");
        capture(context, "check-sharing");
        clickButton(context, "Cancel");
        clickButton(context, "Delete");
        clickButton(context, "Delete");
        world.getServer().waitFor(server -> !com.kadamitas.fabricatedbackpacks.settings.SettingsRuntime.names(player(world)).contains("Adventures"));
        clickButton(context, "Back");
        clickButton(context, "How my bag works");
        clickButton(context, "Share my worn bag  •  On");
        context.waitFor(client -> !((BackpackMenu) client.player.containerMenu).bag().settings().getBooleanOr("share_access", true));
        clickButton(context, "Back");
        clickButton(context, "Organize my bag");
        capture(context, "organize-items");
        clickButton(context, "Save filled");
        context.waitFor(client -> ((BackpackMenu) client.player.containerMenu).bag().stack()
                .getOrDefault(BagComponents.MEMORY, InventorySnapshot.EMPTY).itemAt(0).is(Items.APPLE));
        clickButton(context, "Back");
        clickButton(context, "Back to bag");
        clickSlot(context, 0);
        clickPlayerSlot(context, 9);
        context.waitFor(client -> ((BackpackMenu) client.player.containerMenu).bag().getItem(0).isEmpty());
        clickButton(context, "Settings");
        clickButton(context, "Decorate my bag");
        clickButton(context, "Hide");
        clickButton(context, "Show saved Apple from spot 1");
        context.waitFor(client -> ((BackpackMenu) client.player.containerMenu).bag().settings().getIntOr("display_slot", -1) == 0);
        capture(context, "empty-saved-spot");
        context.runOnClient(client -> {
            var state = new net.minecraft.client.renderer.state.gui.GuiRenderState();
            client.gui.screen().extractRenderState(new net.minecraft.client.gui.GuiGraphicsExtractor(client, state, -1, -1));
            var labels = new java.util.ArrayList<String>();
            state.forEachText(run -> labels.add(ConfiguredClientAcceptance.plain(ConfiguredClientAcceptance.nativeText(run))));
            check(labels.contains("Saved spot: Apple"), "The empty front pocket previews its saved apple " + labels);
        });
        clickButton(context, "Back");
        clickButton(context, "Back to bag");
        clickPlayerSlot(context, 9);
        clickSlot(context, 0);
        clickButton(context, "Settings");
        clickButton(context, "Organize my bag");
        clickButton(context, "Pin spots");
        context.waitFor(client -> client.gui.screen() instanceof BackpackScreen screen && screen.getMenu().editMode() == 2);
        clickSlot(context, 0);
        world.getServer().waitFor(server -> ((BackpackMenu) player(world).containerMenu).bag().settings().getIntArray("no_sort").map(a -> a.length == 1).orElse(false));
        capture(context, "pin-apple");
        clickButton(context, "Done");
        context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().editMode() == 0);
        context.getInput().holdKey(InputConstants.KEY_LSHIFT);
        clickPlayerSlot(context, 12);
        context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
        selectUpgrade(context, 0);
        capture(context, "first-upgrade");
        clickGhost(context, 0);
        context.waitForScreen(RegistryPickerScreen.class);
        searchBrowser(context, "apple");
        clickButton(context, "Apple");
        context.waitFor(client -> client.gui.screen() instanceof BackpackScreen bag
                && bag.getMenu().bag().ghost(bag.getMenu().selected().orElseThrow(), 0).is(Items.APPLE));
        clickButton(context, "Options");
        capture(context, "magnet-options");
        clickButton(context, "Next page");
        chooseGroup(context, world, "item", "Logs");
        clickButton(context, "Back to bag");
        closeBag(context);
        BrowserClientAcceptance.openHovered(context, 2);
        ConfiguredClientAcceptance.awaitLayout(context);
        capture(context, "large-bag");
        clickButton(context, "Settings");
        clickButton(context, "Decorate my bag");
        clickButton(context, "Previous spots");
        clickButton(context, "Show Diamond from spot 120");
        world.getServer().waitFor(server -> {
            var menu = (BackpackMenu) player(world).containerMenu;
            return menu.bag().settings().getIntOr("display_slot", 0) == 119
                    && menu.bag().getItem(119).getCount() == 7 && menu.getCarried().isEmpty();
        });
        capture(context, "last-spot");
        clickButton(context, "Back to bag");
        selectUpgrade(context, 0);
        capture(context, "pump");
        clickGhost(context, 0);
        context.waitForScreen(RegistryPickerScreen.class);
        context.waitTicks(6);
        capture(context, "pick-liquid");
        clickButton(context, "Liquid XP");
        context.waitFor(client -> client.gui.screen() instanceof BackpackScreen bag
                && ResourceRuntime.fluidFilter(bag.getMenu().bag(), 0, 0).getFluid() == com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid.INSTANCE);
        clickGhost(context, 0);
        context.waitForScreen(RegistryPickerScreen.class);
        clickButton(context, "Water");
        context.waitFor(client -> client.gui.screen() instanceof BackpackScreen bag
                && ResourceRuntime.fluidFilter(bag.getMenu().bag(), 0, 0).getFluid() == net.minecraft.world.level.material.Fluids.WATER);
        capture(context, "pump-water");
        clickButton(context, "Options");
        capture(context, "pump-options");
        clickButton(context, "Next page");
        capture(context, "pump-options-more");
        clickButton(context, "Next page");
        chooseGroup(context, world, "liquid", "Water");
        clickButton(context, "Back to bag");
        selectUpgrade(context, 2);
        capture(context, "smelting");
        context.getInput().resizeWindow(640, 480);
        ConfiguredClientAcceptance.awaitLayout(context);
        capture(context, "small-smelting");
        selectUpgrade(context, 3);
        capture(context, "small-jukebox");
        selectUpgrade(context, 4);
        capture(context, "small-refill");
        clickButton(context, "Settings");
        capture(context, "small-settings");
        clickButton(context, "Back to bag");
        closeBag(context);
        checkUpgradeMenus(context, world);
        hideCaptureHud(context, false);
    }

    private static void chooseGroup(ClientGameTestContext context, TestSingleplayerContext world, String type, String group) {
        clickButton(context, "Choose " + type + " groups");
        clickButton(context, "Add  •  " + group);
        clickButton(context, "Use groups");
        String id = "minecraft:" + group.toLowerCase(java.util.Locale.ROOT);
        world.getServer().waitFor(server -> {
            var menu = (BackpackMenu) player(world).containerMenu;
            var state = menu.bag().settings(menu.selected().orElseThrow());
            return state.getStringOr("filter_match", "").equals("TAGS") && state.getStringOr("tags", "").equals(id);
        });
        capture(context, type + "-groups");
        clickButton(context, "Groups  •  On");
        clickButton(context, "Remove  •  " + group);
        world.getServer().waitFor(server -> {
            var menu = (BackpackMenu) player(world).containerMenu;
            var state = menu.bag().settings(menu.selected().orElseThrow());
            return state.getStringOr("filter_match", "").equals("ITEM") && state.getStringOr("tags", "").isEmpty();
        });
        clickButton(context, "Back");
    }

    /** Use the same real menu path for every registered upgrade, including operator-created infinity bags. */
    private static void checkUpgradeMenus(ClientGameTestContext context, TestSingleplayerContext world) {
        int checked = 0;
        var ordered = new java.util.ArrayList<>(List.of(UpgradeKind.values()));
        java.util.Collections.rotate(ordered, -ordered.indexOf(UpgradeKind.TANK));
        for (var kind : ordered) {
            world.getServer().waitFor(server -> player(world).containerMenu == player(world).inventoryMenu);
            world.getServer().runOnServer(server -> {
                var bag = bag(BackpackTier.NETHERITE);
                bag.upgrades().setItem(0, new ItemStack(BackpackRegistry.item(kind)));
                var player = player(world);
                player.getInventory().setItem(0, bag.stack());
                if (kind == UpgradeKind.TANK) player.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
                player.inventoryMenu.broadcastChanges();
                BackpackMenus.openInventory(player, 0);
            });
            context.waitForScreen(BackpackScreen.class);
            ConfiguredClientAcceptance.awaitLayout(context);
            try {
                context.runOnClient(client -> ConfiguredClientAcceptance.checkControls(client.gui.screen()));
                selectUpgrade(context, 0);
                if (kind == UpgradeKind.TANK) bucketRoundTrip(context, world);
                context.runOnClient(client -> ConfiguredClientAcceptance.checkControls(client.gui.screen()));
                if (context.computeOnClient(client -> client.gui.screen().children().stream()
                        .anyMatch(child -> child instanceof Button b && b.getMessage().getString().equals("Options")))) {
                    clickButton(context, "Options");
                    if (kind == UpgradeKind.ADVANCED_VOID) {
                        clickButton(context, "Choose liquids");
                        clickButton(context, "1. Choose liquid");
                        context.waitForScreen(RegistryPickerScreen.class);
                        clickButton(context, "Water");
                        world.getServer().waitFor(server -> ResourceRuntime.fluidFilter(
                                ((BackpackMenu) player(world).containerMenu).bag(), 0, 0).getFluid() == net.minecraft.world.level.material.Fluids.WATER);
                        capture(context, "trash-liquid");
                        clickButton(context, "Clear");
                        world.getServer().waitFor(server -> ResourceRuntime.fluidFilter(
                                ((BackpackMenu) player(world).containerMenu).bag(), 0, 0).isBlank());
                        clickButton(context, "Back");
                    }
                    int pages = context.computeOnClient(client -> client.gui.screen().children().stream()
                            .filter(StringWidget.class::isInstance).map(StringWidget.class::cast)
                            .map(label -> label.getMessage().getString()).filter(text -> text.startsWith("1/"))
                            .mapToInt(text -> Integer.parseInt(text.substring(2))).findFirst().orElse(1));
                    for (int page = 0; page < pages; page++) {
                        if (page > 0) clickButton(context, "Next page");
                        context.runOnClient(client -> ConfiguredClientAcceptance.checkControls(client.gui.screen()));
                        checked++;
                    }
                    clickButton(context, "Back to bag");
                }
                closeBag(context);
            } catch (AssertionError failure) {
                context.takeScreenshot("small-" + kind.id());
                throw new AssertionError("Small window with " + kind + ": " + failure.getMessage(), failure);
            }
        }
        System.out.println("Checked " + UpgradeKind.values().length + " upgrade panels and " + checked + " option pages.");
    }

    private static void bucketRoundTrip(ClientGameTestContext context, TestSingleplayerContext world) {
        int start = context.computeOnClient(client -> ((BackpackMenu) client.player.containerMenu).auxiliaryStart());
        clickPlayerSlot(context, 9);
        clickSlot(context, start);
        context.waitFor(client -> client.player.containerMenu.getSlot(start + 2).getItem().is(Items.BUCKET));
        // The other bag has an active pump. Prove where this bucket went before filling it.
        world.getServer().waitFor(server -> tankAmount(world, 2, 1) == 1000 && tankAmount(world, 0, 0) == 0);
        closeBag(context);
        BrowserClientAcceptance.openHovered(context, 2);
        selectUpgrade(context, 0);
        clickButton(context, "Options");
        clickButton(context, "Move liquid  •  Into bag");
        world.getServer().waitFor(server -> tankAmount(world, 2, 1) == 0 && tankAmount(world, 0, 0) == 1000);
        clickButton(context, "Include held bags  •  On");
        clickButton(context, "Move liquid  •  Out of bag");
        capture(context, "pump-held-bags");
        clickButton(context, "Back to bag");
        closeBag(context);
        BrowserClientAcceptance.openHovered(context, 0);
        selectUpgrade(context, 0);
        capture(context, "small-tank");
        clickSlot(context, start + 2);
        clickSlot(context, start + 1);
        context.waitFor(client -> client.player.containerMenu.getSlot(start + 3).getItem().is(Items.WATER_BUCKET));
        clickSlot(context, start + 3);
        clickPlayerSlot(context, 9);
        world.getServer().waitFor(server -> {
            var player = player(world);
            var menu = (BackpackMenu) player.containerMenu;
            return player.getInventory().getItem(9).is(Items.WATER_BUCKET) && menu.getCarried().isEmpty()
                    && menu.bag().upgradeInventory(upgrade(menu.bag(), 0)).isEmpty()
                    && ResourceRuntime.tankStoredMb(menu.bag(), 0) == 0 && tankAmount(world, 2, 1) == 0;
        });
    }

    private static long tankAmount(TestSingleplayerContext world, int slot, int tank) {
        return ResourceRuntime.tankStoredMb(BagInventory.of(player(world).getInventory().getItem(slot)), tank);
    }

    private static void closeBag(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
    }

    private static void capture(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(4, 4);
        context.waitTicks(3);
        context.runOnClient(client -> ConfiguredClientAcceptance.checkControls(client.gui.screen()));
        context.takeScreenshot(name);
    }

    static void run(ClientGameTestContext context, TestSingleplayerContext world) {
        int previousScale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            context.runOnClient(client -> { client.options.guiScale().set(3); client.resizeGui(); });
            searchAndTransfers(context, world);
            largeStorageDrag(context, world);
        } finally {
            context.runOnClient(client -> { client.options.guiScale().set(previousScale); client.resizeGui(); });
        }
    }

    private static void searchAndTransfers(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            var bag = bag(BackpackTier.NETHERITE);
            bag.setItem(110, new ItemStack(Items.EMERALD, 37));
            bag.setItem(0, new ItemStack(Items.COBBLESTONE, 12));
            bag.remember(3, new ItemStack(Items.DIAMOND));
            var player = player(world);
            player.getInventory().setItem(5, bag.stack());
            for (int slot = 9; slot < 36; slot++) player.getInventory().setItem(slot, ItemStack.EMPTY);
            player.getInventory().setItem(10, new ItemStack(Items.EMERALD, 10));
            player.getInventory().setItem(11, new ItemStack(Items.GOLD_INGOT, 4));
            player.getInventory().setItem(12, new ItemStack(Items.DIAMOND));
            player.inventoryMenu.broadcastChanges();
        });
        world.getConnection().waitForClientboundPackets();
        BrowserClientAcceptance.openHovered(context, 5);
        ConfiguredClientAcceptance.awaitLayout(context);
        check(context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().visibleRows()
                        < ((BackpackScreen) client.gui.screen()).getMenu().bag().rows()),
                "The small viewport deliberately exercises storage paging rather than the full-height layout");
        searchBrowser(context, "@minecraft \"emerald\"");
        context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().getSlot(110).isActive());
        world.getServer().waitFor(server -> player(world).containerMenu.getSlot(110).isActive());
        check(context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().storageRank(110)) == 0,
                "A later physical slot reflows into the first visible search cell");
        check(!storagePageEnabled(context), "A one-page search disables the storage page arrow");
        check(!noResultsVisible(context), "A matching search does not show the empty-state label");
        context.takeScreenshot("storage-search-reflow");
        clickSlot(context, 110);
        clickPlayerSlot(context, 14);
        world.getServer().waitFor(server -> player(world).getInventory().getItem(14).getCount() == 37);
        searchBrowser(context, "no_such_item_qa");
        context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().filteredSize() == 0);
        check(context.computeOnClient(client -> client.player.containerMenu.slots.subList(0, 120).stream().noneMatch(slot -> slot.isActive())),
                "No-result search hides every physical storage click target");
        check(noResultsVisible(context), "A no-result search explicitly labels its empty storage area");
        check(!storagePageEnabled(context), "A no-result search disables meaningless page navigation");
        context.takeScreenshot("storage-search-no-results");
        searchBrowser(context, "");
        context.waitFor(client -> !((BackpackScreen) client.gui.screen()).getMenu().filtering());
        check(storagePageEnabled(context), "Clearing search restores multi-page storage navigation");
        check(!noResultsVisible(context), "Clearing search removes the empty-state label");
        clickButton(context, "Clear");
        openOrganizer(context);
        clickButton(context, "Save filled");
        world.getServer().waitFor(server -> storage(world).stack().get(BagComponents.MEMORY).entries().size() == 2);
        clickButton(context, "Pin all");
        world.getServer().waitFor(server -> storage(world).settings().getIntArray("no_sort").orElseThrow().length == 120);
        clickButton(context, "Unpin all");
        clickButton(context, "Change pin color");
        searchBrowser(context, "#25BC8A");
        clickButton(context, "Use color");
        world.getServer().waitFor(server -> storage(world).settings().getIntOr("no_sort_color", 0) == 0x25bc8a);
        context.takeScreenshot("storage-bulk-controls-and-color");
        clickButton(context, "Back to bag");
        clickButton(context, "Put in");
        clickButton(context, "Only matching items");
        world.getServer().waitFor(server -> count(storage(world), Items.DIAMOND) == 1);
        check(world.getServer().computeOnServer(server -> count(storage(world), Items.GOLD_INGOT)) == 0, "Ordinary bulk clicks transfer matching contents and memory only");
        context.getInput().holdKey(InputConstants.KEY_LSHIFT);
        clickButton(context, "Put in");
        context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
        world.getServer().waitFor(server -> count(storage(world), Items.GOLD_INGOT) == 4);
        check(world.getServer().computeOnServer(server -> count(storage(world), Items.EMERALD)) == 47, "Shift bulk-store preserves all emeralds across multiple input stacks");
        openOrganizer(context);
        clickButton(context, "Pin all");
        clickButton(context, "Back to bag");
        context.getInput().holdKey(InputConstants.KEY_LSHIFT);
        clickButton(context, "Take out");
        context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
        check(world.getServer().computeOnServer(server -> count(storage(world), Items.EMERALD)) == 47, "Excluded cells remain protected even in all-transfer mode");
        openOrganizer(context);
        clickButton(context, "Unpin all");
        clickButton(context, "Back to bag");
        context.getInput().holdKey(InputConstants.KEY_LSHIFT);
        clickButton(context, "Take out");
        context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
        world.getServer().waitFor(server -> storage(world).isEmpty());
        check(world.getServer().computeOnServer(server -> count(player(world).getInventory(), Items.EMERALD)) == 47, "Actual all-transfer output conserves the full quantity");
        context.waitForScreen(BackpackScreen.class);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
    }

    private static void openOrganizer(ClientGameTestContext context) {
        clickButton(context, "Settings");
        context.waitForScreen(BackpackSettingsScreen.class);
        checkSettingsTooltips(context);
        clickButton(context, "Organize my bag");
        context.waitForScreen(StorageToolsScreen.class);
        context.runOnClient(client -> ConfiguredClientAcceptance.checkControls(client.gui.screen()));
    }

    static void checkSettingsTooltips(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            ConfiguredClientAcceptance.checkControls(screen);
            var controls = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .map(button -> button.getMessage().getString()).toList();
            check(controls.size() <= 8 && controls.containsAll(List.of("Organize my bag", "Decorate my bag",
                    "Wear a bag", "How my bag works", "Saved settings", "Back to bag")),
                    "The settings home has one short list of visible tasks");
        });
    }

    private static void largeStorageDrag(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().waitFor(server -> player(world).containerMenu == player(world).inventoryMenu);
        ItemStack original = world.getServer().computeOnServer(server -> player(world).getInventory().getItem(5).copy());
        int otherCobble = world.getServer().computeOnServer(server -> count(player(world).getInventory(), Items.COBBLESTONE));
        int[] window = context.computeOnClient(client -> new int[]{client.getWindow().getScreenWidth(),
                client.getWindow().getScreenHeight(), client.options.guiScale().get()});
        try {
            world.getServer().runOnServer(server -> {
                check(player(world).containerMenu.getCarried().isEmpty(), "The drag fixture starts with a clear cursor");
                ItemStack stack = new ItemStack(BackpackRegistry.item(BackpackTier.NETHERITE));
                // A legitimately retained larger snapshot, independent of the restored server defaults.
                stack.set(BagComponents.CONTENTS, new InventorySnapshot(144, List.of()));
                var bag = BagInventory.of(stack);
                bag.upgrades().setItem(0, new ItemStack(BackpackRegistry.item(UpgradeKind.STACK_UPGRADE_TIER_4)));
                check(bag.capacity(new ItemStack(Items.COBBLESTONE)) >= 1000, "The fixture permits the enlarged physical stack");
                bag.setItem(143, new ItemStack(Items.COBBLESTONE, 1000));
                player(world).getInventory().setItem(5, bag.stack());
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            BrowserClientAcceptance.openHovered(context, 5);
            ConfiguredClientAcceptance.awaitLayout(context);
            world.getServer().waitFor(server -> player(world).containerMenu instanceof BackpackMenu menu && menu.visibleRows() == 12);
            int menuId = context.computeOnClient(client -> client.player.containerMenu.containerId);
            clickSlot(context, 143);
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().getCount() == 1000);
            context.waitFor(client -> client.player.containerMenu.getCarried().getCount() == 1000);
            check(world.getServer().computeOnServer(server -> storage(world).isEmpty()), "A real pickup moves all 1000 items to the cursor");
            cancelHeldDragOnResize(context, world, menuId, otherCobble);
            dragAcrossStorage(context, dragSlotPositions(context));
            context.waitTicks(3);
            checkConnectedDrag(context, menuId);
            world.getServer().waitFor(server -> count(storage(world), Items.COBBLESTONE) == 960
                    && player(world).containerMenu.getCarried().getCount() == 40);
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.player.containerMenu instanceof BackpackMenu menu
                    && count(menu.bag(), Items.COBBLESTONE) == 960 && menu.getCarried().getCount() == 40);
            world.getServer().runOnServer(server -> {
                var menu = (BackpackMenu) player(world).containerMenu;
                check(menu.containerId == menuId && menu.stillValid(player(world)), "The real server menu remains valid after drag release");
                assertBoundedDrag(menu);
                check(count(player(world).getInventory(), Items.COBBLESTONE) == otherCobble, "Dragging never leaks items into player inventory");
            });
            context.runOnClient(client -> assertBoundedDrag((BackpackMenu) client.player.containerMenu));
            context.takeScreenshot("storage-drag144-bounded-result");
            clickSlot(context, 143);
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty()
                    && count(storage(world), Items.COBBLESTONE) == 1000);
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.player.containerMenu.getCarried().isEmpty()
                    && count(((BackpackMenu) client.player.containerMenu).bag(), Items.COBBLESTONE) == 1000);
            check(world.getServer().computeOnServer(server -> storage(world).getItem(143).getCount()) == 40,
                    "The remainder returns through a real click into an untouched cell");
            checkConnectedDrag(context, menuId);
        } finally {
            restoreDragFixture(context, world, original, window);
        }
    }

    private static void cancelHeldDragOnResize(ClientGameTestContext context, TestSingleplayerContext world, int menuId, int otherCobble) {
        var expectedCursor = new ItemStack(Items.COBBLESTONE, 1000);
        long originalDrops = world.getServer().computeOnServer(server -> nearbyDroppedCobble(world));
        for (boolean releaseOutside : new boolean[]{false, true}) {
            int oldRows = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().visibleRows());
            int firstIndex = releaseOutside ? 2 : 0; // Distinct starts avoid vanilla's time-based double-click path.
            double[] first = storageSlotPosition(context, firstIndex);
            context.getInput().setCursorPos(first[0] + 1, first[1]);
            context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            try {
                context.getInput().setCursorPos(first[0], first[1]);
                context.waitTick();
                double[] second = storageSlotPosition(context, firstIndex + 1);
                context.getInput().setCursorPos(second[0], second[1]);
                context.waitTick();
                context.runOnClient(client -> assertNativeHeldDrag((BackpackScreen) client.gui.screen(), firstIndex));
                int scale = releaseOutside ? 2 : 3;
                context.runOnClient(client -> { client.options.guiScale().set(scale); client.resizeGui(); });
                ConfiguredClientAcceptance.awaitLayout(context);
                int newRows = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().visibleRows());
                check(newRows != oldRows, "The held drag crosses an actual viewport-row layout change");
                world.getServer().waitFor(server -> player(world).containerMenu instanceof BackpackMenu menu && menu.visibleRows() == newRows);
                double[] release = releaseOutside ? new double[]{1, 1} : storageSlotPosition(context, 0);
                if (releaseOutside) context.runOnClient(client -> {
                    var origin = (ContainerScreenAccess) (Object) client.gui.screen();
                    check(origin.fabricatedBackpacks$left() > 1 && origin.fabricatedBackpacks$top() > 1,
                            "The second release is genuinely outside the resized container");
                });
                context.getInput().setCursorPos(release[0], release[1]);
                context.waitTick();
            } finally { context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT); }
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.waitTicks(2);
            checkConnectedDrag(context, menuId);
            check(world.getServer().computeOnServer(server -> {
                var menu = (BackpackMenu) player(world).containerMenu;
                return menu.containerId == menuId && menu.stillValid(player(world)) && menu.bag().isEmpty()
                        && ItemStack.matches(menu.getCarried(), expectedCursor)
                        && count(player(world).getInventory(), Items.COBBLESTONE) == otherCobble
                        && nearbyDroppedCobble(world) == originalDrops;
            }), "A resized held drag cannot place or drop any of the 1000 cursor items; outside=" + releaseOutside);
            check(context.computeOnClient(client -> {
                var menu = (BackpackMenu) client.player.containerMenu;
                return menu.bag().isEmpty() && ItemStack.matches(menu.getCarried(), expectedCursor)
                        && count(client.player.getInventory(), Items.COBBLESTONE) == otherCobble;
            }), "The resized client keeps the exact cursor and empty storage after release; outside=" + releaseOutside);
            context.takeScreenshot("storage-drag-resize-cancel-" + (releaseOutside ? "outside" : "on-slot"));
        }
    }

    private static long nearbyDroppedCobble(TestSingleplayerContext world) {
        var player = player(world);
        return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(32)).stream()
                .filter(entity -> entity.getItem().is(Items.COBBLESTONE)).mapToLong(entity -> entity.getItem().getCount()).sum();
    }

    private static void assertNativeHeldDrag(BackpackScreen screen, int first) {
        try {
            var active = AbstractContainerScreen.class.getDeclaredField("isQuickCrafting");
            var targets = AbstractContainerScreen.class.getDeclaredField("quickCraftSlots");
            active.setAccessible(true);
            targets.setAccessible(true);
            var actualTargets = ((java.util.Set<?>) targets.get(screen)).stream()
                    .map(widget -> ((net.minecraft.client.gui.components.inventory.SlotWidget) widget).slot()).toList();
            check(active.getBoolean(screen) && actualTargets.size() == 2
                            && actualTargets.contains(screen.getMenu().getSlot(first)) && actualTargets.contains(screen.getMenu().getSlot(first + 1)),
                    "Actual held mouse input must enter native quick-crafting across both real cells before resize");
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot observe native held drag state", failure); }
    }

    private static double[] storageSlotPosition(ClientGameTestContext context, int index) {
        return context.computeOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            var slot = screen.getMenu().getSlot(index);
            var origin = (ContainerScreenAccess) (Object) screen;
            check(slot.isActive() && slot.container == screen.getMenu().bag(), "The drag uses an active physical storage cell: " + index);
            return new double[]{(origin.fabricatedBackpacks$left() + slot.x + 8.0) * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
                    (origin.fabricatedBackpacks$top() + slot.y + 8.0) * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()};
        });
    }

    private static double[][] dragSlotPositions(ClientGameTestContext context) {
        return context.computeOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            var menu = screen.getMenu();
            check(client.getWindow().getGuiScale() == 2, "The real drag runs at GUI scale 2");
            check(menu.bag().getContainerSize() == 144 && menu.bag().columns() == 12 && menu.visibleRows() == 12
                    && menu.pages() == 1 && menu.page() == 0, "All 144 storage cells are visible without paging");
            var origin = (ContainerScreenAccess) (Object) screen;
            var distinct = new java.util.HashSet<String>();
            double[][] points = new double[144][2];
            for (int index = 0; index < points.length; index++) {
                var slot = menu.getSlot(index);
                check(slot.isActive() && slot.container == menu.bag() && slot.getContainerSlot() == index,
                        "The drag target is the actual active physical storage cell " + index);
                int x = origin.fabricatedBackpacks$left() + slot.x;
                int y = origin.fabricatedBackpacks$top() + slot.y;
                check(x >= 0 && y >= 0 && x + 16 <= screen.width && y + 16 <= screen.height,
                        "Every drag target fits the rendered viewport: " + index);
                check(distinct.add(x + "," + y), "Distinct physical storage cells have distinct mouse targets");
                points[index][0] = (x + 8.0) * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth();
                points[index][1] = (y + 8.0) * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight();
            }
            return points;
        });
    }

    private static void dragAcrossStorage(ClientGameTestContext context, double[][] points) {
        context.getInput().setCursorPos(points[0][0] + 1, points[0][1]);
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        try {
            for (int row = 0; row < 12; row++) for (int column = 0; column < 12; column++) {
                int slot = row * 12 + (row % 2 == 0 ? column : 11 - column);
                context.getInput().setCursorPos(points[slot][0], points[slot][1]);
                context.waitTick();
            }
            context.takeScreenshot("storage-drag144-held-preview");
        } finally {
            context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
        }
    }

    private static void assertBoundedDrag(BackpackMenu menu) {
        int occupied = 0;
        for (int slot = 0; slot < 144; slot++) {
            ItemStack stack = menu.bag().getItem(slot);
            if (!stack.isEmpty()) occupied++;
            if (slot < 120) check(stack.is(Items.COBBLESTONE) && stack.getCount() == 8,
                    "The first 120 drag targets each receive exactly eight items: " + slot);
            else check(stack.isEmpty(), "Crossing additional cells cannot exceed the 120-target drag limit: " + slot);
        }
        check(occupied == 120, "The real drag reaches exactly 120 targets, not a smaller incidental subset");
        check(menu.getCarried().is(Items.COBBLESTONE) && menu.getCarried().getCount() == 40,
                "The forty undistributed items stay on the enlarged cursor");
        check(count(menu.bag(), Items.COBBLESTONE) + menu.getCarried().getCount() == 1000,
                "Stored plus cursor contents conserve all 1000 items");
    }

    private static void checkConnectedDrag(ClientGameTestContext context, int menuId) {
        context.runOnClient(client -> check(client.player != null && client.getConnection() != null
                        && client.getConnection().getConnection().isConnected()
                        && client.gui.screen() instanceof BackpackScreen screen
                        && screen.getMenu() == client.player.containerMenu && screen.getMenu().containerId == menuId,
                "The connected client keeps the same live backpack menu after the actual drag packet is sent"));
    }

    private static void restoreDragFixture(ClientGameTestContext context, TestSingleplayerContext world,
                                            ItemStack original, int[] window) {
        boolean connected = context.computeOnClient(client -> client.player != null && client.getConnection() != null
                && client.getConnection().getConnection().isConnected());
        if (connected) {
            if (context.computeOnClient(client -> client.gui.screen() instanceof BackpackScreen)) {
                context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null);
            }
            world.getServer().waitFor(server -> player(world).containerMenu == player(world).inventoryMenu);
            world.getServer().runOnServer(server -> {
                player(world).getInventory().setItem(5, original.copy());
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> ItemStack.matches(client.player.getInventory().getItem(5), original));
        }
        context.getInput().resizeWindow(window[0], window[1]);
        context.runOnClient(client -> { client.options.guiScale().set(window[2]); client.resizeGui(); });
    }

    private static boolean storagePageEnabled(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen().children().stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(button -> button.getMessage().getString().equals("Next page")).findFirst().orElseThrow().active);
    }
    private static boolean noResultsVisible(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen().children().stream().filter(StringWidget.class::isInstance)
                .map(StringWidget.class::cast).filter(label -> label.getMessage().getString().startsWith("No matches."))
                .findFirst().orElseThrow().isVisible());
    }
    private static BagInventory storage(TestSingleplayerContext world) { return BagInventory.of(player(world).getInventory().getItem(5)); }
}
