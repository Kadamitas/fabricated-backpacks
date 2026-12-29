package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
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

    public static boolean simulated(Player player) { return player.isFakePlayer(); }

    public static boolean allowBreak(ServerPlayer actor, LoadedEndpoint target) {
        return !CommonHooks.fireBlockBreak(target.level(), actor.gameMode.getGameModeForPlayer(), actor,
                target.position(), target.state()).isCanceled();
    }
}
