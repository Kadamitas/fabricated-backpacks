package com.kadamitas.fabricatedbackpacks.platform.mixin;

import com.kadamitas.fabricatedbackpacks.gameplay.BackpackRuntime;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PickBlockMixin {
    @Shadow public ServerPlayer player;

    // This invocation is after vanilla's reach and loaded-chunk checks.
    @Inject(method = "handlePickItemFromBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;hasInfiniteMaterials()Z"))
    private void fabricatedBackpacks$pick(ServerboundPickItemFromBlockPacket packet, CallbackInfo callback) {
        BackpackRuntime.pickBlock(player, packet.pos(), player.level().getBlockState(packet.pos()));
    }
}
