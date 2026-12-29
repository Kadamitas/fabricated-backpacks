package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = "fabricated_backpacks")
public final class NativeGameTests {
    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> MachineGameTests.register(registry::register));
    }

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
