package com.kadamitas.fabricatedbackpacks.client.mixin;

import com.kadamitas.fabricatedbackpacks.client.render.BackpackVisualState;
import com.kadamitas.fabricatedbackpacks.client.render.CarrierBackpackLayer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LivingEntityRenderer.class, remap = false)
abstract class CarrierRendererMixin<S extends LivingEntityRenderState, M extends EntityModel<? super S>>
        implements RenderLayerParent<S, M> {
    @Shadow protected abstract boolean addLayer(RenderLayer<S, M> layer);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fabricatedBackpacks$attach(EntityRendererProvider.Context context, M model, float shadow,
                                             CallbackInfo callback) {
        if ((Object) this instanceof MobRenderer<?, ?, ?>)
            addLayer(new CarrierBackpackLayer<>(this, context));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void fabricatedBackpacks$extract(LivingEntity entity, S state, float partialTick, CallbackInfo callback) {
        if (entity instanceof Mob mob) {
            var chest = mob.getItemBySlot(EquipmentSlot.CHEST);
            ((CarrierBackpackLayer.Equipped) state).fabricatedBackpacks$setCarrier(BackpackVisualState.from(chest));
        }
    }
}
