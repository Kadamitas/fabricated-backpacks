package com.kadamitas.fabricatedbackpacks.client.automation;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** NeoForge provides the render region directly when querying model parts. */
final class ConduitBlockModel extends ConduitModelBase {
    ConduitBlockModel(BlockStateModel fallback) { super(fallback); }

    @Override public Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
        return ConduitModels.key(view, pos);
    }

    @Override public Material.Baked particleMaterial(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        return models.get().particle(ConduitModels.snapshot(view, pos), fallback.particleMaterial(view, pos, state));
    }

    @Override public void collectParts(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                                       List<BlockStateModelPart> output) {
        var key = ConduitModels.key(view, pos);
        if (key.visual().installedMask() == 0) fallback.collectParts(view, pos, state, random, output);
        else output.add(models.get().mesh(key));
    }
}
