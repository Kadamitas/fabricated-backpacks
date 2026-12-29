package com.kadamitas.fabricatedbackpacks.gametest;

import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.function.ToIntFunction;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = "fabricated_backpacks")
public final class NativeGameTests {
    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> MachineGameTests.register(registry::register));
    }

    static MachineGameTests.Ports ports(SteamEngineBlockEntity engine) {
        var level = engine.getLevel();
        var pos = engine.getBlockPos();
        var state = engine.getBlockState();
        var tank = Capabilities.Fluid.BLOCK.getCapability(level, pos, state, engine, Direction.UP);
        var items = Capabilities.Item.BLOCK.getCapability(level, pos, state, engine, Direction.UP);
        var energy = Capabilities.Energy.BLOCK.getCapability(level, pos, state, engine, Direction.UP);
        return new MachineGameTests.Ports(
                (n, simulate) -> move(simulate, tx -> tank.insert(FluidResource.of(Fluids.WATER), n, tx)),
                (n, simulate) -> move(simulate, tx -> tank.extract(FluidResource.of(Fluids.WATER), n, tx)),
                (n, simulate) -> move(simulate, tx -> items.insert(SteamEngineBlockEntity.FUEL, ItemResource.of(Items.COAL), n, tx)),
                (n, simulate) -> move(simulate, tx -> energy.extract(n, tx)));
    }

    static MachineGameTests.Ports backpack(ItemStack stack) {
        var access = ItemAccess.forStack(stack);
        var tank = Capabilities.Fluid.ITEM.getCapability(stack, access);
        var items = Capabilities.Item.ITEM.getCapability(stack, access);
        var energy = Capabilities.Energy.ITEM.getCapability(stack, access);
        return new MachineGameTests.Ports(
                (n, simulate) -> move(simulate, tx -> tank.insert(FluidResource.of(Fluids.WATER), n, tx)),
                (n, simulate) -> move(simulate, tx -> tank.extract(FluidResource.of(Fluids.WATER), n, tx)),
                (n, simulate) -> move(simulate, tx -> items.insert(ItemResource.of(Items.COAL), n, tx)),
                (n, simulate) -> move(simulate, tx -> energy.insert(n, tx)));
    }

    private static int move(boolean simulate, ToIntFunction<Transaction> action) {
        try (var tx = Transaction.openRoot()) {
            int result = action.applyAsInt(tx);
            if (!simulate) tx.commit();
            return result;
        }
    }
}
