package com.kadamitas.fabricatedbackpacks.client.mixin;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class ConduitMiningPredictionMixin {
    @Shadow @Final private Minecraft minecraft;

    // Both native loaders delegate block removal here. Keep the bundle until
    // the server returns the remaining lanes or confirms the final removal.
    @Inject(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer("
                    + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"),
            cancellable = true)
    private void fabricatedBackpacks$retainConduitUntilConfirmed(BlockPos position, CallbackInfoReturnable<Boolean> result) {
        if (minecraft.level != null && minecraft.level.getBlockState(position).getBlock() instanceof ConduitBundleBlock)
            result.setReturnValue(true);
    }
}
