package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder("fabricated_backpacks")
public final class NativeGameTests {
    @GameTest(template = "fabricated_backpacks_tests:platform")
    public static void backpackTiers(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        for (var tier : BackpackTier.values()) {
            var stack = new ItemStack(BackpackRegistry.item(tier));
            if (BackpackRegistry.tier(stack).orElseThrow() != tier)
                throw new AssertionError("Mismatched item " + tier);
            test.setBlock(pos, BackpackRegistry.block(tier));
            if (!(test.getLevel().getBlockEntity(test.absolutePos(pos)) instanceof BackpackBlockEntity))
                throw new AssertionError("Missing backpack entity " + tier);
        }
        test.succeed();
    }

    @GameTest(template = "fabricated_backpacks_tests:platform")
    public static void backpackStorage(GameTestHelper test) { MachineGameTests.backpackStorage(test); }

    @GameTest(template = "fabricated_backpacks_tests:platform")
    public static void steamGeneration(GameTestHelper test) { MachineGameTests.steamGeneration(test); }

    @GameTest(template = "fabricated_backpacks_tests:platform")
    public static void conduitRouting(GameTestHelper test) { MachineGameTests.conduitRouting(test); }

    @GameTest(template = "fabricated_backpacks_tests:platform")
    public static void nativePorts(GameTestHelper test) { MachineGameTests.nativePorts(test); }

    static MachineGameTests.Ports ports(SteamEngineBlockEntity engine) {
        var tank = engine.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).resolve().orElseThrow();
        var items = engine.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).resolve().orElseThrow();
        var energy = engine.getCapability(ForgeCapabilities.ENERGY, Direction.UP).resolve().orElseThrow();
        return new MachineGameTests.Ports(
                (n, simulate) -> tank.fill(new FluidStack(Fluids.WATER, n), action(simulate)),
                (n, simulate) -> tank.drain(n, action(simulate)).getAmount(),
                (n, simulate) -> n - items.insertItem(SteamEngineBlockEntity.FUEL, new ItemStack(Items.COAL, n), simulate).getCount(),
                energy::extractEnergy);
    }

    static MachineGameTests.Ports backpack(ItemStack stack) {
        var tank = stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).resolve().orElseThrow();
        var items = stack.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow();
        var energy = stack.getCapability(ForgeCapabilities.ENERGY).resolve().orElseThrow();
        return new MachineGameTests.Ports(
                (n, simulate) -> tank.fill(new FluidStack(Fluids.WATER, n), action(simulate)),
                (n, simulate) -> tank.drain(n, action(simulate)).getAmount(),
                (n, simulate) -> n - items.insertItem(0, new ItemStack(Items.COAL, n), simulate).getCount(),
                energy::receiveEnergy);
    }

    private static FluidAction action(boolean simulate) {
        return simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE;
    }
}
