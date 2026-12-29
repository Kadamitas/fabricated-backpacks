package com.kadamitas.fabricatedbackpacks.client.automation;

import com.google.common.base.Suppliers;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.function.Supplier;

/** Both loaders request these baked parts on the chunk builder, using the server's public conduit snapshot. */
@SuppressWarnings("deprecation")
abstract class ConduitModelBase implements BlockStateModel {
    final BlockStateModel fallback;
    final Supplier<ConduitModels<BlockStateModelPart>> models = Suppliers.memoize(this::loadModels);

    ConduitModelBase(BlockStateModel fallback) { this.fallback = fallback; }

    // The atlas is stitched after model baking, so fetch the textures only when the model is first used.
    private ConduitModels<BlockStateModelPart> loadModels() {
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        return new ConduitModels<>(name -> new Material.Baked(
                atlas.getSprite(BackpackRegistry.id("block/automation/" + name)), false), this::bake);
    }

    @Override public Material.Baked particleMaterial() { return fallback.particleMaterial(); }
    @Override public int materialFlags() { return fallback.materialFlags(); }
    @Override public void collectParts(RandomSource random, List<BlockStateModelPart> output) { fallback.collectParts(random, output); }

    private BlockStateModelPart bake(ConduitFittings.Key key) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        models.get().emit(key, quads::addUnculledFace);
        return new SimpleModelWrapper(quads.build(), true, fallback.particleMaterial());
    }
}
