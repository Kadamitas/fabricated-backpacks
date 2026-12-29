package com.kadamitas.fabricatedbackpacks.client.mixin;

import com.kadamitas.fabricatedbackpacks.client.render.BackpackVisualState;
import com.kadamitas.fabricatedbackpacks.client.render.CarrierBackpackLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = LivingEntityRenderState.class, remap = false)
abstract class CarrierRenderStateMixin implements CarrierBackpackLayer.Equipped {
    @Unique private BackpackVisualState fabricatedBackpacks$visual;

    @Override public BackpackVisualState fabricatedBackpacks$carrier() { return fabricatedBackpacks$visual; }
    @Override public void fabricatedBackpacks$setCarrier(BackpackVisualState visual) {
        fabricatedBackpacks$visual = visual;
    }
}
