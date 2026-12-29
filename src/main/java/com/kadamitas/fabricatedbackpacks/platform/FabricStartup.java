package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.FabricatedBackpacks;
import com.kadamitas.fabricatedbackpacks.admin.BackpackAdmin;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import com.kadamitas.fabricatedbackpacks.browser.RecipeBrowserServer;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackIdentities;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackRuntime;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.platform.attachment.Attachments;
import com.kadamitas.fabricatedbackpacks.upgrade.JukeboxRuntime;
import com.kadamitas.fabricatedbackpacks.upgrade.ToolRules;
import com.kadamitas.fabricatedbackpacks.world.ChestLoot;
import com.kadamitas.fabricatedbackpacks.world.WorldBackpacks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.InteractionResult;

public final class FabricStartup implements ModInitializer {
    @Override public void onInitialize() {
        FabricatedBackpacks.initialize();
        Attachments.initialize();
        FabricatedBackpacks.registerAll();
        FabricatedBackpacks.registerTransfers();

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> BackpackAdmin.register(dispatcher, context));
        ServerLifecycleEvents.SERVER_STARTED.register(ToolRules::reload);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) FabricatedBackpacks.reload(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(FabricatedBackpacks::stop);
        ServerTickEvents.START_SERVER_TICK.register(BackpackIdentities::tick);
        ServerTickEvents.END_SERVER_TICK.register(BackpackRuntime::tick);
        ServerTickEvents.END_LEVEL_TICK.register(ConduitNetworks::tick);
        ServerLevelEvents.LOAD.register((server, level) -> ConduitNetworks.levelLoaded(level));
        ServerLevelEvents.UNLOAD.register((server, level) -> ConduitNetworks.levelUnloaded(level));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> ConduitNetworks.chunkChanged(level, chunk.getPos(), true));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> ConduitNetworks.chunkChanged(level, chunk.getPos(), false));
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(ConduitNetworks::blockEntityLoaded);
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(ConduitNetworks::blockEntityUnloaded);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> FabricatedBackpacks.join(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((connection, server) -> RecipeBrowserServer.disconnect(connection.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> BackpackEquipment.synchronizeVisual(newPlayer));
        ServerLivingEntityEvents.AFTER_DEATH.register(FabricatedBackpacks::died);
        ServerLivingEntityEvents.MOB_CONVERSION.register(WorldBackpacks::converted);
        EntityTrackingEvents.STOP_TRACKING.register((entity, listener) -> JukeboxRuntime.trackingChanged(entity, listener, true));
        EntityTrackingEvents.START_TRACKING.register((entity, listener) -> JukeboxRuntime.trackingChanged(entity, listener, false));
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            if (source.isBuiltin()) ChestLoot.pool(key.identifier()).ifPresent(builder::withPool);
        });

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                BackpackMenus.useEntity(player, hand, entity) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> {
            BackpackRuntime.attackBlock(player, hand, pos);
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            BackpackRuntime.attackEntity(player, entity);
            return InteractionResult.PASS;
        });
        PlayerPickItemEvents.BLOCK.register((player, pos, state, data) -> {
            BackpackRuntime.pickBlock(player, pos, state);
            return null;
        });
    }
}
