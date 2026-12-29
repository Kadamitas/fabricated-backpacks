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

    // Keep the BE until the server confirms its new lanes or final removal. Deleting it predictively
    // can discard the authoritative lane packet before the normal block-change acknowledgement arrives.
    // All loaders look up the replacement fluid immediately before removing the block.
    @Inject(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"),
            cancellable = true)
    private void fabricatedBackpacks$retainConduitUntilConfirmed(BlockPos position, CallbackInfoReturnable<Boolean> result) {
        if (minecraft.level != null && minecraft.level.getBlockState(position).getBlock() instanceof ConduitBundleBlock)
            result.setReturnValue(true);
    }
}
