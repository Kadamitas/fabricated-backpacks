package com.kadamitas.fabricatedbackpacks.client.automation;

import com.google.common.base.Suppliers;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Supplier;

import static com.kadamitas.fabricatedbackpacks.client.automation.ConduitModels.snapshot;

/** Both loaders request these baked parts on the chunk builder, using the server's public conduit snapshot. */
@SuppressWarnings("deprecation")
final class ConduitBlockModel implements BlockStateModel {
    private final BlockStateModel fallback;
    private final Supplier<ConduitModels<BlockStateModelPart>> models = Suppliers.memoize(this::loadModels);

    ConduitBlockModel(BlockStateModel fallback) { this.fallback = fallback; }

    // The atlas is stitched after model baking, so fetch the textures only when the model is first used.
    private ConduitModels<BlockStateModelPart> loadModels() {
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        return new ConduitModels<>(name -> new Material.Baked(
                atlas.getSprite(BackpackRegistry.id("block/automation/" + name)), false), this::bake);
    }

    // NeoForge also uses a geometry key for state-dependent models.
    public Object createGeometryKey(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random) {
        return ConduitModels.key(view, pos);
    }

    @Override public Material.Baked particleMaterial() { return fallback.particleMaterial(); }
    @Override public int materialFlags() { return fallback.materialFlags(); }
    @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) { fallback.collectParts(random, output); }

    @Override public Material.Baked particleMaterial(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        return models.get().particle(snapshot(view, pos), fallback.particleMaterial(view, pos, state));
    }

    @Override public void collectParts(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                                       List<BlockStateModelPart> output) {
        var key = ConduitModels.key(view, pos);
        if (key.visual().installedMask() == 0) fallback.collectParts(view, pos, state, random, output);
        else output.add(models.get().mesh(key));
    }

    private BlockStateModelPart bake(ConduitFittings.Key key) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        models.get().emit(key, quads::addUnculledFace);
        return new SimpleModelWrapper(quads.build(), true, fallback.particleMaterial());
    }
}
