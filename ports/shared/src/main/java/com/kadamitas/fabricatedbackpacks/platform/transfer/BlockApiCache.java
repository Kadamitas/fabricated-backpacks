package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Retain the address only. A machine can replace its port without changing block state. */
public final class BlockApiCache<A, C> {
    private final BlockLookup<A> lookup;
    private final ServerLevel level;
    private final BlockPos position;

    private BlockApiCache(BlockLookup<A> lookup, ServerLevel level, BlockPos position) {
        this.lookup = lookup;
        this.level = level;
        this.position = position.immutable();
    }

    public static <A> BlockApiCache<A, Direction> create(BlockLookup<A> lookup, ServerLevel level, BlockPos pos) {
        return new BlockApiCache<>(lookup, level, pos);
    }

    public A find(BlockState state, C context) {
        var chunk = level.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4);
        if (chunk == null || chunk.getBlockState(position) != state) return null;
        return lookup.find(level, position, state, chunk.getBlockEntities().get(position), (Direction) context);
    }
}
