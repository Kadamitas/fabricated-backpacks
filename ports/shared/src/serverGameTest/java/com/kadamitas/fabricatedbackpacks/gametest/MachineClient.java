package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterMode;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenus;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMode;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineMenus;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineSideScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.BagButton;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

import java.io.File;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Opt-in client fixture. Each run creates a new world in a separate test game directory. */
public final class MachineClient {
    private enum Stage {
        START, JOIN, GENERATE, STOP, PAUSE, SIDES, FACE, BUNDLE, MODE, BOTH,
        FILTER, POLICY, GHOST, PICK, WATER, BAG, OPEN, SETTINGS, DECORATE, PICK_ITEM, DISPLAY, HELP, RETURN, TAKE, TRANSFER, CHECK, SHOW, LINK, DONE
    }
    private static final Identifier WATER = Identifier.withDefaultNamespace("water");
    private static final boolean ENABLED = Boolean.getBoolean("fabricated.backpacks.clientSmoke");
    private static Stage stage = Stage.START;
    private static long deadline = System.nanoTime() + 180_000_000_000L;
    private static CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
    private static BlockPos enginePos;
    private static int frames;

    private MachineClient() {}

    public static void tick() {
        if (!ENABLED) return;
        var client = Minecraft.getInstance();
        var screen = client.gui.screen();
        if (System.nanoTime() > deadline) throw new AssertionError("Timed out in " + stage + " on " + screen);
        if (!pending.isDone()) return;
        pending.join();
        if (client.gui.overlay() != null || !client.isGameLoadFinished()) return;
        switch (stage) {
            case START -> {
                if (client.hasSingleplayerServer() || client.level != null) throw new AssertionError("Expected a fresh client");
                client.options.pauseOnLostFocus = false;
                client.options.renderDistance().set(5);
                client.options.simulationDistance().set(5);
                var name = "machine-test-" + UUID.randomUUID();
                next(Stage.JOIN);
                client.createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE,
                        LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, false, false), WorldPresets::createTestWorldDimensions, new TitleScreen());
            }
            case JOIN -> {
                if (client.player == null || screen != null || client.level == null || ++frames < 10) return;
                onServer(client, player -> {
                    var level = player.level();
                    enginePos = player.blockPosition().south(3).above();
                    level.setBlockAndUpdate(enginePos.below(), Blocks.SPRUCE_PLANKS.defaultBlockState());
                    level.setBlockAndUpdate(enginePos, AutomationRegistry.STEAM_ENGINE.defaultBlockState());
                    var engine = (SteamEngineBlockEntity) level.getBlockEntity(enginePos);
                    engine.setItem(SteamEngineBlockEntity.FUEL, new ItemStack(Items.COAL, 2));
                    engine.setItem(SteamEngineBlockEntity.WATER_INPUT, new ItemStack(Items.WATER_BUCKET));
                    if (!SteamEngineMenus.open(player, engine)) throw new AssertionError("Engine did not open");
                }, Stage.GENERATE);
            }
            case GENERATE -> {
                if (!(screen instanceof SteamEngineScreen engine)) return;
                var menu = engine.getMenu();
                if (!menu.active() || menu.energy() < 1 || menu.waterDroplets() < 1 || ++frames < 10) return;
                capture(client, "steam", Stage.STOP);
            }
            case STOP -> click(screen, "Engine: On", "Pause", Stage.PAUSE);
            case PAUSE -> {
                if (!(screen instanceof SteamEngineScreen engine) || engine.getMenu().enabled()) return;
                onServer(client, player -> {
                    var machine = (SteamEngineBlockEntity) player.level().getBlockEntity(enginePos);
                    if (machine.enabled() || !SteamEngineMenus.openSides(player, machine, Direction.WEST))
                        throw new AssertionError("Engine did not pause or open its side settings");
                }, Stage.SIDES);
            }
            case SIDES -> {
                if (!(screen instanceof SteamEngineSideScreen sides) || sides.getMenu().selectedFace() != Direction.WEST) return;
                click(screen, "Face: Up", Stage.FACE);
            }
            case FACE -> {
                if (!(screen instanceof SteamEngineSideScreen sides) || sides.getMenu().selectedFace() != Direction.UP
                        || ++frames < 6) return;
                capture(client, "engine-sides", Stage.BUNDLE);
            }
            case BUNDLE -> onServer(client, player -> {
                var pos = enginePos.east();
                player.level().setBlockAndUpdate(pos, AutomationRegistry.CONDUIT_BUNDLE.defaultBlockState());
                var bundle = (ConduitBundleBlockEntity) player.level().getBlockEntity(pos);
                for (var kind : ConduitKind.values()) bundle.install(kind);
                ConduitMenus.open(player, bundle, Direction.EAST);
            }, Stage.MODE);
            case MODE -> {
                if (!(screen instanceof ConduitScreen conduit)) return;
                var menu = conduit.getMenu();
                if (!menu.installed(ConduitKind.ITEM) || !menu.installed(ConduitKind.FLUID)
                        || !menu.installed(ConduitKind.ENERGY) || menu.selectedFace() != Direction.EAST) return;
                click(screen, "Item Conduit: East: Insert", "Put in", Stage.BOTH);
            }
            case BOTH -> {
                if (screen instanceof ConduitScreen conduit
                        && conduit.getMenu().mode(ConduitKind.ITEM, Direction.EAST) == ConduitMode.BOTH)
                    next(Stage.FILTER);
            }
            case FILTER -> click(screen, "Fluid Conduit: East: Filters", "Filter", Stage.POLICY);
            case POLICY -> click(screen, "Fluid Conduit: East: Filter Off", "Off", Stage.GHOST);
            case GHOST -> {
                if (screen instanceof ConduitScreen conduit
                        && conduit.getMenu().filter(ConduitKind.FLUID).mode() == ConduitFilterMode.ALLOW)
                    click(screen, "Fluid Conduit: East: Filter 1: Empty", Stage.PICK);
            }
            case PICK -> click(screen, "Water", Stage.WATER);
            case WATER -> {
                if (!(screen instanceof ConduitScreen conduit)
                        || conduit.getMenu().filter(ConduitKind.FLUID).entry(0).filter(WATER::equals).isEmpty()
                        || ++frames < 10) return;
                capture(client, "conduit", Stage.BAG);
            }
            case BAG -> onServer(client, player -> {
                var bundle = (ConduitBundleBlockEntity) player.level().getBlockEntity(enginePos.east());
                var filter = bundle.filter(ConduitKind.FLUID, Direction.EAST);
                if (filter.mode() != ConduitFilterMode.ALLOW || !filter.matches(WATER)
                        || filter.matches(Identifier.withDefaultNamespace("lava")))
                    throw new AssertionError("The east liquid filter should pass water and stop lava");
                var bag = new ItemStack(BackpackRegistry.item(BackpackTier.DIAMOND));
                BagInventory.of(bag).setItem(0, new ItemStack(Items.EMERALD, 17));
                player.getInventory().setItem(1, bag);
                player.getInventory().setItem(9, new ItemStack(Items.EMERALD, 3));
                BackpackMenus.openInventory(player, 1);
            }, Stage.OPEN);
            case OPEN -> {
                if (!(screen instanceof BackpackScreen bag)) return;
                var item = bag.getMenu().bag().getItem(0);
                if (!item.is(Items.EMERALD) || item.getCount() != 17 || ++frames < 10) return;
                capture(client, "backpack", Stage.SETTINGS);
            }
            case SETTINGS -> click(screen, "Settings", Stage.DECORATE);
            case DECORATE -> click(screen, "Decorate my bag", Stage.PICK_ITEM);
            case PICK_ITEM -> click(screen, "Show Emerald from spot 1", Stage.DISPLAY);
            case DISPLAY -> {
                var menu = (BackpackMenu) client.player.containerMenu;
                if (menu.bag().settings().getIntOr("display_slot", -1) == 0)
                    click(screen, "Back to bag", Stage.HELP);
            }
            case HELP -> click(screen, "Help", Stage.RETURN);
            case RETURN -> click(screen, "Back to bag", Stage.TAKE);
            case TAKE -> click(screen, "Take out", Stage.TRANSFER);
            case TRANSFER -> click(screen, "Only matching items", Stage.CHECK);
            case CHECK -> {
                if (!(screen instanceof BackpackScreen bag) || !bag.getMenu().bag().isEmpty()
                        || client.player.getInventory().getItem(9).getCount() != 20) return;
                onServer(client, player -> {
                    var items = player.getInventory().getItem(9);
                    var stored = BagInventory.of(player.getInventory().getItem(1));
                    if (stored.settings().getIntOr("display_slot", -1) != 0)
                        throw new AssertionError("The front pocket should still follow spot 1");
                    if (!items.is(Items.EMERALD) || items.getCount() != 20 || !stored.isEmpty()
                            || !player.containerMenu.getCarried().isEmpty())
                        throw new AssertionError("Taking 17 emeralds must turn 3 into 20 and empty the original bag");
                }, Stage.SHOW);
            }
            case SHOW -> {
                client.player.closeContainer();
                if (!client.gui.hud.isHidden()) client.gui.hud.toggle();
                client.options.fov().set(51);
                var aim = Vec3.atCenterOf(enginePos.east()).subtract(client.player.getEyePosition());
                client.player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
                client.player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z))));
                onServer(client, player -> {
                    var level = player.level();
                    var link = enginePos.east();
                    var pos = link.east();
                    level.setBlockAndUpdate(link.below(), Blocks.SPRUCE_PLANKS.defaultBlockState());
                    level.setBlockAndUpdate(pos.below(), Blocks.SPRUCE_PLANKS.defaultBlockState());
                    level.setBlockAndUpdate(pos, BackpackRegistry.block(BackpackTier.GOLD).defaultBlockState());
                    var bag = BagInventory.of(new ItemStack(BackpackRegistry.item(BackpackTier.GOLD)));
                    bag.upgrades().setItem(0, new ItemStack(BackpackRegistry.item(UpgradeKind.TANK)));
                    bag.upgrades().setItem(1, new ItemStack(BackpackRegistry.item(UpgradeKind.BATTERY)));
                    bag.updateSettings(bag.installedUpgrades().getLast(), tag -> tag.putBoolean("external_output", false));
                    bag.setItem(0, new ItemStack(Items.COAL, 64));
                    ((BackpackBlockEntity) level.getBlockEntity(pos)).setStack(bag.stack());
                    var bundle = (ConduitBundleBlockEntity) level.getBlockEntity(link);
                    bundle.setMode(ConduitKind.ENERGY, Direction.WEST, ConduitMode.EXTRACT);
                    bundle.setMode(ConduitKind.ENERGY, Direction.EAST, ConduitMode.INSERT);
                    bundle.refreshVisual();
                    ((SteamEngineBlockEntity) level.getBlockEntity(enginePos)).setEnabled(true);
                }, Stage.LINK);
            }
            case LINK -> {
                if (screen != null || !(client.level.getBlockEntity(enginePos.east()) instanceof ConduitBundleBlockEntity link)
                        || Integer.bitCount(link.visualState().endpointBits()) != 6
                        || !link.pulse().active(client.level.getGameTime())
                        || !link.pulse().moving(ConduitKind.ENERGY, Direction.WEST, false)
                        || !link.pulse().moving(ConduitKind.ENERGY, Direction.EAST, true)
                        || ++frames < 22) return;
                capture(client, "connection", Stage.DONE);
            }
            case DONE -> {
                if (client.gui.hud.isHidden()) client.gui.hud.toggle();
                System.out.println("FABRICATED_BACKPACKS_MACHINE_CLIENT_PASS");
                client.stop();
            }
        }
    }

    private static void click(Screen screen, String label, Stage target) {
        click(screen, label, label, target);
    }

    private static void click(Screen screen, String label, String caption, Stage target) {
        if (screen == null || ++frames < 4) return;
        var button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> b.active && b.isVisible() && label.equals(b.getMessage().getString()))
                .findFirst().orElse(null);
        // Registry pickers index entries over multiple ticks.
        if (button == null && frames < 120) return;
        if (button == null) throw new AssertionError("Missing " + label + " on " + screen);
        if (button instanceof BagButton bag && !caption.equals(bag.caption().getString()))
            throw new AssertionError("Expected " + caption + " on " + label + ", saw " + bag.caption().getString());
        var event = new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!screen.mouseClicked(event, false)) throw new AssertionError("Click missed " + label);
        screen.mouseReleased(event);
        next(target);
    }

    private static void next(Stage target) {
        stage = target;
        frames = 0;
        deadline = System.nanoTime() + 120_000_000_000L;
        System.out.println("Backpack client check " + target);
    }

    private static void onServer(Minecraft client, Consumer<ServerPlayer> work, Stage target) {
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        pending = CompletableFuture.runAsync(() -> work.accept(server.getPlayerList().getPlayer(id)), server);
        next(target);
    }

    private static void capture(Minecraft client, String name, Stage target) {
        var file = name + ".png";
        var saved = new CompletableFuture<Void>();
        pending = saved;
        Screenshot.grab(client.gameDirectory, file, client.gameRenderer.mainRenderTarget(), 1, message -> {
            File image = new File(new File(client.gameDirectory, "screenshots"), file);
            if (image.length() == 0) saved.completeExceptionally(new AssertionError(message.getString()));
            else saved.complete(null);
        });
        next(target);
    }
}
