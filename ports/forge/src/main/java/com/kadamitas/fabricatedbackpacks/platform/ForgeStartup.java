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
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.registries.RegisterEvent;
import com.kadamitas.fabricatedbackpacks.platform.attachment.Attachments;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(FabricatedBackpacks.MOD_ID)
public final class ForgeStartup {
    public ForgeStartup(FMLJavaModLoadingContext context) {
        var modBus = context.getModEventBus();
        FabricatedBackpacks.initialize();
        Attachments.registerPayloads();
        NativeNetworking.initialize();
        NativeTransfers.initialize();
        modBus.addListener((RegisterEvent event) -> {
            event.register(ForgeRegistries.Keys.FLUID_TYPES, BackpackRegistry.id("experience"), () -> StorageFactory.EXPERIENCE_TYPE);
            FabricatedBackpacks.register(event.getRegistryKey());
        });
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(FabricatedBackpacks::registerTransfers));

        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> BackpackAdmin.register(event.getDispatcher(), event.getBuildContext()));
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> ToolRules.reload(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) FabricatedBackpacks.reload(event.getPlayerList().getServer());
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> FabricatedBackpacks.stop(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Pre event) -> BackpackIdentities.tick(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> BackpackRuntime.tick(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent.Post event) -> {
            if (event.level instanceof ServerLevel level) ConduitNetworks.tick(level);
        });
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level) ConduitNetworks.levelLoaded(level);
        });
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ConduitNetworks.levelUnloaded(level);
                WorldAccess.unload(level);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> NativeHooks.chunk(event.getLevel(), event.getChunk(), true));
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> NativeHooks.chunk(event.getLevel(), event.getChunk(), false));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) FabricatedBackpacks.join(player);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) RecipeBrowserServer.disconnect(player);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> BackpackEquipment.synchronizeVisual(event.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> NativeHooks.tracking(event.getTarget(), event.getEntity(), false));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.StopTracking event) -> NativeHooks.tracking(event.getTarget(), event.getEntity(), true));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
            FabricatedBackpacks.died(event.getEntity(), event.getSource());
        });
        MinecraftForge.EVENT_BUS.addListener((LootTableLoadEvent event) -> {
            ChestLoot.pool(event.getName()).ifPresent(pool -> event.getTable().addPool(pool.name("fabricated_backpacks:chest").build()));
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START)
                BackpackRuntime.attackBlock(event.getEntity(), event.getHand(), event.getPos());
        });
        MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
            BackpackRuntime.attackEntity(event.getEntity(), event.getTarget());
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteractSpecific event) -> {
            if (!BackpackMenus.useEntity(event.getEntity(), event.getHand(), event.getTarget())) return;
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        });
    }
}
