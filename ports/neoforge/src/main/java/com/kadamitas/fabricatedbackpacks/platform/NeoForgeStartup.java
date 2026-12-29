package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.FabricatedBackpacks;
import com.kadamitas.fabricatedbackpacks.admin.BackpackAdmin;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import com.kadamitas.fabricatedbackpacks.browser.RecipeBrowserServer;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackIdentities;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackRuntime;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.platform.network.NativeNetworking;
import com.kadamitas.fabricatedbackpacks.platform.transfer.NativeTransfers;
import com.kadamitas.fabricatedbackpacks.upgrade.ToolRules;
import com.kadamitas.fabricatedbackpacks.world.ChestLoot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(FabricatedBackpacks.MOD_ID)
public final class NeoForgeStartup {
    public static final FluidType EXPERIENCE_TYPE = new FluidType(FluidType.Properties.create().descriptionId("fluid.fabricated_backpacks.experience"));
    public NeoForgeStartup(IEventBus modBus) {
        FabricatedBackpacks.initialize();
        NativeTransfers.initialize();
        modBus.addListener((RegisterEvent event) -> event.register(NeoForgeRegistries.Keys.FLUID_TYPES, registry -> registry.register(BackpackRegistry.id("experience"), EXPERIENCE_TYPE)));
        modBus.addListener((RegisterEvent event) -> FabricatedBackpacks.register(event.getRegistryKey()));
        modBus.addListener(NativeNetworking::registerPayloads);
        modBus.addListener(NativeTransfers::registerCapabilities);
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(FabricatedBackpacks::registerTransfers));

        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent event) -> BackpackAdmin.register(event.getDispatcher(), event.getBuildContext()));
        bus.addListener((ServerStartedEvent event) -> ToolRules.reload(event.getServer()));
        bus.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) FabricatedBackpacks.reload(event.getPlayerList().getServer());
        });
        bus.addListener((ServerStoppedEvent event) -> FabricatedBackpacks.stop(event.getServer()));
        bus.addListener((ServerTickEvent.Pre event) -> BackpackIdentities.tick(event.getServer()));
        bus.addListener((ServerTickEvent.Post event) -> BackpackRuntime.tick(event.getServer()));
        bus.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) ConduitNetworks.tick(level);
        });
        bus.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level) ConduitNetworks.levelLoaded(level);
        });
        bus.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) ConduitNetworks.levelUnloaded(level);
        });
        bus.addListener((ChunkEvent.Load event) -> NativeHooks.chunk(event.getLevel(), event.getChunk(), true));
        bus.addListener((ChunkEvent.Unload event) -> NativeHooks.chunk(event.getLevel(), event.getChunk(), false));
        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) FabricatedBackpacks.join(player);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) RecipeBrowserServer.disconnect(player);
        });
        bus.addListener((PlayerEvent.PlayerRespawnEvent event) -> BackpackEquipment.synchronizeVisual(event.getEntity()));
        bus.addListener((PlayerEvent.StartTracking event) -> NativeHooks.tracking(event.getTarget(), event.getEntity(), false));
        bus.addListener((PlayerEvent.StopTracking event) -> NativeHooks.tracking(event.getTarget(), event.getEntity(), true));
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> FabricatedBackpacks.died(event.getEntity(), event.getSource()));
        bus.addListener((LootTableLoadEvent event) -> ChestLoot.pool(event.getName()).ifPresent(pool ->
                event.getTable().addPool(pool.name("fabricated_backpacks:chest").build())));
        bus.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START)
                BackpackRuntime.attackBlock(event.getEntity(), event.getHand(), event.getPos());
        });
        bus.addListener((AttackEntityEvent event) -> BackpackRuntime.attackEntity(event.getEntity(), event.getTarget()));
        bus.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (BackpackMenus.useEntity(event.getEntity(), event.getHand(), event.getTarget())) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        });
    }
}
