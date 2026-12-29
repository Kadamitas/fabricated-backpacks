package com.kadamitas.fabricatedbackpacks.platform;

import net.minecraft.core.BlockPos;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

public final class WorldAccess {
    private WorldAccess() { }

    public static ServerPlayer pumpPlayer(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }

    public static boolean simulated(Player player) { return player instanceof net.neoforged.neoforge.common.util.FakePlayer; }

    public static boolean allowBreak(ServerPlayer actor, ServerLevel level, BlockPos pos) {
        return !CommonHooks.fireBlockBreak(level, actor.gameMode.getGameModeForPlayer(), actor,
                pos, level.getBlockState(pos)).isCanceled();
    }
}
