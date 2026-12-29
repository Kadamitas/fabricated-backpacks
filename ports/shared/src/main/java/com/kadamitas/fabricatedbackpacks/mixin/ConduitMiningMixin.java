package com.kadamitas.fabricatedbackpacks.mixin;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMining;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
abstract class ConduitMiningMixin {
    @Shadow protected ServerPlayer player;

    // Both loaders finish their break checks before testing creative drops. Intercept
    // before the loader damages a tool, since complete() handles partial-lane mining.
    @Inject(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;isCreative()Z"), cancellable = true)
    private void fabricatedBackpacks$mineOneConduit(BlockPos position, CallbackInfoReturnable<Boolean> result) {
        ConduitMining.Result mined = ConduitMining.complete(player, position);
        if (mined != ConduitMining.Result.PASS) result.setReturnValue(mined == ConduitMining.Result.REMOVED);
    }
}
