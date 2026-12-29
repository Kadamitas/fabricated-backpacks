package com.kadamitas.fabricatedbackpacks.client.mixin;

import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = AvatarRenderState.class, remap = false)
abstract class AvatarRenderStateMixin implements BackpackRendering.Equipped {
    @Unique private BackpackRendering.Worn fabricatedBackpacks$pack = BackpackRendering.Worn.EMPTY;

    @Override public BackpackRendering.Worn fabricatedBackpacks$worn() { return fabricatedBackpacks$pack; }
    @Override public void fabricatedBackpacks$setWorn(BackpackRendering.Worn worn) { fabricatedBackpacks$pack = worn; }
}
