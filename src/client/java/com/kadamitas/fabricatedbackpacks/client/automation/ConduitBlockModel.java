package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

import static com.kadamitas.fabricatedbackpacks.client.automation.ConduitModels.snapshot;

/** Immutable public snapshots key chunk geometry; moving transfer indicators are separate. */
final class ConduitBlockModel extends WrapperBlockStateModel {
    private final ConduitModels<Mesh> models;

    ConduitBlockModel(BlockStateModel fallback, ModelBaker baker) {
        super(fallback);
        models = new ConduitModels<>(name -> baker.materials().get(new Material(BackpackRegistry.id("block/automation/" + name)),
                () -> "fabricated_backpacks:conduit_bundle/" + name), this::bake);
    }

    @Override public Object createGeometryKey(BlockAndTintGetter view, BlockPos position, BlockState state, RandomSource random) {
        return ConduitModels.key(view, position);
    }
    @Override public Material.Baked particleMaterial(BlockAndTintGetter view, BlockPos position, BlockState state) {
        return models.particle(snapshot(view, position), wrapped.particleMaterial());
    }
    @Override public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos position, BlockState state,
                                    RandomSource random, Predicate<Direction> cullTest) {
        var key = ConduitModels.key(view, position);
        if (key.visual().installedMask() == 0) {
            super.emitQuads(emitter, view, position, state, random, cullTest);
            return;
        }
        models.mesh(key).outputTo(emitter);
    }

    private Mesh bake(ConduitFittings.Key key) {
        var builder = Renderer.get().mutableMesh();
        var emitter = builder.emitter();
        models.emit(key, quad -> emitter.fromBakedQuad(quad).cullFace(null).ambientOcclusion(TriState.TRUE).emit());
        return builder.immutableCopy();
    }
}
