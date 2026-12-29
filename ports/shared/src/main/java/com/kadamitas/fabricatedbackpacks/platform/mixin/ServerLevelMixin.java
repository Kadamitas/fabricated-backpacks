package com.kadamitas.fabricatedbackpacks.platform.mixin;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
abstract class ServerLevelMixin {
    @Inject(method = "setBlockEntity", at = @At("TAIL"))
    private void fabricatedBackpacks$added(BlockEntity entity, CallbackInfo callback) {
        if (entity.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            ConduitNetworks.blockEntityLoaded(entity, level);
        }
    }
}
