package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitVisualState;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitMesh;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import java.util.List;

final class ConduitBlockModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<ConduitVisualState> STATE = new ModelProperty<>();
    private final ConduitMesh mesh = new ConduitMesh();

    ConduitBlockModel(BakedModel fallback) { super(fallback); }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData incoming) {
        return level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity bundle
                ? incoming.derive().with(STATE, bundle.visualState()).build() : incoming;
    }

    @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                              ModelData data, RenderType layer) {
        var snapshot = data.get(STATE);
        if (snapshot == null || snapshot.installedMask() == 0) return super.getQuads(state, side, random, data, layer);
        return side == null ? mesh.quads(snapshot) : List.of();
    }
}
