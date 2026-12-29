package com.kadamitas.fabricatedbackpacks.client.render;

import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.EntityTypes;

import java.lang.ref.WeakReference;
import java.util.Map;

/** Mob equipment is synchronized by vanilla. Never unpack loot or retain live entities in render state. */
public final class CarrierBackpackLayer<S extends LivingEntityRenderState, M extends EntityModel<? super S>>
        extends RenderLayer<S, M> {
    public interface Equipped {
        BackpackVisualState fabricatedBackpacks$carrier();
        void fabricatedBackpacks$setCarrier(BackpackVisualState visual);
    }

    private static WeakReference<EntityRendererProvider.Context> lastContext = new WeakReference<>(null);
    private static Map<BackpackTier, NativeBackpackModel> baked;
    private final Map<BackpackTier, NativeBackpackModel> models;

    public CarrierBackpackLayer(RenderLayerParent<S, M> parent, EntityRendererProvider.Context context) {
        super(parent);
        models = forReload(context);
    }

    // All mob renderers from one reload share the same six meshes. Never retain the renderer context.
    private static synchronized Map<BackpackTier, NativeBackpackModel> forReload(EntityRendererProvider.Context context) {
        if (lastContext.get() != context) {
            baked = NativeBackpackModel.load(context.getResourceManager());
            lastContext = new WeakReference<>(context);
        }
        return baked;
    }

    @Override
    public void submit(PoseStack poses, SubmitNodeCollector collector, int light, S state, float yaw, float pitch) {
        var visual = ((Equipped) state).fabricatedBackpacks$carrier();
        if (visual == null || !visual.present() || state.isInvisible) return;
        var model = models.get(visual.tier());
        if (model == null) return;
        poses.pushPose();
        try {
            var parent = getParentModel();
            if (parent instanceof HumanoidModel<?> humanoid) {
                humanoid.body.translateAndRotate(poses);
                if (state.entityType == EntityTypes.ENDERMAN) poses.translate(0, 0, -.045F);
            } else {
                var root = parent.root();
                if (root.hasChild("root")) {
                    root = root.getChild("root");
                    root.translateAndRotate(poses);
                }
                if (!root.hasChild("body")) return;
                root.getChild("body").translateAndRotate(poses);
                if (state.entityType == EntityTypes.VEX) {
                    poses.scale(.45F, .45F, .45F);
                } else if (state.entityType != EntityTypes.CREEPER) {
                    // The villager coat and the illager tunic are two pixels deeper than a player.
                    poses.translate(0, 0, .075F);
                }
            }
            model.applyWearTransform(poses, false);
            model.submitWorn(poses, collector, light, state, visual);
        } finally {
            poses.popPose();
        }
    }
}
