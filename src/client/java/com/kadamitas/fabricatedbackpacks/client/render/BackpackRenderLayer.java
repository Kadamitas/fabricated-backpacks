package com.kadamitas.fabricatedbackpacks.client.render;

import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Unit;
import com.mojang.math.Axis;

import java.util.Map;

/** Independent equipment layer; uses the already-animated torso and keeps armor. */
final class BackpackRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private final Map<BackpackTier, NativeBackpackModel> models;

    BackpackRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent,
                        Map<BackpackTier, NativeBackpackModel> models) {
        super(parent);
        this.models = Map.copyOf(models);
    }

    @Override
    public void submit(PoseStack poses, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float headYaw, float headPitch) {
        BackpackVisualState backpack = BackpackRendering.visual(state);
        if (!backpack.present() || state.isSpectator || state.isInvisible) return;
        NativeBackpackModel model = models.get(backpack.tier());
        if (model == null) return;
        poses.pushPose();
        try {
            getParentModel().body.translateAndRotate(poses);
            // Let the packed weight follow the player's stride. The decoration shares this transform.
            if (!state.isPassenger && !state.isFallFlying && !state.isVisuallySwimming && state.walkAnimationSpeed > .01F) {
                float stride = Math.min(1, state.walkAnimationSpeed) * (state.isCrouching ? .45F : 1F);
                float swing = (float) Math.sin(state.walkAnimationPos * .6662F);
                poses.translate(0, -.018F * stride * swing * swing, 0);
                poses.rotate(Axis.ZP.rotationDegrees(1.9F * stride * swing));
            }
            model.applyWearTransform(poses, !state.chestEquipment.isEmpty());
            int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
            for (NativeBackpackModel.MaterialGroup group : model.groups()) {
                collector.submitModel(group.model(), Unit.INSTANCE, poses, RenderTypes.entityCutout(group.texture()),
                        light, overlay, group.color(backpack), null, state.outlineColor);
            }
            BackpackDisplayState display = BackpackRendering.display(state);
            if (display != null) display.submitWorn(poses, collector, light, overlay, state.outlineColor);
        } finally {
            poses.popPose();
        }
    }
}
