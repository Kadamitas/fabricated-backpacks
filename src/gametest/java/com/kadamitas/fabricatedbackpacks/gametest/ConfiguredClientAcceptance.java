package com.kadamitas.fabricatedbackpacks.gametest;

import com.google.gson.JsonParser;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.client.mixin.ContainerScreenAccess;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackIconButton;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.config.ConfigFile;
import com.kadamitas.fabricatedbackpacks.config.ServerConfig;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.BackpackLayout;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.network.ServerRules;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeEngine;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.narration.ScreenNarrationCollector;
import net.minecraft.client.gui.narration.NarrationTrigger;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import team.reborn.energy.api.EnergyStorage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.kadamitas.fabricatedbackpacks.gametest.BackpackClientGameTests.*;
import static com.kadamitas.fabricatedbackpacks.gametest.BackpackTestSupport.*;

/** Tests configured geometry and real mapped keyboard/mouse input at a small GUI viewport. */
final class ConfiguredClientAcceptance {
    private static final String LONG_FILTER_TITLE = "Advanced Filter with Sixty-four Configured Ghost Cells";
    private ConfiguredClientAcceptance() {}

    static void referenceLayout(ClientGameTestContext context, TestSingleplayerContext world) {
        int previousScale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            for (int scale : new int[]{2, 3}) {
                resizeLayout(context, scale);
                selectUpgrade(context, 0);
                int rows = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().visibleRows());
                world.getServer().waitFor(server -> player(world).containerMenu instanceof BackpackMenu menu && menu.visibleRows() == rows);
                checkCompactFrame(context, scale == 2);
                check(context.computeOnClient(client -> client.gui.screen().children().stream()
                                .filter(EditBox.class::isInstance).map(EditBox.class::cast).noneMatch(box -> box.isVisible())),
                        "An empty storage search stays collapsed until its icon is used");
                check(context.computeOnClient(client -> {
                    var menu = ((BackpackScreen) client.gui.screen()).getMenu();
                    return menu.selected().orElseThrow().kind() == UpgradeKind.ADVANCED_JUKEBOX
                            && count(menu.bag().upgradeInventory(menu.selected().orElseThrow()), Items.MUSIC_DISC_13) == 1;
                }), "The compact jukebox panel still reads its physical disc inventory");
                context.takeScreenshot("ui-netherite-jukebox-scale-" + scale);
            }
            narrowJukebox(context, world);
        } finally {
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(previousScale); client.resizeGui(); });
        }
        awaitLayout(context);
    }

    private static void narrowJukebox(ClientGameTestContext context, TestSingleplayerContext world) {
        context.getInput().resizeWindow(640, 480);
        resizeLayout(context, 2);
        context.runOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            check(screen.width == 320 && screen.height == 240, "Narrow acceptance uses the actual 320 by 240 GUI viewport");
            var panel = screen.upgradePanelBounds().orElseThrow();
            check(!screen.getMenu().getSlot(screen.getMenu().auxiliaryStart() + 11).isActive() && inside(panel, screen.width, screen.height),
                    "The side panel reflows to fewer columns when its ordinary width would clip");
            var origin = (ContainerScreenAccess) (Object) screen;
            for (var slot : screen.getMenu().slots) if (slot.isActive())
                check(inside(new ScreenRectangle(origin.fabricatedBackpacks$left() + slot.x,
                                origin.fabricatedBackpacks$top() + slot.y, 16, 16), screen.width, screen.height),
                        "The narrow viewport keeps every active slot reachable");
            for (var child : screen.children()) if (child instanceof AbstractWidget widget && widget.isVisible())
                check(inside(new ScreenRectangle(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()), screen.width, screen.height),
                        "The narrow viewport keeps every visible control reachable");
            checkControls(screen);
            checkHeadingRenderOutput(screen);
        });
        int finalRecord = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().auxiliaryStart() + 11);
        // Reach the last filled record even when it fits on page one at this GUI scale.
        for (int n = 0; n < 24 && !context.computeOnClient(client -> client.player.containerMenu.getSlot(finalRecord).isActive()); n++)
            clickButton(context, currentPageButton(context, "Next slots "));
        check(context.computeOnClient(client -> client.player.containerMenu.getSlot(finalRecord).isActive()), "The last disc is reachable at this scale");
        String before = auxiliaryClickState(context, world, finalRecord);
        context.takeScreenshot("ui-narrow320-before-record-pickup");
        clickSlot(context, finalRecord);
        context.waitTicks(5);
        world.getConnection().waitForServerboundPackets();
        world.getConnection().waitForClientboundPackets();
        context.takeScreenshot("ui-narrow320-after-record-pickup");
        String after = auxiliaryClickState(context, world, finalRecord);
        check(world.getServer().computeOnServer(server -> player(world).containerMenu.getCarried().is(Items.MUSIC_DISC_WAIT)
                        && player(world).containerMenu.getCarried().getCount() == 1 && player(world).containerMenu.getSlot(finalRecord).getItem().isEmpty())
                        && context.computeOnClient(client -> client.player.containerMenu.getCarried().is(Items.MUSIC_DISC_WAIT)
                        && client.player.containerMenu.getCarried().getCount() == 1 && client.player.containerMenu.getSlot(finalRecord).getItem().isEmpty()),
                "The real narrow-viewport click picks up exactly the final WAIT record. Before: " + before + "; after: " + after);
        clickSlot(context, finalRecord);
        world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty()
                && ((BackpackMenu) player(world).containerMenu).bag().upgradeInventory(
                        ((BackpackMenu) player(world).containerMenu).selected().orElseThrow()).getItem(11).is(Items.MUSIC_DISC_WAIT));
        context.takeScreenshot("ui-narrow320-jukebox-page-two");
    }

    private static String auxiliaryClickState(ClientGameTestContext context, TestSingleplayerContext world, int index) {
        String clientState = context.computeOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            var menu = screen.getMenu();
            var origin = (ContainerScreenAccess) (Object) screen;
            var slot = menu.getSlot(index);
            var widgetUnderCursor = origin.fabricatedBackpacks$hoveredWidget();
            var hovered = widgetUnderCursor == null ? null : widgetUnderCursor.slot();
            int x = origin.fabricatedBackpacks$left() + slot.x + 8, y = origin.fabricatedBackpacks$top() + slot.y + 8;
            var widgets = screen.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                    .filter(widget -> widget.isVisible() && widget.isMouseOver(x, y)).map(widget -> widget.getMessage().getString()).toList();
            return "client[id=" + menu.containerId + ",selected=" + menu.selectedSlot() + ",slot=" + index + ":" + slot.getItem()
                    + ",active=" + slot.isActive() + ",cursor=" + menu.getCarried() + ",click=" + x + "," + y
                    + ",slotXY=" + slot.x + "," + slot.y + ",origin=" + origin.fabricatedBackpacks$left() + "," + origin.fabricatedBackpacks$top()
                    + ",gui=" + screen.width + "x" + screen.height + ",window=" + client.getWindow().getScreenWidth() + "x" + client.getWindow().getScreenHeight()
                    + ",hovered=" + (hovered == null ? "none" : menu.slots.indexOf(hovered) + ":" + hovered.getItem())
                    + ",slotComponents=" + slot.getItem().getComponents() + ",cursorComponents=" + menu.getCarried().getComponents()
                    + ",panel=" + screen.upgradePanelBounds() + ",widgetsAtClick=" + widgets + "]";
        });
        String serverState = world.getServer().computeOnServer(server -> {
            var menu = (BackpackMenu) player(world).containerMenu;
            return "server[id=" + menu.containerId + ",selected=" + menu.selectedSlot() + ",slot=" + index + ":" + menu.getSlot(index).getItem()
                    + ",active=" + menu.getSlot(index).isActive() + ",cursor=" + menu.getCarried()
                    + ",slotComponents=" + menu.getSlot(index).getItem().getComponents()
                    + ",cursorComponents=" + menu.getCarried().getComponents() + "]";
        });
        return clientState + " " + serverState;
    }

    static void run(ClientGameTestContext context, TestSingleplayerContext world) {
        checkItemModels(context);
        basicReferenceLayout(context, world);
        placedEnergyCapabilities(context, world);
        ServerConfig previous = BackpackConfig.get();
        try {
            var json = JsonParser.parseString(ConfigFile.encode(previous)).getAsJsonObject();
            var capacity = json.getAsJsonObject("capacities").getAsJsonObject(BackpackTier.NETHERITE.id());
            capacity.addProperty("slots", 144);
            capacity.addProperty("upgrades", 10);
            var upgrades = json.getAsJsonObject("upgrades");
            upgrades.getAsJsonObject("jukebox").addProperty("size", 200);
            upgrades.getAsJsonObject("jukebox").addProperty("rowWidth", 6);
            var filters = upgrades.getAsJsonObject("filters").getAsJsonObject(UpgradeKind.ADVANCED_FILTER.id());
            filters.addProperty("slots", 64);
            filters.addProperty("columns", 6);
            ServerConfig configured = ConfigFile.decode(json.toString());
            world.getServer().runOnServer(server -> {
                BackpackConfig.configure(configured);
                var backpack = bag(BackpackTier.NETHERITE, UpgradeKind.ADVANCED_JUKEBOX, UpgradeKind.ADVANCED_FILTER);
                backpack.upgrades().getItem(1).set(DataComponents.CUSTOM_NAME, Component.literal(LONG_FILTER_TITLE));
                backpack.upgrades().setChanged();
                backpack.updateSettings(upgrade(backpack, 1), state -> state.putBoolean("enabled", false));
                var records = backpack.upgradeInventory(upgrade(backpack, 0));
                for (int slot = 16; slot < 199; slot++) records.setItem(slot, new ItemStack(Items.MUSIC_DISC_13));
                records.setItem(199, new ItemStack(Items.MUSIC_DISC_WAIT));
                var player = player(world);
                player.getInventory().setItem(4, backpack.stack());
                for (int index = 0; index < 16; index++) player.getInventory().setItem(9 + index, new ItemStack(Items.MUSIC_DISC_13));
                player.getInventory().setItem(31, new ItemStack(Items.EMERALD, 37));
                player.getInventory().setItem(32, new ItemStack(Items.DIAMOND));
                ServerPlayNetworking.send(player, new ServerRules(ConfigFile.encode(configured)));
                player.inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> { client.options.guiScale().set(3); client.resizeGui(); });
            BrowserClientAcceptance.openHovered(context, 4);
            awaitLayout(context);
            check(context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().bag().getContainerSize()) == 144,
                    "Configured storage geometry reaches the real client");
            selectUpgrade(context, 0);
            context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().selectedSlot() == 0);
            context.waitTicks(3);
            checkHeading(context, false);
            checkCompactFrame(context, false);
            for (int index = 0; index < 16; index++) {
                clickPlayerSlot(context, 9 + index);
                int auxiliary = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().auxiliaryStart());
                clickSlot(context, auxiliary + index);
            }
            world.getServer().waitFor(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(4));
                var records = bag.upgradeInventory(upgrade(bag, 0));
                return records.getContainerSize() == 200 && java.util.stream.IntStream.range(0, 200)
                        .allMatch(slot -> !records.getItem(slot).isEmpty());
            });
            var firstPage = context.computeOnClient(client -> activeAuxiliaryIndices((BackpackScreen) client.gui.screen()));
            check(!firstPage.isEmpty() && firstPage.getFirst() == 0
                            && java.util.stream.IntStream.range(0, firstPage.size()).allMatch(index -> firstPage.get(index) == index),
                    "The first 200-disc page exposes one contiguous range beginning at physical slot 0");
            int pageSize = firstPage.size();
            clickButton(context, currentPageButton(context, "Previous slots "));
            var lastPage = context.computeOnClient(client -> activeAuxiliaryIndices((BackpackScreen) client.gui.screen()));
            check(!lastPage.isEmpty() && lastPage.getLast() == 199
                            && lastPage.getFirst() == Math.floorDiv(199, pageSize) * pageSize,
                    "Previous from the first page wraps directly to the final partial page containing physical slot 199");
            clickButton(context, currentPageButton(context, "Next slots "));
            check(context.computeOnClient(client -> activeAuxiliaryIndices((BackpackScreen) client.gui.screen())).equals(firstPage),
                    "Next from the final page wraps directly back to the unchanged first page");
            int middlePage = Math.floorDiv(99, pageSize);
            for (int page = 0; page < middlePage; page++) clickButton(context, currentPageButton(context, "Next slots "));
            check(context.computeOnClient(client -> activeAuxiliaryIndices((BackpackScreen) client.gui.screen())).contains(99),
                    "Forward paging reaches the middle record at physical slot 99");
            for (int page = 0; page < middlePage; page++) clickButton(context, currentPageButton(context, "Previous slots "));
            check(context.computeOnClient(client -> activeAuxiliaryIndices((BackpackScreen) client.gui.screen())).equals(firstPage),
                    "Reverse paging returns from the middle of a 200-disc library to its first page");
            clickButton(context, currentPageButton(context, "Previous slots "));
            int lastAuxiliary = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().auxiliaryStart() + 199);
            context.waitFor(client -> client.player.containerMenu.getSlot(lastAuxiliary).isActive()
                    && client.player.containerMenu.getSlot(lastAuxiliary).getItem().is(Items.MUSIC_DISC_WAIT));
            check(context.computeOnClient(client -> client.gui.screen().children().stream()
                            .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                            .anyMatch(widget -> widget.getMessage().getString().matches("Next slots \\d+/\\d+"))),
                    "A 200-disc jukebox exposes a labeled last page with next-page navigation");
            clickSlot(context, lastAuxiliary);
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().is(Items.MUSIC_DISC_WAIT)
                    && player(world).containerMenu.getSlot(lastAuxiliary).getItem().isEmpty());
            separateSingleClicks(context);
            clickSlot(context, lastAuxiliary);
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty()
                    && player(world).containerMenu.getSlot(lastAuxiliary).getItem().is(Items.MUSIC_DISC_WAIT));
            context.takeScreenshot("configured-six-column-two-hundred-record-pages");
            selectUpgrade(context, 1);
            context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().selectedSlot() == 1);
            context.waitTicks(3);
            checkHeading(context, true);
            checkCompactFrame(context, false);
            for (int page = 1; page < 4; page++) clickButton(context, "Filters " + page + "/4");
            clickPlayerSlot(context, 32);
            clickGhost(context, 63);
            world.getServer().waitFor(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(4));
                return bag.ghost(upgrade(bag, 1), 63).is(Items.DIAMOND);
            });
            clickPlayerSlot(context, 32);
            clickButton(context, "Previous page");
            context.waitFor(client -> ((BackpackScreen) client.gui.screen()).getMenu().getSlot(143).isActive());
            clickPlayerSlot(context, 31);
            clickSlot(context, 143);
            world.getServer().waitFor(server -> BagInventory.of(player(world).getInventory().getItem(4)).getItem(143).getCount() == 37);
            check(context.computeOnClient(client -> client.gui.screen().children().stream().filter(AbstractWidget.class::isInstance)
                    .map(AbstractWidget.class::cast).filter(widget -> widget.isVisible()).allMatch(widget -> widget.getX() >= 0 && widget.getY() >= 0
                            && widget.getRight() <= client.gui.screen().width && widget.getBottom() <= client.gui.screen().height)),
                    "Every visible control fits the small configured GUI viewport");
            context.takeScreenshot("configured-filter64-storage144-small-gui");
            resizeLayout(context, 2);
            checkCompactFrame(context, true);
            check(context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().getSlot(143).isActive()),
                    "The larger viewport exposes the configured final physical row without paging");
            context.takeScreenshot("ui-configured144-full-rows-scale-2");
            resizeLayout(context, 3);
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
            mappedInput(context, InputConstants.KEY_H, -1);
            mappedInput(context, -1, InputConstants.MOUSE_BUTTON_4);
        } catch (Exception exception) { throw new AssertionError("Configured client acceptance failed", exception); }
        finally {
            context.runOnClient(client -> {
                KeyMapping.get("key.fabricated_backpacks.open").setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_B));
                KeyMapping.resetMapping();
                client.options.guiScale().set(2);
                client.resizeGui();
            });
            world.getServer().runOnServer(server -> {
                BackpackConfig.configure(previous);
                ServerPlayNetworking.send(player(world), new ServerRules(ConfigFile.encode(previous)));
            });
            world.getConnection().waitForClientboundPackets();
        }
        check(world.getServer().computeOnServer(server -> BagInventory.of(player(world).getInventory().getItem(4)).getItem(143).getCount()) == 37,
                "Returning to smaller defaults preserves the existing larger backpack contents");
        cookingPanel(context, world);
        auxiliarySwitchingAndRetainedInventory(context, world);
    }

    private static void placedEnergyCapabilities(ClientGameTestContext context, TestSingleplayerContext world) {
        BlockPos position = new BlockPos(5, 80, 4);
        ItemStack original = world.getServer().computeOnServer(server -> {
            var placed = (BackpackBlockEntity) server.overworld().getBlockEntity(position);
            check(placed != null && placed.inventory().installedUpgrades().isEmpty(),
                    "The existing Netherite display sample starts without an energy upgrade");
            for (Direction side : Direction.values()) {
                EnergyStorage neighbor = EnergyStorage.SIDED.find(server.overworld(), position.relative(side), side.getOpposite());
                check(neighbor == null || !neighbor.supportsInsertion(), "The capability fixture has no adjacent energy receiver: " + side);
            }
            return placed.stack().copy();
        });
        final List<EnergyStorage> ports;
        try {
            world.getServer().runOnServer(server -> {
                var charged = BagInventory.of(original.copy());
                charged.upgrades().setItem(0, new ItemStack(BackpackRegistry.item(UpgradeKind.BATTERY)));
                charged.updateSettings(upgrade(charged, 0), state -> state.putLong("amount", 3210));
                ((BackpackBlockEntity) server.overworld().getBlockEntity(position)).setStack(charged.stack());
            });
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.level != null && Arrays.stream(Direction.values()).allMatch(side -> {
                EnergyStorage port = EnergyStorage.SIDED.find(client.level, position, side);
                return port != null && port.supportsInsertion() && port.supportsExtraction();
            }));
            ports = context.computeOnClient(client -> Arrays.stream(Direction.values())
                    .map(side -> EnergyStorage.SIDED.find(client.level, position, side)).toList());
            context.runOnClient(client -> checkClientEnergyPorts(ports, true, true, "Output enabled"));
            world.getServer().runOnServer(server -> {
                var placed = (BackpackBlockEntity) server.overworld().getBlockEntity(position);
                check(ResourceRuntime.energyStorage(placed.inventory()).getAmount() == 3210,
                        "Client capability queries and committed writes cannot change the server's 3210 energy");
                check(UpgradeEngine.action(placed.inventory(), 0, "external_output", player(world)),
                        "The actual server action switches the placed battery to input-only");
            });
            context.waitFor(client -> ports.stream().allMatch(port -> port.supportsInsertion() && !port.supportsExtraction()));
            context.runOnClient(client -> checkClientEnergyPorts(ports, true, false, "Output disabled"));
            world.getServer().runOnServer(server -> {
                var placed = (BackpackBlockEntity) server.overworld().getBlockEntity(position);
                check(!placed.inventory().settings(upgrade(placed.inventory(), 0)).getBooleanOr("external_output", true)
                                && ResourceRuntime.energyStorage(placed.inventory()).getAmount() == 3210,
                        "Updating the cached client flags leaves the authoritative setting Off and all 3210 energy intact");
            });
        } finally {
            world.getServer().runOnServer(server -> {
                var placed = (BackpackBlockEntity) server.overworld().getBlockEntity(position);
                placed.setStack(original);
                check(ItemStack.matches(placed.stack(), original), "The placed sample's exact original stack is restored");
            });
            world.getConnection().waitForClientboundPackets();
        }
        context.waitFor(client -> ports.stream().allMatch(port -> !port.supportsInsertion() && !port.supportsExtraction()));
        context.runOnClient(client -> checkClientEnergyPorts(ports, false, false, "Original sample restored"));
        world.getServer().runOnServer(server -> check(ItemStack.matches(
                ((BackpackBlockEntity) server.overworld().getBlockEntity(position)).stack(), original),
                "Late client capability calls preserve the restored sample's items and components"));
    }

    private static void checkClientEnergyPorts(List<EnergyStorage> ports, boolean input, boolean output, String phase) {
        check(ports.size() == 6, "Energy capabilities are checked on all six physical sides");
        for (int index = 0; index < ports.size(); index++) {
            EnergyStorage port = ports.get(index);
            String label = phase + ", " + Direction.values()[index];
            check(port != null && port.supportsInsertion() == input && port.supportsExtraction() == output,
                    label + ": the retained API handle reports the current synchronized capabilities");
            check(port.getAmount() == 0 && port.getCapacity() == 0, label + ": public capability flags reveal no quantities");
            try (Transaction transaction = Transaction.openOuter()) {
                check(port.insert(17, transaction) == 0 && port.extract(17, transaction) == 0,
                        label + ": client-side API insertion and extraction both return zero");
                transaction.commit();
            }
            check(port.getAmount() == 0 && port.getCapacity() == 0, label + ": committing a client query creates no energy");
        }
    }

    private static void basicReferenceLayout(ClientGameTestContext context, TestSingleplayerContext world) {
        int previousScale = context.computeOnClient(client -> client.options.guiScale().get());
        world.getServer().waitFor(server -> player(world).containerMenu == player(world).inventoryMenu);
        var original = world.getServer().computeOnServer(server -> player(world).getInventory().getItem(7).copy());
        try {
            world.getServer().runOnServer(server -> {
                var basic = bag(BackpackTier.LEATHER);
                check(basic.getContainerSize() == 27 && basic.isEmpty(), "The basic reference fixture is a real empty 27-slot backpack");
                player(world).getInventory().setItem(7, basic.stack());
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            BrowserClientAcceptance.openHovered(context, 7);
            for (int scale : new int[]{2, 3}) {
                resizeLayout(context, scale);
                check(context.computeOnClient(client -> {
                    var screen = (BackpackScreen) client.gui.screen();
                    return screen.getMenu().bag().getContainerSize() == 27 && screen.getMenu().bag().isEmpty()
                            && screen.getMenu().selected().isEmpty() && screen.upgradePanelBounds().isEmpty();
                }), "An empty basic backpack shows its compact three-row body without an unused upgrade panel");
                checkCompactFrame(context, true);
                context.takeScreenshot("ui-basic27-empty-scale-" + scale);
            }
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
        } finally {
            world.getServer().runOnServer(server -> {
                player(world).closeContainer();
                player(world).getInventory().setItem(7, original);
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> { client.options.guiScale().set(previousScale); client.resizeGui(); });
        }
    }

    private static void auxiliarySwitchingAndRetainedInventory(ClientGameTestContext context, TestSingleplayerContext world) {
        var fixture = world.getServer().computeOnServer(server -> {
            var player = player(world);
            ItemStack previousBag = player.getInventory().getItem(7).copy();
            ItemStack previousLoose = player.getInventory().getItem(9).copy();
            ItemStack previousSmall = player.getInventory().getItem(10).copy();
            var bag = bag(BackpackTier.NETHERITE, UpgradeKind.TANK, UpgradeKind.TANK);
            // Slot 2 stays empty for the retained-jukebox installation below. The charged
            // battery has no container inputs or external receiver, so ticking cannot drain it.
            bag.upgrades().setItem(3, new ItemStack(BackpackRegistry.item(UpgradeKind.BATTERY)));
            bag.updateSettings(upgrade(bag, 3), settings -> settings.putLong("amount", 12_345));
            var first = bag.upgradeInventory(upgrade(bag, 0));
            var buckets = new ItemStack(Items.BUCKET, 3);
            buckets.set(DataComponents.CUSTOM_NAME, Component.literal("First tank buckets"));
            first.setItem(0, buckets);
            first.setItem(1, new ItemStack(Items.WATER_BUCKET));
            var second = bag.upgradeInventory(upgrade(bag, 1));
            var bottles = new ItemStack(Items.GLASS_BOTTLE, 7);
            bottles.set(DataComponents.CUSTOM_NAME, Component.literal("Second tank bottles"));
            second.setItem(0, bottles);
            second.setItem(1, new ItemStack(Items.LAVA_BUCKET));
            // Both tanks are empty: empty drain inputs and already-full fill inputs cannot process.
            // That leaves ordinary server resource ticking enabled while these exact snapshots stay stable.
            var records = new net.minecraft.world.SimpleContainer(200);
            records.setItem(0, new ItemStack(Items.MUSIC_DISC_13));
            records.setItem(99, new ItemStack(Items.MUSIC_DISC_BLOCKS));
            var finalDisc = new ItemStack(Items.MUSIC_DISC_CAT);
            finalDisc.set(DataComponents.CUSTOM_NAME, Component.literal("Retained final record"));
            records.setItem(199, finalDisc);
            InventorySnapshot retained = InventorySnapshot.capture(records);
            var loose = new ItemStack(BackpackRegistry.item(UpgradeKind.ADVANCED_JUKEBOX));
            loose.set(BagComponents.CONTENTS, retained);
            var small = new ItemStack(BackpackRegistry.item(UpgradeKind.ADVANCED_JUKEBOX));
            small.set(BagComponents.CONTENTS, new InventorySnapshot(24, java.util.List.of()));
            player.getInventory().setItem(7, bag.stack());
            player.getInventory().setItem(9, loose);
            player.getInventory().setItem(10, small);
            player.inventoryMenu.broadcastChanges();
            return new AuxiliaryFixture(previousBag, previousLoose, previousSmall, InventorySnapshot.capture(first), InventorySnapshot.capture(second), retained);
        });
        try {
            world.getConnection().waitForClientboundPackets();
            BrowserClientAcceptance.openHovered(context, 7);
            awaitLayout(context);
            var clientMenu = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu());
            var serverMenu = world.getServer().computeOnServer(server -> player(world).containerMenu);
            int auxiliary = context.computeOnClient(client -> clientMenu.auxiliaryStart());
            for (int selected : new int[]{0, 1, 0}) {
                selectUpgrade(context, selected);
                assertTankPair(context, world, fixture.first(), fixture.second(), ItemStack.EMPTY, selected);
            }
            context.takeScreenshot("ui-two-tank-tab-switching");
            for (int selected : new int[]{0, 1}) {
                selectUpgrade(context, selected);
                ItemStack expectedCursor = (selected == 0 ? fixture.first() : fixture.second()).entries().getFirst().create();
                clickSlot(context, auxiliary);
                world.getServer().waitFor(server -> ItemStack.matches(player(world).containerMenu.getCarried(), expectedCursor));
                assertTankPair(context, world, selected == 0 ? withoutSlot(fixture.first(), 0) : fixture.first(),
                        selected == 1 ? withoutSlot(fixture.second(), 0) : fixture.second(), expectedCursor, selected);
                clickSlot(context, auxiliary);
                world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty());
                assertTankPair(context, world, fixture.first(), fixture.second(), ItemStack.EMPTY, selected);
            }

            selectUpgrade(context, 3);
            ItemStack batteryCursor = context.computeOnClient(client -> clientMenu.getCarried().copy());
            for (boolean enabled : new boolean[]{false, true}) {
                clickButton(context, "Options");
                clickButton(context, "Power nearby machines  •  " + (enabled ? "Off" : "On"));
                world.getServer().waitFor(server -> {
                    var bag = ((BackpackMenu) player(world).containerMenu).bag();
                    return bag.settings(upgrade(bag, 3)).getBooleanOr("external_output", true) == enabled;
                });
                check(world.getServer().computeOnServer(server -> {
                    var menu = (BackpackMenu) player(world).containerMenu;
                    return ResourceRuntime.batteryStored(menu.bag(), 3) == 12_345 && ItemStack.matches(menu.getCarried(), batteryCursor);
                }), "The real battery output toggle preserves every stored energy unit and the server cursor");
                world.getConnection().waitForClientboundPackets();
                context.waitFor(client -> clientMenu.bag().settings(upgrade(clientMenu.bag(), 3)).getBooleanOr("external_output", true) == enabled
                        && client.gui.screen().children().stream().anyMatch(child -> child instanceof Button button
                        && button.getMessage().getString().equals("Power nearby machines  •  " + (enabled ? "On" : "Off"))));
                clickButton(context, "Back to bag");
                check(context.computeOnClient(client -> ResourceRuntime.batteryStored(clientMenu.bag(), 3) == 12_345
                                && ItemStack.matches(clientMenu.getCarried(), batteryCursor)),
                        "Battery output settings synchronize without consuming charge or cursor items on the actual client");
                assertTankPair(context, world, fixture.first(), fixture.second(), batteryCursor, 3);
            }
            context.takeScreenshot("ui-battery-external-output-restored");

            // First install into the empty physical slot of this already-open menu. Then replace
            // the selected empty 24-slot with retained 200-slot using a real swap, without another tab action.
            clickPlayerSlot(context, 10);
            clickSlot(context, context.computeOnClient(client -> clientMenu.upgradeSlotStart() + 2));
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty()
                    && BackpackRegistry.kind(((BackpackMenu) player(world).containerMenu).bag().upgrades().getItem(2)).orElse(null) == UpgradeKind.ADVANCED_JUKEBOX);
            selectUpgrade(context, 2);
            check(context.computeOnClient(client -> clientMenu.bag().inventorySlots(upgrade(clientMenu.bag(), 2)) == 24
                            && clientMenu.bag().upgradeInventory(upgrade(clientMenu.bag(), 2)).isEmpty()),
                    "The same-kind swap begins with the selected real empty 24-slot inventory");
            var previousPages = context.computeOnClient(client -> slotPageLabels((BackpackScreen) client.gui.screen()));
            context.takeScreenshot("ui-selected24-before-retained200-swap");
            clickPlayerSlot(context, 9);
            clickSlot(context, context.computeOnClient(client -> clientMenu.upgradeSlotStart() + 2));
            world.getServer().waitFor(server -> {
                var menu = (BackpackMenu) player(world).containerMenu;
                return menu.selectedSlot() == 2 && emptyTwentyFourRecordUpgrade(menu.getCarried())
                        && snapshotMatches(menu.bag().upgradeInventory(upgrade(menu.bag(), 2)), fixture.records());
            });
            clickPlayerSlot(context, 9);
            world.getServer().waitFor(server -> player(world).containerMenu.getCarried().isEmpty()
                    && emptyTwentyFourRecordUpgrade(player(world).getInventory().getItem(9)));
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> client.gui.screen() instanceof BackpackScreen screen && screen.getMenu() == clientMenu
                    && clientMenu.selectedSlot() == 2 && clientMenu.bag().inventorySlots(upgrade(clientMenu.bag(), 2)) == 200
                    && !slotPageLabels(screen).equals(previousPages));
            check(context.computeOnClient(client -> client.player.containerMenu == clientMenu)
                            && world.getServer().computeOnServer(server -> player(world).containerMenu == serverMenu),
                    "The saved larger jukebox swaps into the same selected slot of the same already-open client and server menu");
            check(context.computeOnClient(client -> emptyTwentyFourRecordUpgrade(client.player.getInventory().getItem(9))
                            && clientMenu.getCarried().isEmpty()),
                    "The real same-kind swap returns exactly the displaced empty 24-slot upgrade to its vacated source slot");
            check(context.computeOnClient(client -> snapshotMatches(clientMenu.bag().upgradeInventory(upgrade(clientMenu.bag(), 2)), fixture.records())),
                    "Installing a retained 200-slot inventory delivers every saved record and its exact component data");
            var seenPages = new java.util.HashSet<String>();
            while (!context.computeOnClient(client -> clientMenu.getSlot(auxiliary + 199).isActive())) {
                String page = context.computeOnClient(client -> client.gui.screen().children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> button.isVisible() && button.active && button.getMessage().getString().startsWith("Next slots "))
                        .map(button -> button.getMessage().getString()).findFirst().orElseThrow());
                check(seenPages.add(page) && seenPages.size() <= 200, "Real slot-page controls must reach physical slot 199 without cycling: " + seenPages);
                clickButton(context, page);
            }
            check(!seenPages.isEmpty(), "The retained 200-slot fixture really exercises auxiliary paging");
            context.takeScreenshot("ui-retained200-jukebox-final-page");
            ItemStack finalDisc = fixture.records().entries().stream().filter(entry -> entry.slot() == 199).findFirst().orElseThrow().create();
            String beforePickup = auxiliaryClickState(context, world, auxiliary + 199);
            clickSlot(context, auxiliary + 199);
            context.waitTicks(5);
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.takeScreenshot("ui-retained200-after-record-pickup");
            String afterPickup = auxiliaryClickState(context, world, auxiliary + 199);
            check(context.computeOnClient(client -> ItemStack.matches(clientMenu.getCarried(), finalDisc)
                            && snapshotMatches(clientMenu.bag().upgradeInventory(upgrade(clientMenu.bag(), 2)), withoutSlot(fixture.records(), 199)))
                            && world.getServer().computeOnServer(server -> ItemStack.matches(player(world).containerMenu.getCarried(), finalDisc)
                            && snapshotMatches(((BackpackMenu) player(world).containerMenu).bag()
                            .upgradeInventory(upgrade(((BackpackMenu) player(world).containerMenu).bag(), 2)), withoutSlot(fixture.records(), 199))),
                    "A real click picks up physical record 199 exactly once, leaving the other retained records unchanged. Before: "
                            + beforePickup + "; after: " + afterPickup);
            // These are two separate clicks, not vanilla's same-slot double-click collection.
            // Accelerated test ticks do not establish the native MouseHandler wall-clock threshold.
            separateSingleClicks(context);
            String beforeReturn = auxiliaryClickState(context, world, auxiliary + 199);
            clickSlot(context, auxiliary + 199);
            context.waitTicks(5);
            world.getConnection().waitForServerboundPackets();
            world.getConnection().waitForClientboundPackets();
            context.takeScreenshot("ui-retained200-after-record-return-click");
            String afterReturn = auxiliaryClickState(context, world, auxiliary + 199);
            check(context.computeOnClient(client -> clientMenu.getCarried().isEmpty()
                            && snapshotMatches(clientMenu.bag().upgradeInventory(upgrade(clientMenu.bag(), 2)), fixture.records()))
                            && world.getServer().computeOnServer(server -> player(world).containerMenu.getCarried().isEmpty()
                            && snapshotMatches(((BackpackMenu) player(world).containerMenu).bag()
                            .upgradeInventory(upgrade(((BackpackMenu) player(world).containerMenu).bag(), 2)), fixture.records())),
                    "The separate real return click empties both cursors and restores every exact record component/count. Before: "
                            + beforeReturn + "; after: " + afterReturn);
            assertTankPair(context, world, fixture.first(), fixture.second(), ItemStack.EMPTY, 2);
            check(context.computeOnClient(client -> snapshotMatches(clientMenu.bag().upgradeInventory(upgrade(clientMenu.bag(), 2)), fixture.records()))
                            && world.getServer().computeOnServer(server -> snapshotMatches(((BackpackMenu) player(world).containerMenu).bag()
                            .upgradeInventory(upgrade(((BackpackMenu) player(world).containerMenu).bag(), 2)), fixture.records())),
                    "Returning the retained final record preserves all 200 physical addresses, counts and names on both sides");
            context.takeScreenshot("ui-retained200-jukebox-record-returned");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
        } finally {
            world.getServer().runOnServer(server -> {
                var player = player(world);
                player.closeContainer();
                player.getInventory().setItem(7, fixture.previousBag());
                player.getInventory().setItem(9, fixture.previousLoose());
                player.getInventory().setItem(10, fixture.previousSmall());
                player.inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
        }
    }

    private static void separateSingleClicks(ClientGameTestContext context) {
        long before = context.computeOnClient(client -> net.minecraft.util.Util.getMillis());
        try {
            Thread.sleep(net.minecraft.client.MouseHandler.DOUBLE_CLICK_THRESHOLD_MS + 1);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while separating two ordinary mouse clicks", failure);
        }
        long elapsed = context.computeOnClient(client -> net.minecraft.util.Util.getMillis()) - before;
        check(elapsed >= net.minecraft.client.MouseHandler.DOUBLE_CLICK_THRESHOLD_MS,
                "The return press must occur outside the native double-click window; elapsed=" + elapsed);
    }

    private static void assertTankPair(ClientGameTestContext context, TestSingleplayerContext world,
                                       InventorySnapshot first, InventorySnapshot second, ItemStack cursor, int selected) {
        check(world.getServer().computeOnServer(server -> {
            var menu = (BackpackMenu) player(world).containerMenu;
            return menu.selectedSlot() == selected && ItemStack.matches(menu.getCarried(), cursor)
                    && snapshotMatches(menu.bag().upgradeInventory(upgrade(menu.bag(), 0)), first)
                    && snapshotMatches(menu.bag().upgradeInventory(upgrade(menu.bag(), 1)), second);
        }), "Real tank tab interaction preserves both exact server inventories and the cursor");
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(2);
        check(context.computeOnClient(client -> {
            var menu = ((BackpackScreen) client.gui.screen()).getMenu();
            return menu.selectedSlot() == selected && ItemStack.matches(menu.getCarried(), cursor)
                    && snapshotMatches(menu.bag().upgradeInventory(upgrade(menu.bag(), 0)), first)
                    && snapshotMatches(menu.bag().upgradeInventory(upgrade(menu.bag(), 1)), second);
        }), "Native tab/data synchronization must not copy the selected tank's cells into another client upgrade");
    }

    private static boolean snapshotMatches(net.minecraft.world.Container actual, InventorySnapshot expected) {
        if (actual.getContainerSize() != expected.size()) return false;
        for (int slot = 0; slot < actual.getContainerSize(); slot++) {
            ItemStack wanted = ItemStack.EMPTY;
            for (var entry : expected.entries()) if (entry.slot() == slot) { wanted = entry.create(); break; }
            if (!ItemStack.matches(actual.getItem(slot), wanted)) return false;
        }
        return true;
    }

    private static InventorySnapshot withoutSlot(InventorySnapshot inventory, int slot) {
        return new InventorySnapshot(inventory.size(), inventory.entries().stream().filter(entry -> entry.slot() != slot).toList());
    }

    private static java.util.List<String> slotPageLabels(BackpackScreen screen) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.isVisible() && button.active && button.getMessage().getString().startsWith("Next slots "))
                .map(button -> button.getMessage().getString()).toList();
    }

    private static java.util.List<Integer> activeAuxiliaryIndices(BackpackScreen screen) {
        var menu = screen.getMenu();
        return java.util.stream.IntStream.range(0, menu.auxiliaryCount())
                .filter(index -> menu.getSlot(menu.auxiliaryStart() + index).isActive()).boxed().toList();
    }

    private static String currentPageButton(ClientGameTestContext context, String prefix) {
        return context.computeOnClient(client -> client.gui.screen().children().stream()
                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(widget -> widget.isVisible() && widget.active && widget.getMessage().getString().startsWith(prefix))
                .map(widget -> widget.getMessage().getString()).findFirst().orElseThrow());
    }

    private static boolean emptyTwentyFourRecordUpgrade(ItemStack stack) {
        var inventory = stack.get(BagComponents.CONTENTS);
        return stack.getCount() == 1 && BackpackRegistry.kind(stack).orElse(null) == UpgradeKind.ADVANCED_JUKEBOX
                && inventory != null && inventory.size() == 24 && inventory.entries().isEmpty();
    }

    private record AuxiliaryFixture(ItemStack previousBag, ItemStack previousLoose, ItemStack previousSmall, InventorySnapshot first,
                                    InventorySnapshot second, InventorySnapshot records) {}

    static void awaitLayout(ClientGameTestContext context) {
        context.waitFor(client -> client.gui.screen() instanceof BackpackScreen screen
                && screen.getMenu().visibleRows() == Math.min(screen.getMenu().bag().rows(), BackpackLayout.rowsForViewport(
                        screen.getMenu().bag().rows(), screen.height, screen.getMenu().bag().upgrades().getContainerSize())));
        context.waitTicks(2);
    }

    private static void resizeLayout(ClientGameTestContext context, int scale) {
        context.runOnClient(client -> { client.options.guiScale().set(scale); client.resizeGui(); });
        awaitLayout(context);
        check(context.computeOnClient(client -> client.getWindow().getGuiScale()) == scale,
                "Layout acceptance uses the requested actual GUI scale " + scale);
    }

    private static void checkCompactFrame(ClientGameTestContext context, boolean fullRows) {
        context.runOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            var menu = screen.getMenu();
            var layout = menu.layout();
            var origin = (ContainerScreenAccess) (Object) screen;
            int left = origin.fabricatedBackpacks$left();
            int top = origin.fabricatedBackpacks$top();
            var panel = screen.upgradePanelBounds();
            var toolbar = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.isVisible() && button.getY() < top + BackpackLayout.TOOLBAR_HEIGHT).toList();
            check(toolbar.stream().map(button -> button.getMessage().getString()).toList()
                            .equals(List.of("Find", "Sort", "Recipes", "Settings", "Help")), "Everyday tasks are visible in reading order");
            int right = toolbar.getLast().getRight() + 2;
            check(Math.abs(screen.width - right - left) <= 1 && left >= 0 && top >= 0
                            && top + menu.imageHeight() <= screen.height, "The task bar and bag fit the scaled viewport");
            check(layout.storageX() > layout.upgradeSlotX() + 16 && layout.storageY() >= BackpackLayout.TOOLBAR_HEIGHT + 16,
                    "Storage starts below the toolbar and beside the upgrade slots");
            if (fullRows) check(menu.visibleRows() == menu.bag().rows(), "Every physical storage row is visible when the viewport has room");
            else check(menu.visibleRows() < menu.bag().rows(), "The smaller viewport uses actual paging without squeezing slot hit targets");
            for (int index = 0; index < layout.visibleUpgradeSlots(); index++) {
                var slot = menu.getSlot(menu.upgradeSlotStart() + index);
                check(slot.x == layout.upgradeSlotX() && slot.y == layout.upgradeSlotY(index) && slot.x + 16 < layout.storageX(),
                        "Physical upgrade slot " + index + " remains on the left at the specified spacing");
                if (slot.isActive()) {
                    var window = client.getWindow();
                    var mouse = client.mouseHandler;
                    double scaleX = (double) window.getScreenWidth() / window.getGuiScaledWidth();
                    double scaleY = (double) window.getScreenHeight() / window.getGuiScaledHeight();
                    double oldX = mouse.getScaledXPos(window) * scaleX, oldY = mouse.getScaledYPos(window) * scaleY;
                    try {
                        for (int edge : new int[]{0, 15}) {
                            // Native hover reads the live cursor, independently of the extracted frame.
                            mouse.onMove(window.handle(), (left + slot.x + 8) * scaleX, (top + slot.y + edge + 0.5) * scaleY, 0, 0);
                            var hovered = origin.fabricatedBackpacks$hoveredWidget();
                            check(hovered != null && hovered.slot() == slot,
                                    "Native hit test at both edges of compact upgrade slot " + index + ", edge " + edge);
                        }
                    } finally {
                        mouse.onMove(window.handle(), oldX, oldY, 0, 0);
                    }
                }
            }
            var playerStart = menu.slots.stream().filter(slot -> slot.container == client.player.getInventory()
                    && slot.getContainerSlot() == 9).findFirst().orElseThrow();
            check(playerStart.x == layout.inventoryX() && playerStart.y == layout.inventoryY()
                            && layout.inventoryX() + 80 == layout.storagePanelX() + layout.storageWidth() / 2,
                    "The 176-pixel player inventory frame is centered below storage");
            for (var slot : menu.slots) if (slot.isActive()) {
                check(inside(new ScreenRectangle(left + slot.x, top + slot.y, 16, 16), screen.width, screen.height),
                        "Every active physical slot fits the viewport: " + slot.index);
                if (slot.container == menu.bag()) {
                    int rank = menu.storageRank(slot.getContainerSlot());
                    check(rank >= 0 && slot.x == layout.storageX() + rank % menu.bag().columns() * 18
                                    && slot.y == layout.storageY() + rank / menu.bag().columns() % menu.visibleRows() * 18,
                            "Actual storage hit targets use the body grid and current visible row count: " + slot.index);
                }
            }
            checkControls(screen);
            check(panel.isPresent() == menu.selected().isPresent(), "An installed upgrade owns the open panel");
            panel.ifPresent(bounds -> check(inside(bounds, screen.width, screen.height) && bounds.left() >= left + layout.tabX()
                    && bounds.top() >= top + BackpackLayout.TOOLBAR_HEIGHT && bounds.right() == right,
                    "The upgrade panel stays beside the bag without covering the toolbar"));
            for (var upgrade : menu.bag().installedUpgrades()) {
                screen.upgradeTabBounds(upgrade.slot()).ifPresent(bounds ->
                        check(inside(bounds, screen.width, screen.height) && bounds.left() >= left + layout.tabX()
                                && panel.map(area -> area.intersection(bounds) == null).orElse(true),
                                "Each upgrade shortcut has its own visible position"));
            }
            var resources = menu.bag().installedUpgrades().stream().filter(upgrade -> upgrade.kind() == UpgradeKind.TANK
                    || upgrade.kind() == UpgradeKind.BATTERY).toList();
            for (int index = 0; index < resources.size(); index++) {
                var resource = resources.get(index);
                if (menu.filtering()) check(screen.resourceBounds(resource.slot()).isEmpty(), "Filtering hides resource hit targets");
                else {
                    var bounds = screen.resourceBounds(resource.slot()).orElseThrow();
                    int footprint = menu.bag().columns() - resources.size() * 2 + index * 2;
                    check(bounds.left() == left + menu.storageX() + footprint * 18 + 9 && bounds.top() == top + menu.storageY()
                                    && bounds.width() == 16 && bounds.height() == menu.visibleRows() * 18 - 2
                                    && inside(bounds, screen.width, screen.height),
                            "The slim 16-pixel resource gauge stays at offset 9 inside its reserved two-column footprint");
                }
            }
            checkHeadingRenderOutput(screen);
        });
    }

    /** Inspect the real render output so a clickable but clipped or invisible label cannot pass. */
    static void checkControls(net.minecraft.client.gui.screens.Screen screen) {
        var client = net.minecraft.client.Minecraft.getInstance();
        var state = new GuiRenderState();
        screen.extractRenderState(new GuiGraphicsExtractor(client, state, -1, -1));
        var runs = new ArrayList<GuiTextRenderState>();
        state.forEachText(runs::add);
        var controls = new ArrayList<ScreenRectangle>();
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || !widget.isVisible()
                    || !(widget instanceof net.minecraft.client.gui.components.AbstractButton || widget instanceof EditBox)) continue;
            var area = new ScreenRectangle(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
            String label = widget instanceof com.kadamitas.fabricatedbackpacks.client.screen.BagButton action
                    ? action.caption().getString() : widget.getMessage().getString();
            check(inside(area, screen.width, screen.height), "Every control fits the window: " + label);
            check(controls.stream().noneMatch(other -> area.intersection(other) != null),
                    "Controls have separate click targets: " + label + " at " + area);
            controls.add(area);
            if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container) {
                var origin = (ContainerScreenAccess) (Object) screen;
                for (var slot : container.getMenu().slots) if (slot.isActive())
                    check(area.intersection(new ScreenRectangle(origin.fabricatedBackpacks$left() + slot.x,
                            origin.fabricatedBackpacks$top() + slot.y, 16, 16)) == null,
                            "A control cannot intercept an item click: " + label + " and " + slot.index);
            }
            if (widget instanceof Button && !(widget instanceof BackpackIconButton)) {
                var text = runs.stream().filter(run -> run.bounds() != null && run.bounds().intersection(area) != null)
                        .map(run -> plain(nativeText(run))).toList();
                check(!label.isBlank() && text.contains(label), "Read the full button label without hovering: " + label + " rendered as " + text);
            }
        }
    }

    private static boolean inside(ScreenRectangle bounds, int width, int height) {
        return bounds.left() >= 0 && bounds.top() >= 0 && bounds.right() <= width && bounds.bottom() <= height;
    }

    private static void cookingPanel(ClientGameTestContext context, TestSingleplayerContext world) {
        var original = world.getServer().computeOnServer(server -> new ItemStack[]{player(world).getInventory().getItem(7).copy(),
                player(world).getInventory().getItem(9).copy(), player(world).getInventory().getItem(10).copy()});
        int previousScale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            world.getServer().runOnServer(server -> {
                var bag = bag(BackpackTier.NETHERITE, UpgradeKind.ADVANCED_JUKEBOX, UpgradeKind.AUTO_SMELTING);
                bag.updateSettings(upgrade(bag, 1), settings -> settings.putBoolean("enabled", false));
                player(world).getInventory().setItem(7, bag.stack());
                player(world).getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 2));
                player(world).getInventory().setItem(10, new ItemStack(Items.COAL));
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            BrowserClientAcceptance.openHovered(context, 7);
            selectUpgrade(context, 1);
            awaitLayout(context);
            int auxiliary = context.computeOnClient(client -> ((BackpackScreen) client.gui.screen()).getMenu().auxiliaryStart());
            clickPlayerSlot(context, 9);
            clickCookingGhost(context, 0);
            clickSlot(context, auxiliary);
            clickPlayerSlot(context, 10);
            clickCookingGhost(context, 8);
            clickSlot(context, auxiliary + 1);
            world.getServer().waitFor(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(7));
                var input = bag.upgradeInventory(upgrade(bag, 1));
                return input.getItem(0).is(Items.RAW_IRON) && input.getItem(0).getCount() == 2 && input.getItem(1).is(Items.COAL);
            });
            CookingGuard guard = world.getServer().computeOnServer(server -> cookingGuard(
                    BagInventory.of(player(world).getInventory().getItem(7)), player(world)));
            for (int scale : new int[]{2, 3}) {
                resizeLayout(context, scale);
                checkCompactFrame(context, scale == 2);
                checkCookingFilterGeometry(context);
                cookingControlStates(context, world, guard, scale);
                context.takeScreenshot("ui-auto-smelting-paused-scale-" + scale);
            }
            clickButton(context, "Options");
            clickButton(context, "Auto-smelt  •  Off");
            clickButton(context, "Back to bag");
            context.waitFor(client -> {
                var menu = ((BackpackScreen) client.gui.screen()).getMenu();
                var state = menu.bag().settings(menu.selected().orElseThrow());
                return state.getBooleanOr("burning", false) && state.getIntOr("cook_progress", 0) > 0;
            });
            checkCompactFrame(context, false);
            checkCookingFilterGeometry(context);
            context.takeScreenshot("ui-auto-smelting-running");
            world.getServer().waitFor(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(7));
                return count(bag, Items.IRON_INGOT) + count(bag.upgradeInventory(upgrade(bag, 1)), Items.IRON_INGOT) == 2;
            }, 800);
            clickButton(context, "Options");
            clickButton(context, "Auto-smelt  •  On");
            clickButton(context, "Next page");
            int before = world.getServer().computeOnServer(server -> player(world).totalExperience);
            clickButton(context, "Collect cooking XP  •  1");
            world.getServer().waitFor(server -> player(world).totalExperience == before + 1);
            clickButton(context, "Back to bag");
            world.getServer().waitFor(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(7));
                return !bag.settings(upgrade(bag, 1)).getBooleanOr("enabled", true);
            });
            check(world.getServer().computeOnServer(server -> {
                var bag = BagInventory.of(player(world).getInventory().getItem(7));
                var inventory = bag.upgradeInventory(upgrade(bag, 1));
                return count(bag, Items.RAW_IRON) + count(inventory, Items.RAW_IRON) == 0
                        && count(bag, Items.COAL) + count(inventory, Items.COAL) == 0
                        && bag.settings(upgrade(bag, 1)).getIntOr("burn_total", 0) > 0
                        && player(world).containerMenu.getCarried().isEmpty();
            }), "Compact cooker slots and enable controls preserve two-item recipe output and one consumed fuel item");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
        } finally {
            world.getServer().runOnServer(server -> {
                player(world).closeContainer();
                player(world).getInventory().setItem(7, original[0]);
                player(world).getInventory().setItem(9, original[1]);
                player(world).getInventory().setItem(10, original[2]);
                player(world).inventoryMenu.broadcastChanges();
            });
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> { client.options.guiScale().set(previousScale); client.resizeGui(); });
        }
    }

    private record CookingControls(String mode, String match, boolean damage, boolean components) {
        static CookingControls defaults() { return new CookingControls("ALLOW", "ITEM", false, false); }
        boolean matches(CompoundTag settings) {
            return settings.getStringOr("input_filter_mode", "ALLOW").equals(mode)
                    && settings.getStringOr("input_filter_match", "ITEM").equals(match)
                    && settings.getBooleanOr("input_match_damage", false) == damage
                    && settings.getBooleanOr("input_match_components", false) == components;
        }
    }
    private record CookingClick(String label, CookingControls result) {}
    private record CookingGuard(String identity, InventorySnapshot storage, InventorySnapshot auxiliary,
                                InventorySnapshot filters, InventorySnapshot player, ItemStack cursor, CompoundTag otherSettings) {}

    private static void clickCookingGhost(ClientGameTestContext context, int index) {
        double[] position = context.computeOnClient(client -> {
            var bounds = ((BackpackScreen) client.gui.screen()).ghostBounds(index).orElseThrow();
            return new double[]{bounds.left() + 8, bounds.top() + 8};
        });
        clickAt(context, position[0], position[1], InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static void cookingControlStates(ClientGameTestContext context, TestSingleplayerContext world, CookingGuard guard, int scale) {
        check(guard.filters().entries().size() == 2
                        && guard.filters().entries().stream().anyMatch(entry -> entry.slot() == 0 && entry.count() == 1 && entry.create().is(Items.RAW_IRON))
                        && guard.filters().entries().stream().anyMatch(entry -> entry.slot() == 8 && entry.count() == 1 && entry.create().is(Items.COAL)),
                "Real ghost clicks remember one input and one fuel without consuming the physical furnace stacks");
        checkCookingState(context, world, guard, CookingControls.defaults(), "ALLOW", "ANY");
        clickButton(context, "Options");
        context.runOnClient(client -> checkControls(client.gui.screen()));
        context.takeScreenshot("ui-smelting-options-scale-" + scale);
        var byMod = new CookingControls("ALLOW", "NAMESPACE", false, false);
        for (var step : List.of(
                new CookingClick("Use  •  Only these", new CookingControls("BLOCK", "ITEM", false, false)),
                new CookingClick("Use  •  Skip these", new CookingControls("CONTENTS", "ITEM", false, false)),
                new CookingClick("Use  •  Match the bag", CookingControls.defaults()),
                new CookingClick("Match by  •  Same item", byMod),
                new CookingClick("Check wear  •  Off", new CookingControls("ALLOW", "NAMESPACE", true, false)),
                new CookingClick("Check wear  •  On", byMod),
                new CookingClick("Match by  •  Same mod", new CookingControls("ALLOW", "TAGS", false, false)),
                new CookingClick("Match by  •  Item groups", CookingControls.defaults()))) {
            clickButton(context, "Food and ore  •  " + step.label());
            checkCookingState(context, world, guard, step.result(), "ALLOW", "ANY");
        }
        for (var pair : List.of(new String[]{"Only these", "BLOCK"}, new String[]{"Skip these", "CONTENTS"},
                new String[]{"Match the bag", "ALLOW"})) {
            clickButton(context, "Fuel  •  Use  •  " + pair[0]);
            checkCookingState(context, world, guard, CookingControls.defaults(), pair[1], "ANY");
        }
        clickButton(context, "Next page");
        context.runOnClient(client -> checkControls(client.gui.screen()));
        clickButton(context, "Food and ore  •  Check item details  •  Off");
        checkCookingState(context, world, guard, new CookingControls("ALLOW", "ITEM", false, true), "ALLOW", "ANY");
        clickButton(context, "Food and ore  •  Check item details  •  On");
        checkCookingState(context, world, guard, CookingControls.defaults(), "ALLOW", "ANY");
        clickButton(context, "Food and ore  •  Require  •  Any group");
        checkCookingState(context, world, guard, CookingControls.defaults(), "ALLOW", "ALL");
        clickButton(context, "Food and ore  •  Require  •  All groups");
        clickButton(context, "Food and ore  •  Choose item groups");
        context.runOnClient(client -> checkControls(client.gui.screen()));
        clickButton(context, "Back");
        clickButton(context, "Back to bag");
        checkCookingState(context, world, guard, CookingControls.defaults(), "ALLOW", "ANY");
    }

    private static CookingGuard cookingGuard(BagInventory bag, net.minecraft.world.entity.player.Player player) {
        var upgrade = upgrade(bag, 1);
        CompoundTag settings = bag.settings(upgrade);
        for (String key : List.of("input_filter_mode", "input_filter_match", "input_match_damage", "input_match_components", "input_tag_match", "fuel_filter_mode"))
            settings.remove(key);
        return new CookingGuard(bag.identity(), InventorySnapshot.capture(bag), InventorySnapshot.capture(bag.upgradeInventory(upgrade)),
                upgrade.stack().getOrDefault(BagComponents.FILTERS, InventorySnapshot.EMPTY),
                withoutSlot(InventorySnapshot.capture(player.getInventory()), 7), player.containerMenu.getCarried().copy(), settings);
    }

    private static boolean cookingStateMatches(BagInventory bag, CookingControls controls, String fuelMode, String tagMatch) {
        var settings = bag.settings(upgrade(bag, 1));
        return controls.matches(settings) && settings.getStringOr("fuel_filter_mode", "ALLOW").equals(fuelMode)
                && settings.getStringOr("input_tag_match", "ANY").equals(tagMatch) && !settings.getBooleanOr("enabled", true);
    }

    private static void checkCookingState(ClientGameTestContext context, TestSingleplayerContext world, CookingGuard guard,
                                          CookingControls controls, String fuelMode, String tagMatch) {
        world.getServer().waitFor(server -> cookingStateMatches(BagInventory.of(player(world).getInventory().getItem(7)), controls, fuelMode, tagMatch));
        world.getServer().runOnServer(server -> checkCookingGuard(guard,
                cookingGuard(BagInventory.of(player(world).getInventory().getItem(7)), player(world)), "server"));
        world.getConnection().waitForClientboundPackets();
        context.waitFor(client -> client.player.containerMenu instanceof BackpackMenu menu
                && cookingStateMatches(menu.bag(), controls, fuelMode, tagMatch));
        context.runOnClient(client -> checkCookingGuard(guard,
                cookingGuard(((BackpackMenu) client.player.containerMenu).bag(), client.player), "client"));
    }

    private static void checkCookingGuard(CookingGuard expected, CookingGuard actual, String side) {
        check(expected.identity().equals(actual.identity()) && expected.storage().equals(actual.storage())
                        && expected.auxiliary().equals(actual.auxiliary()) && expected.filters().equals(actual.filters())
                        && expected.player().equals(actual.player()) && ItemStack.matches(expected.cursor(), actual.cursor())
                        && expected.otherSettings().equals(actual.otherSettings()),
                "Cooking control clicks change only their intended settings, preserving identity, every ghost/physical stack/cursor and unrelated state on " + side);
    }

    private static void checkCookingFilterGeometry(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            var menu = screen.getMenu();
            var upgrade = menu.selected().orElseThrow();
            var panel = screen.upgradePanelBounds().orElseThrow();
            var origin = (ContainerScreenAccess) (Object) screen;
            check(upgrade.kind() == UpgradeKind.AUTO_SMELTING && menu.bag().cookingInputFilters(upgrade) == 8
                            && menu.bag().cookingFuelFilters(upgrade) == 4 && menu.bag().filterSlots(upgrade) == 12,
                    "The default auto-smelting fixture exposes eight input and four distinct fuel filter addresses");
            var occupied = new ArrayList<ScreenRectangle>();
            for (int index = 0; index < 3; index++) {
                var slot = menu.getSlot(menu.auxiliaryStart() + index);
                var bounds = new ScreenRectangle(origin.fabricatedBackpacks$left() + slot.x,
                        origin.fabricatedBackpacks$top() + slot.y, 16, 16);
                check(slot.isActive() && bounds.equals(bounds.intersection(panel)),
                        "The input, fuel and result slots stay inside the active panel");
                for (var previous : occupied) check(bounds.intersection(previous) == null, "Real furnace slots must not overlap");
                occupied.add(bounds);
            }
            for (int index = 0; index < 12; index++) {
                var bounds = screen.ghostBounds(index).orElseThrow();
                check(bounds.width() == 16 && bounds.height() == 16 && bounds.equals(bounds.intersection(panel)),
                        "Each input and fuel example has a complete clickable item square");
                check(index < 8 ? bounds.bottom() <= occupied.getFirst().top() : bounds.top() >= occupied.getFirst().bottom(),
                        "Place food above the furnace and fuel below it");
                for (var previous : occupied) check(bounds.intersection(previous) == null,
                        "Cooking ghost hit targets must not overlap another ghost or a real slot: " + index);
                occupied.add(bounds);
            }
        });
    }

    private static void checkItemModels(ClientGameTestContext context) {
        context.runOnClient(client -> {
            Identifier fixture = Identifier.fromNamespaceAndPath("fabricated_backpacks_tests", "energy_cell");
            boolean foundFixture = false;
            for (var item : BuiltInRegistries.ITEM) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                if (!id.getNamespace().equals("fabricated_backpacks") && !id.equals(fixture)) continue;
                var model = item.getDefaultInstance().get(DataComponents.ITEM_MODEL);
                var baked = model == null ? null : client.getModelManager().getItemModel(model);
                check(baked != null && !(baked instanceof MissingItemModel),
                        "The loaded client resolves a real item model for " + id + " via " + model);
                if (id.equals(fixture)) {
                    foundFixture = true;
                    check(model.equals(fixture), "The energy fixture uses its test-only item definition");
                }
            }
            check(foundFixture, "The model audit includes the registered test energy cell, without hiding catalog entries");
        });
    }

    private static void checkHeading(ClientGameTestContext context, boolean requireClipping) {
        context.runOnClient(client -> {
            var screen = (BackpackScreen) client.gui.screen();
            ItemStack selected = screen.getMenu().selected().orElseThrow().stack();
            String full = selected.getHoverName().getString();
            String heading = selected.has(DataComponents.CUSTOM_NAME) ? full : "Jukebox";
            var label = screen.children().stream().filter(StringWidget.class::isInstance).map(StringWidget.class::cast)
                    .filter(widget -> widget.getMessage().getString().equals(heading)).findFirst().orElseThrow();
            int available = screen.upgradePanelBounds().orElseThrow().width() - 28;
            check(label.getWidth() == Math.min(client.font.width(label.getMessage()), available),
                    "The upgrade heading uses the configured panel width");
            String rendered = renderedText(label);
            boolean clipped = client.font.width(label.getMessage()) > available;
            if (requireClipping) check(clipped, "The long-name fixture exercises heading overflow");
            if (clipped) {
                check(rendered.endsWith("..."),
                        "An overflowing heading uses an explicit ellipsis");
                check(client.font.width(rendered) <= available, "The ellipsis stays within the measured heading width");
            } else check(rendered.equals(heading), "A default panel uses its short family name; custom headings remain complete when they fit");
            var title = screen.children().stream().filter(StringWidget.class::isInstance).map(StringWidget.class::cast)
                    .filter(widget -> widget.getMessage().getString().equals(screen.getTitle().getString())).findFirst().orElseThrow();
            check(renderedText(title).equals(screen.getTitle().getString()), "The short backpack title stays complete");
            var actualTooltip = ((com.kadamitas.fabricatedbackpacks.gametest.mixin.TestWidgetTooltipAccess) (Object) label)
                    .fabricatedBackpacksTests$tooltip().get();
            check(actualTooltip != null, "The heading exposes its full name in a tooltip");
            String tooltip = actualTooltip.toCharSequence(client).stream().map(ConfiguredClientAcceptance::plain)
                    .collect(java.util.stream.Collectors.joining());
            check(tooltip.replaceAll("\\s", "").equals(full.replaceAll("\\s", "")),
                    "The heading tooltip retains the full name, including its clipped suffix");
            checkHeadingRenderOutput(screen);
        });
    }

    private static String renderedText(StringWidget label) {
        var client = net.minecraft.client.Minecraft.getInstance();
        var state = new GuiRenderState();
        label.extractRenderState(new GuiGraphicsExtractor(client, state, -1, -1));
        var text = new ArrayList<GuiTextRenderState>();
        state.forEachText(text::add);
        check(text.size() == 1, "A heading submits exactly one native text run: " + label.getMessage().getString() + "; runs=" + text.size());
        checkNoTextShadow(text.getFirst(), label.getMessage().getString());
        return plain(nativeText(text.getFirst()));
    }

    private static void checkHeadingRenderOutput(BackpackScreen screen) {
        // Observe the actual screen extraction as well as its widgets: duplicate parent-label draws
        // would be invisible to a widget-only test. No text/render state is replaced or injected.
        var client = net.minecraft.client.Minecraft.getInstance();
        var state = new GuiRenderState();
        screen.extractRenderState(new GuiGraphicsExtractor(client, state, -1, -1));
        var text = new ArrayList<GuiTextRenderState>();
        state.forEachText(text::add);
        var labels = screen.children().stream().filter(StringWidget.class::isInstance).map(StringWidget.class::cast)
                .filter(label -> label.isVisible()).toList();
        check(!labels.isEmpty(), "The text regression observes visible native backpack headings");
        for (var label : labels) {
            String expected = renderedText(label);
            var area = new ScreenRectangle(label.getX() - 1, label.getY() - 1, label.getWidth() + 2, label.getHeight() + 2);
            var overlapping = text.stream().filter(run -> run.bounds() != null && run.bounds().intersection(area) != null).toList();
            check(overlapping.size() == 1 && plain(nativeText(overlapping.getFirst())).equals(expected),
                    "The full screen paints each heading once, without overlapping text: " + label.getMessage().getString()
                            + "; actual=" + overlapping.stream().map(run -> plain(nativeText(run)) + "@" + run.bounds()).toList());
            checkNoTextShadow(overlapping.getFirst(), label.getMessage().getString());
        }
        String inventory = "Your items";
        var inventoryRuns = text.stream().filter(run -> plain(nativeText(run)).equals(inventory)).toList();
        check(inventoryRuns.size() == 1, "The full screen paints the Inventory caption exactly once; runs=" + inventoryRuns.size());
        checkNoTextShadow(inventoryRuns.getFirst(), inventory);
        var captionOrigin = nativeTextOrigin(inventoryRuns.getFirst());
        var screenOrigin = (ContainerScreenAccess) (Object) screen;
        check(captionOrigin.x == screenOrigin.fabricatedBackpacks$left() + screen.getMenu().storageX()
                        && captionOrigin.y == screenOrigin.fabricatedBackpacks$top() + screen.getMenu().layout().inventoryTitleY() + 8,
                "The inventory caption is centered between the two item grids: " + captionOrigin);
    }

    static org.joml.Vector2f nativeTextOrigin(GuiTextRenderState state) {
        try {
            var x = GuiTextRenderState.class.getDeclaredField("x");
            var y = GuiTextRenderState.class.getDeclaredField("y");
            x.setAccessible(true);
            y.setAccessible(true);
            return state.pose.transformPosition(new org.joml.Vector2f(x.getInt(state), y.getInt(state)));
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot inspect the native submitted text origin", failure); }
    }

    static FormattedCharSequence nativeText(GuiTextRenderState state) {
        try {
            var field = GuiTextRenderState.class.getDeclaredField("text");
            field.setAccessible(true);
            return (FormattedCharSequence) field.get(state);
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot inspect the native submitted text", failure); }
    }

    static void checkNoTextShadow(GuiTextRenderState state, String label) {
        int[] glyphs = {0};
        state.ensurePrepared().visit(new Font.GlyphVisitor() {
            @Override public void acceptGlyph(TextRenderable.Styled glyph) {
                glyphs[0]++;
                checkShadowColor(glyph, label);
            }
            @Override public void acceptEffect(TextRenderable effect) { checkShadowColor(effect, label); }
        });
        check(glyphs[0] > 0, "The native heading contains real prepared glyphs: " + label);
    }

    private static void checkShadowColor(TextRenderable glyph, String label) {
        try {
            // Prepared glyph/effect records expose the final color used by hasShadow().
            // Inspect that output: a style override can legitimately disable a true dropShadow flag.
            var getter = glyph.getClass().getDeclaredMethod("shadowColor");
            getter.setAccessible(true);
            int shadow = ((Number) getter.invoke(glyph)).intValue();
            check(shadow == 0, "A dark heading must not emit offset shadow glyphs: " + label + "; shadow=0x" + Integer.toHexString(shadow));
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot inspect native prepared heading glyph " + glyph.getClass().getName(), failure); }
    }
    static String plain(FormattedCharSequence sequence) {
        StringBuilder text = new StringBuilder();
        sequence.accept((index, style, codePoint) -> { text.appendCodePoint(codePoint); return true; });
        return text.toString();
    }

    private static void mappedInput(ClientGameTestContext context, int keyboard, int mouse) {
        context.runOnClient(client -> {
            KeyMapping.get("key.fabricated_backpacks.open").setKey((keyboard >= 0 ? InputConstants.Type.KEYBOARD : InputConstants.Type.MOUSE)
                    .getOrCreate(keyboard >= 0 ? keyboard : mouse));
            KeyMapping.resetMapping();
        });
        context.getInput().pressKey(InputConstants.KEY_E);
        context.waitForScreen(InventoryScreen.class);
        hoverPlayerSlot(context, 4);
        if (keyboard >= 0) context.getInput().pressKey(keyboard); else context.getInput().pressMouse(mouse);
        context.waitTicks(4);
        check(context.computeOnClient(client -> client.gui.screen() instanceof InventoryScreen),
                "A rebound " + (keyboard >= 0 ? "keyboard" : "mouse") + " shortcut is ignored while a menu is open");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
        context.waitTicks(4);
        check(context.computeOnClient(client -> client.gui.screen() == null),
                "A menu-consumed " + (keyboard >= 0 ? "keyboard" : "mouse") + " shortcut is not queued after closing the menu");
        if (keyboard >= 0) context.getInput().pressKey(keyboard); else context.getInput().pressMouse(mouse);
        context.waitForScreen(BackpackScreen.class);
        check(context.computeOnClient(client -> client.gui.screen() instanceof BackpackScreen),
                "The rebound " + (keyboard >= 0 ? "keyboard" : "mouse") + " shortcut still opens a backpack during gameplay");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
    }
}
