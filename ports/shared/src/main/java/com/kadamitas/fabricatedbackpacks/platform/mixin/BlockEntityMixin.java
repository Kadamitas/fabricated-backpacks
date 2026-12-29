package com.kadamitas.fabricatedbackpacks.platform.mixin;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BlockEntityMixin {
    @Inject(method = {"setRemoved", "onChunkUnloaded"}, at = @At("HEAD"))
    private void fabricatedBackpacks$removed(CallbackInfo callback) {
        BlockEntity entity = (BlockEntity) (Object) this;
        if (entity.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            ConduitNetworks.blockEntityUnloaded(entity, level);
        }
    }
}
