package com.kadamitas.fabricatedbackpacks.client.render;

import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/** Uses the same dyed geometry for the dedicated player slot and ordinary mob chest equipment. */
final class BackpackRenderLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    // Fabric passes one renderer context per reload. Forge and NeoForge pass the AddLayers event.
    private static final Map<Object, Map<BackpackTier, NativeBackpackModel>> BAKED = new WeakHashMap<>();
    private final Map<BackpackTier, NativeBackpackModel> models;
    private final BackpackDisplayState display = new BackpackDisplayState();

    BackpackRenderLayer(LivingEntityRenderer<T, M> renderer, Object reload) {
        super(renderer);
        synchronized (BAKED) {
            models = BAKED.computeIfAbsent(reload, key -> NativeBackpackModel.load(Minecraft.getInstance().getResourceManager()));
        }
    }

    @Override public void render(PoseStack poses, MultiBufferSource buffers, int light, T wearer,
                                 float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (wearer.isSpectator() || wearer.isInvisible()) return;
        var chest = wearer.getItemBySlot(EquipmentSlot.CHEST);
        var stack = wearer instanceof AbstractClientPlayer player ? BackpackEquipment.visual(player) : chest;
        if (stack.isEmpty()) return;
        BackpackVisualState backpack = BackpackVisualState.from(stack);
        if (!backpack.present()) return;
        NativeBackpackModel model = models.get(backpack.tier());
        poses.pushPose();
        try {
            position(poses, wearer);
            model.applyWearTransform(poses, wearer instanceof AbstractClientPlayer && !chest.isEmpty());
            int overlay = LivingEntityRenderer.getOverlayCoords(wearer, 0);
            for (var group : model.groups()) group.model().render(poses, buffers.getBuffer(RenderType.entityCutout(group.texture())),
                    light, overlay, group.color(backpack));
            display.extract(stack, Minecraft.getInstance().getItemRenderer(), wearer.level(), wearer, wearer.getId());
            display.renderWorn(poses, buffers, light, overlay);
        } finally { poses.popPose(); }
    }

    private void position(PoseStack poses, T wearer) {
        M parent = getParentModel();
        if (parent instanceof HumanoidModel<?> humanoid) {
            if (humanoid.young) {
                poses.scale(.5F, .5F, .5F);
                poses.translate(0, 1.5F, 0);
            }
            humanoid.body.translateAndRotate(poses);
        } else if (parent instanceof CreeperModel<?> creeper) {
            creeper.root().getChild("body").translateAndRotate(poses);
        } else if (parent instanceof IllagerModel<?> || parent instanceof VillagerModel<?>) {
            // The coat is two pixels deeper than the humanoid torso.
            poses.translate(0, 0, 1F / 16F);
        } else {
            // Small fliers and custom carriers have no common named torso. Fit the bounding box.
            float height = wearer.getBbHeight() / wearer.getScale();
            float width = wearer.getBbWidth() / wearer.getScale();
            float size = Mth.clamp(Math.min(width / .6F, height / 1.9F), .25F, 1.5F);
            poses.translate(0, 1.5F - height * .58F - size * .375F, width * .4F - size * .135F);
            poses.scale(size, size, size);
        }
    }
}
