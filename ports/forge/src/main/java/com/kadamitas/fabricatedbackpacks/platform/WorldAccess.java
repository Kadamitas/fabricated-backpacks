package com.kadamitas.fabricatedbackpacks.platform;

import net.minecraft.core.BlockPos;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.common.MinecraftForge;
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

    public static boolean allowBreak(ServerPlayer actor, ServerLevel level, BlockPos target) {
        if (actor.blockActionRestricted(level, target, actor.gameMode.getGameModeForPlayer())) return false;
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, target, level.getBlockState(target), actor));
    }

    private static final Map<ServerLevel, PumpPlayer> PUMPS = new IdentityHashMap<>();
    public static void unload(ServerLevel level) { PUMPS.remove(level); }

    // A simulated actor follows the same protection rules as a player. This actor has no client, permissions or player-list entry.
    private static final class PumpPlayer extends ServerPlayer {
        PumpPlayer(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new net.minecraft.network.Connection(PacketFlow.SERVERBOUND),
                    this, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
        }
    }
}
