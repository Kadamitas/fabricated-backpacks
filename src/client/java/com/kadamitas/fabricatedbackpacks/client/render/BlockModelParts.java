package com.kadamitas.fabricatedbackpacks.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;

/** Moving block parts use the same transform for the normal pass and the breaking overlay. */
public final class BlockModelParts {
    private BlockModelParts() {}

    public static Model<Unit> bake(MeshDefinition parts) {
        return new Model<>(LayerDefinition.create(parts, 64, 64).bakeRoot(), RenderTypes::entityCutout) {};
    }

    public static void submit(SubmitNodeCollector collector, PoseStack poses, BlockEntityRenderState state,
                              Model<Unit> model, Identifier texture, int color) {
        var renderType = RenderTypes.entityCutout(texture);
        collector.submitModel(model, Unit.INSTANCE, poses, renderType, state.lightCoords,
                OverlayTexture.NO_OVERLAY, color, null, 0);
        if (state.breakProgress != null) collector.submitCrumblingOverlay(model, Unit.INSTANCE, poses,
                renderType, state.lightCoords, OverlayTexture.NO_OVERLAY, color, state.breakProgress);
    }
}
