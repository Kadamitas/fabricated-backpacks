package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Native start/stop tracking events maintain the actual viewer set for moving backpack sounds. */
public final class PlayerLookup {
    private static final Map<Entity, Set<ServerPlayer>> TRACKING = new WeakHashMap<>();

    private PlayerLookup() {}

    public static void startTracking(Entity entity, ServerPlayer player) {
        TRACKING.computeIfAbsent(entity, ignored -> Collections.newSetFromMap(new WeakHashMap<>())).add(player);
    }

    public static void stopTracking(Entity entity, ServerPlayer player) {
        var viewers = TRACKING.get(entity);
        if (viewers != null && viewers.remove(player) && viewers.isEmpty()) TRACKING.remove(entity);
    }

    public static List<ServerPlayer> tracking(Entity entity) {
        var viewers = TRACKING.get(entity);
        return viewers == null ? List.of() : List.copyOf(viewers);
    }

    public static List<ServerPlayer> tracking(ServerLevel level, BlockPos position) {
        return level.getChunkSource().chunkMap.getPlayers(ChunkPos.containing(position), false);
    }
}
