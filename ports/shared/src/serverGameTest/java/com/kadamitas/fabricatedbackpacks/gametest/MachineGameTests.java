package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMode;
import com.kadamitas.fabricatedbackpacks.automation.engine.EngineSideMode;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.platform.transfer.FluidVariant;
import com.kadamitas.fabricatedbackpacks.platform.transfer.Transaction;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class MachineGameTests {
    private MachineGameTests() {}

    static void register(BiConsumer<Identifier, Consumer<GameTestHelper>> registry) {
        registry.accept(BackpackRegistry.id("backpack_storage"), MachineGameTests::backpackStorage);
        registry.accept(BackpackRegistry.id("steam_generation"), MachineGameTests::steamGeneration);
        registry.accept(BackpackRegistry.id("conduit_routing"), MachineGameTests::conduitRouting);
        registry.accept(BackpackRegistry.id("native_ports"), MachineGameTests::nativePorts);
    }

    private static void backpackStorage(GameTestHelper helper) {
        for (BackpackTier tier : BackpackTier.values()) {
            helper.assertValueEqual(BuiltInRegistries.ITEM.getValue(BackpackRegistry.id(tier.id())),
                    BackpackRegistry.item(tier), tier.id());
        }
        for (UpgradeKind kind : UpgradeKind.values()) {
            helper.assertValueEqual(BuiltInRegistries.ITEM.getValue(BackpackRegistry.id(kind.id())),
                    BackpackRegistry.item(kind), kind.id());
        }
        var stack = new ItemStack(BackpackRegistry.item(BackpackTier.LEATHER));
        var bag = BagInventory.of(stack);
        bag.setItem(0, new ItemStack(Items.DIAMOND, 5));
        var restored = BagInventory.of(stack.copy());
        helper.assertTrue(restored.getItem(0).is(Items.DIAMOND), "Backpack contents survive an item component copy");
        helper.assertValueEqual(restored.getItem(0).getCount(), 5, "Restored count");

        // Look up the actual loader's item handlers once and reuse them across stack updates.
        var carried = bag(UpgradeKind.TANK, UpgradeKind.BATTERY);
        var ports = NativeGameTests.backpack(carried.stack());
        for (boolean simulate : new boolean[]{true, false}) {
            helper.assertValueEqual(ports.fill.transfer(125, simulate), 125, "Water accepted by carried tank");
            helper.assertValueEqual(ports.fuel.transfer(3, simulate), 3, "Coal accepted by carried storage");
            helper.assertValueEqual(ports.power.transfer(70, simulate), 70, "Charge accepted by carried battery");
            var reopened = BagInventory.of(carried.stack().copy());
            helper.assertValueEqual(ResourceRuntime.tankStoredMb(reopened, 0), simulate ? 0L : 125L, "Committed liquid only");
            helper.assertValueEqual(reopened.countItem(Items.COAL), simulate ? 0 : 3, "Committed items only");
            helper.assertValueEqual(ResourceRuntime.batteryStored(reopened, 1), simulate ? 0L : 70L, "Committed power only");
        }
        helper.assertValueEqual(ports.drain.transfer(25, false), 25, "Retained liquid handler sees the current bag");

        var origin = new BlockPos(2, 1, 2);
        helper.setBlock(origin.east(), BackpackRegistry.block(BackpackTier.GOLD));
        var source = helper.getBlockEntity(origin.east(), BackpackBlockEntity.class);
        source.setStack(carried.stack().copy());
        var receiver = bag(UpgradeKind.TANK, UpgradeKind.ADVANCED_PUMP);
        for (var fluid : new FluidVariant[]{FluidVariant.of(Fluids.LAVA), FluidVariant.of(Fluids.WATER)}) {
            helper.assertTrue(ResourceRuntime.setFluidFilter(receiver, 1, 0, fluid), "Pick a liquid for the pump");
            receiver.updateSettings(receiver.upgradeAt(1), settings -> settings.putLong("next_work", 0));
            ResourceRuntime.tick(receiver, helper.getLevel(), helper.absolutePos(origin), null);
            long moved = fluid.getFluid() == Fluids.WATER ? 100 : 0;
            helper.assertValueEqual(ResourceRuntime.tankStoredMb(receiver, 0), moved, "Only matching liquids pass");
            helper.assertValueEqual(ResourceRuntime.tankStoredMb(source.inventory(), 0), 100L - moved, "Exactly 100 mB remain in the system");
        }
        helper.assertValueEqual(source.inventory().countItem(Items.COAL), 3, "The pump leaves the coal alone");
        helper.assertValueEqual(ResourceRuntime.batteryStored(source.inventory(), 1), 70L, "The pump leaves stored power alone");
        helper.succeed();
    }

    private static BagInventory bag(UpgradeKind... upgrades) {
        var bag = BagInventory.of(new ItemStack(BackpackRegistry.item(BackpackTier.GOLD)));
        for (int i = 0; i < upgrades.length; i++)
            bag.upgrades().setItem(i, new ItemStack(BackpackRegistry.item(upgrades[i])));
        return bag;
    }

    private static void steamGeneration(GameTestHelper helper) {
        var pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, AutomationRegistry.STEAM_ENGINE);
        var engine = helper.getBlockEntity(pos, SteamEngineBlockEntity.class);
        engine.setItem(SteamEngineBlockEntity.FUEL, new ItemStack(Items.COAL, 2));
        engine.setItem(SteamEngineBlockEntity.WATER_INPUT, new ItemStack(Items.WATER_BUCKET));
        helper.runAfterDelay(5, () -> {
            var state = engine.snapshot();
            var config = BackpackConfig.get().automation().engine();
            int work = state.burnDuration() - state.burnRemaining();
            helper.assertTrue(engine.active() && work > 0, "A water bucket and coal start the registered engine");
            helper.assertValueEqual(state.energy(), work * config.energyPerTick(), "Generated energy");
            helper.assertValueEqual(state.waterDroplets(), FluidAmount.dropletsForMb(1000L - work * config.waterMbPerTick()),
                    "Water left in the boiler");
            helper.assertValueEqual(engine.getItem(SteamEngineBlockEntity.FUEL).getCount(), 1, "Remaining coal");
            helper.assertTrue(engine.getItem(SteamEngineBlockEntity.WATER_REMAINDER).is(Items.BUCKET),
                    "The input bucket is returned");
            engine.setEnabled(false);
            var paused = engine.snapshot();
            helper.runAfterDelay(3, () -> {
                helper.assertValueEqual(engine.snapshot(), paused, "Pausing preserves fuel, water and energy");
                helper.succeed();
            });
        });
    }

    @FunctionalInterface interface Move {
        int transfer(int amount, boolean simulate);
    }
    record Ports(Move fill, Move drain, Move fuel, Move power) {}

    private static void nativePorts(GameTestHelper helper) {
        var pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, AutomationRegistry.STEAM_ENGINE);
        var engine = helper.getBlockEntity(pos, SteamEngineBlockEntity.class);
        var ports = NativeGameTests.ports(engine);
        try (var tx = Transaction.openOuter()) {
            helper.assertValueEqual(engine.fluidStorage(Direction.UP).insert(FluidVariant.of(Fluids.WATER), 1, tx),
                    1L, "One internal droplet");
            tx.commit();
        }
        helper.assertValueEqual(ports.fill.transfer(23, true), 23, "Native fill simulation");
        helper.assertValueEqual(engine.snapshot().waterDroplets(), 1L, "Simulation rolled back");
        helper.assertValueEqual(ports.fill.transfer(23, false), 23, "Native fill");
        helper.assertValueEqual(ports.drain.transfer(24, false), 23, "Only whole millibuckets leave the boiler");
        helper.assertValueEqual(engine.snapshot().waterDroplets(), 1L, "Partial millibucket survived");
        engine.setSideMode(ConduitKind.FLUID, Direction.UP, EngineSideMode.OUTPUT);
        engine.setSideMode(ConduitKind.ITEM, Direction.UP, EngineSideMode.DISABLED);
        helper.assertValueEqual(ports.fill.transfer(1, false), 0, "Output-only side rejects water");
        helper.assertValueEqual(ports.fuel.transfer(1, false), 0, "Disabled side rejects coal");
        engine.setSideMode(ConduitKind.FLUID, Direction.UP, EngineSideMode.INPUT);
        engine.setSideMode(ConduitKind.ITEM, Direction.UP, EngineSideMode.INPUT);
        helper.assertValueEqual(ports.fill.transfer(1000, false), 1000, "Boiler feed");
        helper.assertValueEqual(ports.fuel.transfer(2, true), 2, "Coal simulation");
        helper.assertTrue(engine.getItem(SteamEngineBlockEntity.FUEL).isEmpty(), "No simulated coal remains");
        helper.assertValueEqual(ports.fuel.transfer(2, false), 2, "Committed coal");
        helper.runAfterDelay(5, () -> {
            engine.setEnabled(false);
            long power = engine.snapshot().energy();
            helper.assertTrue(power > 0, "Native ports started the generator");
            helper.assertValueEqual(ports.power.transfer(1, true), 1, "Simulated energy extraction");
            helper.assertValueEqual(engine.snapshot().energy(), power, "Charge preserved by simulation");
            helper.assertValueEqual(ports.power.transfer(1, false), 1, "One unit extracted");
            helper.assertValueEqual(engine.snapshot().energy(), power - 1, "Exactly one unit debited");
            helper.setBlock(pos, Blocks.AIR);
            helper.setBlock(pos, AutomationRegistry.STEAM_ENGINE);
            helper.assertValueEqual(ports.fill.transfer(1, false), 0, "Stale tank rejects input");
            helper.assertValueEqual(ports.fuel.transfer(1, false), 0, "Stale slots reject input");
            helper.assertValueEqual(ports.power.transfer(1, false), 0, "Stale buffer rejects output");
            var replacement = helper.getBlockEntity(pos, SteamEngineBlockEntity.class);
            helper.assertValueEqual(NativeGameTests.ports(replacement).fill.transfer(1, false), 1, "Replacement accepts water");
            helper.assertValueEqual(replacement.snapshot().waterDroplets(), FluidAmount.dropletsForMb(1), "New tank owns the water");
            helper.succeed();
        });
    }

    private static void conduitRouting(GameTestHelper helper) {
        var pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos.west(), Blocks.BARREL);
        helper.setBlock(pos.east(), Blocks.BARREL);
        var source = helper.getBlockEntity(pos.west(), BarrelBlockEntity.class);
        var target = helper.getBlockEntity(pos.east(), BarrelBlockEntity.class);
        source.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        helper.setBlock(pos, AutomationRegistry.CONDUIT_BUNDLE);
        var bundle = helper.getBlockEntity(pos, ConduitBundleBlockEntity.class);
        for (var kind : ConduitKind.values()) helper.assertTrue(bundle.install(kind), "Install " + kind);
        bundle.setMode(ConduitKind.ITEM, Direction.WEST, ConduitMode.EXTRACT);
        helper.succeedWhen(() -> {
            helper.assertTrue(source.isEmpty(), "The west barrel was emptied through the conduit");
            helper.assertValueEqual(target.countItem(Items.IRON_INGOT), 5, "Items received in the east barrel");
        });
    }
}
