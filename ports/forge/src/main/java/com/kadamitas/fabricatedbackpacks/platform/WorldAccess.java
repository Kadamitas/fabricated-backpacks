package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.level.BlockEvent;

import java.util.IdentityHashMap;
import java.util.Map;

public final class WorldAccess {
    private WorldAccess() { }

    public static ServerPlayer pumpPlayer(ServerLevel level, GameProfile profile) {
        return PUMPS.computeIfAbsent(level, key -> new PumpPlayer(key, profile));
    }

    public static boolean simulated(Player player) { return player instanceof PumpPlayer || (player instanceof ServerPlayer sp
            && sp.level().getServer().getPlayerList().getPlayer(sp.getUUID()) != sp); }

    public static boolean allowBreak(ServerPlayer actor, LoadedEndpoint target) {
        if (actor.blockActionRestricted(target.level(), target.position(), actor.gameMode.getGameModeForPlayer())) return false;
        var event = new BlockEvent.BreakEvent(target.level(), target.position(), target.state(), actor, Result.DEFAULT);
        return !BlockEvent.BreakEvent.BUS.fire(event).getResult().isDenied();
    }

    private static final Map<ServerLevel, PumpPlayer> PUMPS = new IdentityHashMap<>();
    public static void unload(ServerLevel level) { PUMPS.remove(level); }

    // Forge 68 has no FakePlayerFactory. This actor has no client, permissions or player-list entry.
    private static final class PumpPlayer extends ServerPlayer {
        PumpPlayer(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new net.minecraft.network.Connection(PacketFlow.SERVERBOUND),
                    this, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet, ChannelFutureListener listener) { }
            };
        }
    }
}
