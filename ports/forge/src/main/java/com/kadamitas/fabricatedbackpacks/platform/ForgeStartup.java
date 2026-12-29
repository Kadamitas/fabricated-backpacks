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
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(FabricatedBackpacks.MOD_ID)
public final class ForgeStartup {
    public ForgeStartup(FMLJavaModLoadingContext context) {
        var modBus = context.getModBusGroup();
        FabricatedBackpacks.initialize();
        Attachments.registerPayloads();
        NativeNetworking.initialize();
        NativeTransfers.initialize();
        RegisterEvent.getBus(modBus).addListener(event -> {
            event.register(ForgeRegistries.Keys.FLUID_TYPES, BackpackRegistry.id("experience"), () -> StorageFactory.EXPERIENCE_TYPE);
            FabricatedBackpacks.register(event.getRegistryKey());
        });
        FMLCommonSetupEvent.getBus(modBus).addListener(event -> event.enqueueWork(FabricatedBackpacks::registerTransfers));

        RegisterCommandsEvent.BUS.addListener(event -> BackpackAdmin.register(event.getDispatcher(), event.getBuildContext()));
        ServerStartedEvent.BUS.addListener(event -> ToolRules.reload(event.getServer()));
        OnDatapackSyncEvent.BUS.addListener(event -> {
            if (event.getPlayer() == null) FabricatedBackpacks.reload(event.getPlayerList().getServer());
        });
        ServerStoppedEvent.BUS.addListener(event -> FabricatedBackpacks.stop(event.getServer()));
        TickEvent.ServerTickEvent.Pre.BUS.addListener(event -> BackpackIdentities.tick(event.server()));
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> BackpackRuntime.tick(event.server()));
        TickEvent.LevelTickEvent.Post.BUS.addListener(event -> {
            if (event.level() instanceof ServerLevel level) ConduitNetworks.tick(level);
        });
        LevelEvent.Load.BUS.addListener(event -> {
            if (event.getLevel() instanceof ServerLevel level) ConduitNetworks.levelLoaded(level);
        });
        LevelEvent.Unload.BUS.addListener(event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ConduitNetworks.levelUnloaded(level);
                WorldAccess.unload(level);
            }
        });
        ChunkEvent.Load.BUS.addListener(event -> NativeHooks.chunk(event.getLevel(), event.getChunk(), true));
        ChunkEvent.Unload.BUS.addListener(event -> NativeHooks.chunk(event.getLevel(), event.getChunk(), false));
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) FabricatedBackpacks.join(player);
        });
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) RecipeBrowserServer.disconnect(player);
        });
        PlayerEvent.PlayerRespawnEvent.BUS.addListener(event -> BackpackEquipment.synchronizeVisual(event.getEntity()));
        PlayerEvent.StartTracking.BUS.addListener(event -> NativeHooks.tracking(event.getTarget(), event.getEntity(), false));
        PlayerEvent.StopTracking.BUS.addListener(event -> NativeHooks.tracking(event.getTarget(), event.getEntity(), true));
        LivingDeathEvent.BUS.addListener(Priority.LOWEST, event -> {
            FabricatedBackpacks.died(event.getEntity(), event.getSource());
            return false;
        });
        LootTableLoadEvent.BUS.addListener(event -> {
            ChestLoot.pool(event.getName()).ifPresent(pool -> event.getTable().addPool(pool.name("fabricated_backpacks:chest").build()));
            return false;
        });
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(event -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START)
                BackpackRuntime.attackBlock(event.getEntity(), event.getHand(), event.getPos());
            return false;
        });
        AttackEntityEvent.BUS.addListener(event -> {
            BackpackRuntime.attackEntity(event.getEntity(), event.getTarget());
            return false;
        });
        PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(event -> {
            if (!BackpackMenus.useEntity(event.getEntity(), event.getHand(), event.getTarget())) return false;
            event.setCancellationResult(InteractionResult.SUCCESS);
            return true;
        });
    }
}
