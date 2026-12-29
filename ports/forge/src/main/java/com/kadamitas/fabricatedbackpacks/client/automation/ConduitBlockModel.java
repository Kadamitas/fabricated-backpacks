package com.kadamitas.fabricatedbackpacks.client.automation;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

import java.util.List;

/** Forge 66 supplies the render region only while collecting the model data. */
final class ConduitBlockModel extends ConduitModelBase {
    private static final ModelProperty<ConduitFittings.Key> GEOMETRY = new ModelProperty<>();

    ConduitBlockModel(BlockStateModel fallback) { super(fallback); }

    @Override public ModelData getModelData(BlockAndTintGetter view, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(GEOMETRY, ConduitModels.key(view, pos)).build();
    }

    @Override public Material.Baked particleMaterial(ModelData data) {
        var key = data.get(GEOMETRY);
        var particle = fallback.particleMaterial(data);
        return key == null ? particle : models.get().particle(key.visual(), particle);
    }

    @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output, ModelData data) {
        var key = data.get(GEOMETRY);
        if (key == null || key.visual().installedMask() == 0) fallback.collectParts(random, output, data);
        else output.add(models.get().mesh(key));
    }
}
