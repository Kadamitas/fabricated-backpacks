package com.kadamitas.fabricatedbackpacks.platform.mixin;

import com.kadamitas.fabricatedbackpacks.world.WorldBackpacks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MobConversionMixin {
    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Z)Lnet/minecraft/world/entity/Mob;", at = @At("RETURN"))
    private void fabricatedBackpacks$converted(EntityType<?> type, boolean keep, CallbackInfoReturnable<Mob> result) {
        Mob previous = (Mob) (Object) this;
        Mob converted = result.getReturnValue();
        if (converted != null && !previous.level().isClientSide()) WorldBackpacks.converted(previous, converted, keep);
    }
}
