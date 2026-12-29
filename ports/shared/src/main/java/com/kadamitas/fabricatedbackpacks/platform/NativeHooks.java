package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import com.kadamitas.fabricatedbackpacks.platform.network.PlayerLookup;
import com.kadamitas.fabricatedbackpacks.upgrade.JukeboxRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;

final class NativeHooks {
    private NativeHooks() { }

    static void chunk(LevelAccessor level, ChunkAccess chunk, boolean loaded) {
        // No block lookups here. The FULL future can still be incomplete in this callback.
        if (level instanceof ServerLevel serverLevel) ConduitNetworks.chunkChanged(serverLevel, chunk.getPos(), loaded);
    }

    static void tracking(Entity target, Player watcher, boolean stopped) {
        if (!(watcher instanceof ServerPlayer player)) return;
        if (stopped) PlayerLookup.stopTracking(target, player);
        else PlayerLookup.startTracking(target, player);
        JukeboxRuntime.trackingChanged(target, player, stopped);
    }
}
