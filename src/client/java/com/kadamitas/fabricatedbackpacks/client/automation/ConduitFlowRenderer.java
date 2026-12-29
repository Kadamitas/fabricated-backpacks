package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitGeometry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitPulse;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitVisualState;
import com.kadamitas.fabricatedbackpacks.client.render.BlockModelParts;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Unit;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** A band of light follows each active endpoint arm. All solid geometry stays in the chunk mesh. */
public final class ConduitFlowRenderer implements BlockEntityRenderer<ConduitBundleBlockEntity, ConduitFlowRenderer.State> {
    private static final Identifier TEXTURE = BackpackRegistry.id("textures/entity/automation/flow.png");
    private static final Direction[] SIDES = Direction.values();
    private static final ConduitKind[] KINDS = ConduitKind.values();
    private final Quaternionf[] rotations = new Quaternionf[SIDES.length];
    private final Model<Unit> band;

    private ConduitFlowRenderer() {
        for (var side : SIDES) rotations[side.ordinal()] = side.getRotation();
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("band", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4, -4, -4, 8, 8, 8), PartPose.ZERO);
        band = BlockModelParts.bake(mesh);
    }

    public static BlockEntityRendererProvider<ConduitBundleBlockEntity, State> provider() {
        return context -> new ConduitFlowRenderer();
    }

    @Override public State createRenderState() { return new State(); }
    @Override public int getViewDistance() { return 32; }
    @Override public boolean shouldRender(ConduitBundleBlockEntity entity, Vec3 camera) {
        return entity.pulse() != ConduitPulse.NONE && entity.getLevel() != null
                && entity.pulse().active(entity.getLevel().getGameTime())
                && BlockEntityRenderer.super.shouldRender(entity, camera);
    }

    @Override public void extractRenderState(ConduitBundleBlockEntity entity, State state, float partialTick,
                                             Vec3 camera, ModelFeatureRenderer.CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, camera, breaking);
        state.visual = entity.visualState();
        state.pulse = entity.pulse();
        state.progress = (entity.getLevel().getGameTime() - state.pulse.start() + partialTick) / ConduitPulse.DURATION;
    }

    @Override public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        var visual = state.visual;
        for (var kind : KINDS) {
            if (!visual.has(kind)) continue;
            int from = 0, to = 0;
            for (var side : SIDES) {
                if (visual.extracting(kind, side) && state.pulse.moving(kind, side, false)) from |= 1 << side.ordinal();
                if (visual.inserting(kind, side) && state.pulse.moving(kind, side, true)) to |= 1 << side.ordinal();
            }
            if ((from | to) == 0) continue;
            // When both machines share this hub, travel through it in one continuous beat.
            float progress = state.progress;
            if (from != 0 && to != 0) {
                progress *= 2;
                if (progress < 1) to = 0;
                else { from = 0; progress -= 1; }
            }
            boolean outward = to != 0;
            float center = (float) ConduitGeometry.lane(visual.installedMask(), kind);
            boolean single = Integer.bitCount(visual.installedMask()) == 1;
            for (var side : SIDES) {
                if (((from | to) & 1 << side.ordinal()) == 0) continue;
                float edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 16 - center : center;
                float hub = single ? 1.75F : 1.25F;
                float distance = hub + (edge - hub - 1.25F) * (outward ? progress : 1 - progress);
                poses.pushPose();
                try {
                    poses.translate((center + side.getStepX() * distance) / 16, (center + side.getStepY() * distance) / 16,
                            (center + side.getStepZ() * distance) / 16);
                    poses.rotate(rotations[(outward ? side : side.getOpposite()).ordinal()]);
                    float width = (single ? 2.68F : 2.18F) / 8;
                    poses.scale(width, .16F, width);
                    collector.submitModel(band, Unit.INSTANCE, poses, RenderTypes.entityCutout(TEXTURE),
                            LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color(kind), null, 0);
                } finally { poses.popPose(); }
            }
        }
    }

    private static int color(ConduitKind kind) {
        return switch (kind) {
            case ITEM -> 0xff89ffbc;
            case FLUID -> 0xff62eaff;
            case ENERGY -> 0xffffd56a;
        };
    }

    static final class State extends BlockEntityRenderState {
        ConduitVisualState visual;
        ConduitPulse pulse;
        float progress;
    }
}
