package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder("fabricated_backpacks_tests")
@PrefixGameTestTemplate(false)
public final class NativeGameTests {
    @GameTest(template = "platform")
    public static void backpackStorage(GameTestHelper helper) { MachineGameTests.backpackStorage(helper); }

    @GameTest(template = "platform")
    public static void steamGeneration(GameTestHelper helper) { MachineGameTests.steamGeneration(helper); }

    @GameTest(template = "platform")
    public static void conduitRouting(GameTestHelper helper) { MachineGameTests.conduitRouting(helper); }

    @GameTest(template = "platform")
    public static void nativePorts(GameTestHelper helper) { MachineGameTests.nativePorts(helper); }

    private static IFluidHandler.FluidAction action(boolean simulate) {
        return simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE;
    }

    static MachineGameTests.Ports ports(SteamEngineBlockEntity engine) {
        var level = engine.getLevel();
        var pos = engine.getBlockPos();
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        return new MachineGameTests.Ports(
                (n, simulate) -> tank.fill(new FluidStack(Fluids.WATER, n), action(simulate)),
                (n, simulate) -> tank.drain(n, action(simulate)).getAmount(),
                (n, simulate) -> n - items.insertItem(SteamEngineBlockEntity.FUEL, new ItemStack(Items.COAL, n), simulate).getCount(),
                energy::extractEnergy);
    }

    static MachineGameTests.Ports backpack(ItemStack stack) {
        var tank = stack.getCapability(Capabilities.FluidHandler.ITEM);
        var items = stack.getCapability(Capabilities.ItemHandler.ITEM);
        var energy = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return new MachineGameTests.Ports(
                (n, simulate) -> tank.fill(new FluidStack(Fluids.WATER, n), action(simulate)),
                (n, simulate) -> tank.drain(n, action(simulate)).getAmount(),
                (n, simulate) -> n - ItemHandlerHelper.insertItem(items, new ItemStack(Items.COAL, n), simulate).getCount(),
                energy::receiveEnergy);
    }
}
