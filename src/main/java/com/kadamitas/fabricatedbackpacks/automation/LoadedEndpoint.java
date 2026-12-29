package com.kadamitas.fabricatedbackpacks.automation;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import team.reborn.energy.api.EnergyStorage;

/** Transfer lookups must never wait on a loading chunk or instantiate a pending block entity. */
public record LoadedEndpoint(ServerLevel level, BlockPos position, BlockState state, BlockEntity entity) {
    private static LevelChunk chunk(ServerLevel level, BlockPos position) {
        return level.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4);
    }

    public static LoadedEndpoint at(ServerLevel level, BlockPos position) {
        LevelChunk chunk = chunk(level, position);
        if (chunk == null) return null;
        BlockState state = chunk.getBlockState(position);
        BlockEntity entity = chunk.getBlockEntities().get(position);
        if (entity == null ? state.hasBlockEntity() : entity.isRemoved()) return null;
        return new LoadedEndpoint(level, position.immutable(), state, entity);
    }

    public static boolean attached(BlockEntity entity) {
        if (entity.isRemoved() || !(entity.getLevel() instanceof ServerLevel level)) return false;
        BlockPos pos = entity.getBlockPos();
        LevelChunk chunk = chunk(level, pos);
        return chunk != null && chunk.getBlockEntities().get(pos) == entity;
    }

    public boolean current() {
        LevelChunk chunk = chunk(level, position);
        return chunk != null && chunk.getBlockState(position) == state && chunk.getBlockEntities().get(position) == entity
                && (entity == null || !entity.isRemoved());
    }

    public Storage<ItemVariant> items(Direction face) {
        return ItemStorage.SIDED.find(level, position, state, entity, face);
    }

    public EnergyStorage energy(Direction face) {
        return EnergyStorage.SIDED.find(level, position, state, entity, face);
    }

    public Storage<FluidVariant> fluids(Direction face) {
        return FluidStorage.SIDED.find(level, position, state, entity, face);
    }
}
