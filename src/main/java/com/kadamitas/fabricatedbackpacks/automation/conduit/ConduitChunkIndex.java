package com.kadamitas.fabricatedbackpacks.automation.conduit;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Index only the chunks a pipe can inspect, including the two-block reach of redstone conductors. */
final class ConduitChunkIndex {
    static final int SIGNAL_RANGE = 2;
    private final Long2ObjectOpenHashMap<LongSet> nearby = new Long2ObjectOpenHashMap<>();
    private final LongSet unloading = new LongOpenHashSet();

    void track(BlockPos pos, boolean present) {
        long id = pos.asLong();
        int lastX = (pos.getX() + SIGNAL_RANGE) >> 4;
        int lastZ = (pos.getZ() + SIGNAL_RANGE) >> 4;
        for (int x = (pos.getX() - SIGNAL_RANGE) >> 4; x <= lastX; x++) {
            for (int z = (pos.getZ() - SIGNAL_RANGE) >> 4; z <= lastZ; z++) {
                long key = ChunkPos.pack(x, z);
                if (present) {
                    nearby.computeIfAbsent(key, ignored -> new LongOpenHashSet()).add(id);
                } else {
                    LongSet nodes = nearby.get(key);
                    if (nodes != null && nodes.remove(id) && nodes.isEmpty()) {
                        nearby.remove(key);
                        unloading.remove(key);
                    }
                }
            }
        }
    }

    boolean unloading(BlockPos position) { return unloading.contains(ChunkPos.pack(position)); }

    LongSet changed(ChunkPos chunk, boolean loaded) {
        long key = chunk.pack();
        LongSet nodes = nearby.get(key);
        if (nodes == null) return LongSets.EMPTY_SET;
        if (loaded) unloading.remove(key);
        else unloading.add(key);
        return nodes;
    }

    /** A diagonal neighbor affects the redstone guard but cannot change pipe connectivity. */
    static boolean touchesFace(BlockPos pos, ChunkPos chunk) {
        int x = pos.getX(), z = pos.getZ();
        int dx = Math.abs(x - Math.clamp(x, chunk.getMinBlockX(), chunk.getMaxBlockX()));
        int dz = Math.abs(z - Math.clamp(z, chunk.getMinBlockZ(), chunk.getMaxBlockZ()));
        return dx + dz <= 1;
    }
}
