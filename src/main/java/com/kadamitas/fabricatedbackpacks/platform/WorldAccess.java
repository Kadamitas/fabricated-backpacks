package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

public final class WorldAccess {
    private WorldAccess() { }

    public static ServerPlayer pumpPlayer(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }

    public static boolean simulated(Player player) { return player instanceof FakePlayer; }

    public static boolean allowBreak(ServerPlayer actor, LoadedEndpoint target) {
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(
                target.level(), actor, target.position(), target.state(), target.entity());
    }
}
