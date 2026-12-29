package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiFunction;

/** A loader exports only local providers. The reverse bridge is used solely for other blocks. */
public final class BlockLookup<A> {
    @FunctionalInterface
    public interface Provider<A> {
        A find(Level level, BlockPos pos, BlockState state, BlockEntity entity, Direction side);
    }

    private final Map<BlockEntityType<?>, BiFunction<BlockEntity, Direction, A>> local = new IdentityHashMap<>();
    private final Provider<A> vanilla;
    private Provider<A> fallback;

    public BlockLookup() { this(null); }
    BlockLookup(Provider<A> vanilla) { this.vanilla = vanilla; }

    public <B extends BlockEntity> void registerForBlockEntity(BiFunction<B, Direction, A> factory, BlockEntityType<B> type) {
        local.put(type, (entity, side) -> factory.apply(cast(entity), side));
    }

    @SuppressWarnings("unchecked") // The exact entity type is the dispatch key.
    private static <B extends BlockEntity> B cast(BlockEntity entity) { return (B) entity; }

    public void setFallback(Provider<A> provider) { fallback = provider; }

    public A local(BlockEntity entity, Direction side) {
        if (entity == null || entity.isRemoved()) return null;
        var factory = local.get(entity.getType());
        return factory == null ? null : factory.apply(entity, side);
    }

    public A find(Level level, BlockPos pos, Direction side) {
        if (level instanceof ServerLevel server) {
            var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? null : find(level, pos, chunk.getBlockState(pos), chunk.getBlockEntities().get(pos), side);
        }
        if (!level.isLoaded(pos)) return null;
        return find(level, pos, level.getBlockState(pos), level.getBlockEntity(pos), side);
    }

    public A find(Level level, BlockPos pos, BlockState state, BlockEntity entity, Direction side) {
        if (entity == null ? state.hasBlockEntity() : entity.isRemoved()) return null;
        if (entity != null && local.containsKey(entity.getType())) return local(entity, side);
        A nativePort = fallback == null ? null : fallback.find(level, pos, state, entity, side);
        return nativePort != null || vanilla == null ? nativePort : vanilla.find(level, pos, state, entity, side);
    }
}
