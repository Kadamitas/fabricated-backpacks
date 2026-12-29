package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMode;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlock;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlock;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import static com.kadamitas.fabricatedbackpacks.gametest.AutomationClientAcceptance.aim;
import static com.kadamitas.fabricatedbackpacks.gametest.AutomationClientAcceptance.backpack;
import static com.kadamitas.fabricatedbackpacks.gametest.AutomationClientAcceptance.move;
import static com.kadamitas.fabricatedbackpacks.gametest.AutomationClientAcceptance.node;
import static com.kadamitas.fabricatedbackpacks.gametest.BackpackClientGameTests.hideCaptureHud;
import static com.kadamitas.fabricatedbackpacks.gametest.BackpackClientGameTests.player;

final class MachineGallery {
    private MachineGallery() {}

    /** Stage real connected blocks for close visual inspection without editing a player's world. */
    static void connections(ClientGameTestContext context, TestSingleplayerContext world, boolean film) {
        var engine = new BlockPos(0, 81, 0);
        var link = engine.east();
        var bag = link.east();
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("fill -4 80 -2 8 80 0 minecraft:spruce_planks");
        world.getServer().runCommand("fill -10 80 -3 14 87 -3 minecraft:deepslate_bricks");
        world.getServer().runCommand("fill -6 80 -2 10 80 -2 minecraft:polished_andesite");
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            player(world).getInventory().clearContent();
            for (int x : new int[]{-2, 4, 8}) {
                for (int y = 80; y < 86; y++)
                    level.setBlockAndUpdate(new BlockPos(x, y, -3), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 81, -2), Blocks.SPRUCE_PLANKS.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 82, -2), Blocks.LANTERN.defaultBlockState());
            }
            for (var base : List.of(engine, engine.east(5))) {
                level.setBlockAndUpdate(base, AutomationRegistry.STEAM_ENGINE.defaultBlockState()
                        .setValue(SteamEngineBlock.FACING, Direction.SOUTH));
                var machine = (SteamEngineBlockEntity) level.getBlockEntity(base);
                if (film && base.equals(engine)) machine.setEnabled(false);
                machine.setItem(SteamEngineBlockEntity.FUEL, new ItemStack(Items.COAL));
                machine.setItem(SteamEngineBlockEntity.WATER_INPUT, new ItemStack(Items.WATER_BUCKET));
                var placed = base.east(2);
                level.setBlockAndUpdate(placed, BackpackRegistry.block(BackpackTier.GOLD).defaultBlockState()
                        .setValue(BackpackBlock.FACING, Direction.SOUTH));
                var inventory = BackpackTestSupport.bag(BackpackTier.GOLD, UpgradeKind.TANK, UpgradeKind.BATTERY);
                if (placed.equals(bag)) {
                    inventory.dye(0x328a90, 0x704232);
                    inventory.setItem(1, new ItemStack(Items.DIAMOND));
                    inventory.updateSettings(tag -> tag.putInt("display_slot", 1));
                }
                inventory.updateSettings(BackpackTestSupport.upgrade(inventory, 1), tag -> tag.putBoolean("external_output", false));
                backpack(level, placed).setStack(inventory.stack());
                try (var tx = Transaction.openOuter()) {
                    ResourceRuntime.tankStorage(backpack(level, placed).inventory(), 0, false)
                            .insert(FluidVariant.of(Fluids.WATER), 324_000, tx);
                    tx.commit();
                }
            }
            for (var pos : List.of(link, engine.east(5).above(), engine.east(5).below(), bag.east(5).above(), bag.east(5).below())) {
                level.setBlockAndUpdate(pos, AutomationRegistry.CONDUIT_BUNDLE.defaultBlockState());
                var bundle = node(level, pos);
                for (var kind : ConduitKind.values()) {
                    bundle.install(kind);
                    boolean energy = kind == ConduitKind.ENERGY;
                    bundle.setMode(kind, Direction.WEST, energy ? ConduitMode.EXTRACT : ConduitMode.INSERT);
                    bundle.setMode(kind, Direction.EAST, energy ? ConduitMode.INSERT : ConduitMode.EXTRACT);
                }
                bundle.refreshVisual();
            }
        });
        context.getInput().resizeWindow(1280, 720);
        hideCaptureHud(context, true);
        context.runOnClient(client -> client.options.fov().set(49));
        context.waitFor(client -> client.level.getBlockEntity(link) instanceof ConduitBundleBlockEntity conduit
                && Integer.bitCount(conduit.visualState().endpointBits()) == 6);
        var center = Vec3.atCenterOf(link);
        move(context, world, new Vec3(1.5, 80, 2.85));
        aim(context, center);
        if (film) {
            film(context, world, engine, bag, center);
            return;
        }
        // Start the item transfer once the player can actually see the plate.
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag).setItem(0, new ItemStack(Items.COAL, 64)));
        context.waitFor(client -> {
            var pulse = ((ConduitBundleBlockEntity) client.level.getBlockEntity(link)).pulse();
            return pulse.active(client.level.getGameTime())
                    && pulse.moving(ConduitKind.ITEM, Direction.EAST, false)
                    && pulse.moving(ConduitKind.ITEM, Direction.WEST, true)
                    && pulse.moving(ConduitKind.ENERGY, Direction.EAST, true);
        });
        context.waitTicks(3);
        context.takeScreenshot("connection-workbench");
        context.waitTicks(5);
        context.takeScreenshot("connection-delivery");
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag).open());
        context.waitTicks(4);
        context.takeScreenshot("connection-unbuckle");
        context.waitTicks(7);
        context.takeScreenshot("connection-open");
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag).close());
        context.waitTicks(10);
        move(context, world, new Vec3(.57, 80, 1.94));
        aim(context, center.add(.38, 0, 0));
        context.takeScreenshot("connection-bag");
        move(context, world, new Vec3(2.38, 80, 1.92));
        aim(context, center.add(-.34, 0, 0));
        context.takeScreenshot("connection-engine");
        world.getServer().runCommand("fill -2 80 2 8 80 3 minecraft:barrier");
        move(context, world, new Vec3(1.92, 81, 2.52));
        aim(context, center);
        context.takeScreenshot("connection-overview");
        for (var face : List.of(Direction.NORTH, Direction.EAST, Direction.WEST)) {
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                level.setBlockAndUpdate(engine, level.getBlockState(engine).setValue(SteamEngineBlock.FACING, face));
                level.setBlockAndUpdate(bag, level.getBlockState(bag).setValue(BackpackBlock.FACING, face));
            });
            world.getConnection().waitForClientboundPackets();
            world.getConnection().waitForChunksRender();
            context.waitTicks(5);
            context.takeScreenshot("connection-" + face.getName());
        }
        world.getServer().runCommand("fill -2 80 2 8 80 3 air");
        move(context, world, new Vec3(6.5, 80, 3.75));
        aim(context, center.add(5, 0, 0));
        context.takeScreenshot("connection-vertical");
        world.getServer().runCommand("fill 4 80 1 9 80 3 minecraft:barrier");
        move(context, world, new Vec3(6.29, 81, 1.64));
        aim(context, Vec3.atCenterOf(bag.east(5)).add(0, .22, 0));
        context.takeScreenshot("connection-top");
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag.east(5)).open());
        context.waitTicks(12);
        context.takeScreenshot("connection-top-open");
        move(context, world, new Vec3(6.35, 81, 1.7));
        aim(context, Vec3.atCenterOf(engine.east(5)).add(0, .12, 0));
        context.takeScreenshot("connection-top-engine");
        world.getServer().runOnServer(server -> ((SteamEngineBlockEntity) server.overworld().getBlockEntity(engine.east(5))).setEnabled(false));
        context.waitFor(client -> ((SteamEngineBlockEntity) client.level.getBlockEntity(engine.east(5))).drive(1) == 0);
        context.takeScreenshot("connection-stopped");
        System.out.println("FABRICATED_BACKPACKS_CONNECTIONS_PASS");
        hideCaptureHud(context, false);
    }

    private static void film(ClientGameTestContext context, TestSingleplayerContext world,
                             BlockPos engine, BlockPos bag, Vec3 center) {
        var frames = new MinecraftFrames(context);
        frames.film(12);
        world.getServer().runOnServer(server -> {
            backpack(server.overworld(), bag).setItem(0, new ItemStack(Items.COAL, 64));
            ((SteamEngineBlockEntity) server.overworld().getBlockEntity(engine)).setEnabled(true);
        });
        frames.film(39);
        move(context, world, new Vec3(1.37, 80, 1.96));
        aim(context, center.add(-.86, .06, 0));
        frames.film(36);
        move(context, world, new Vec3(1.62, 80, 1.96));
        aim(context, center.add(.84, .06, 0));
        frames.film(7);
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag).open());
        frames.film(26);
        world.getServer().runOnServer(server -> backpack(server.overworld(), bag).close());
        frames.film(14);
        world.getServer().runCommand("fill -2 80 2 8 80 3 minecraft:barrier");
        move(context, world, new Vec3(1.91, 81, 2.58));
        aim(context, center);
        frames.film(38);
        world.getServer().runCommand("fill -2 80 2 8 80 3 air");
        move(context, world, new Vec3(1.5, 80, 2.85));
        aim(context, center);
        frames.film(20);
        world.getServer().runOnServer(server -> ((SteamEngineBlockEntity) server.overworld().getBlockEntity(engine)).setEnabled(false));
        frames.film(34);
        frames.finish();
        hideCaptureHud(context, false);
    }
}
