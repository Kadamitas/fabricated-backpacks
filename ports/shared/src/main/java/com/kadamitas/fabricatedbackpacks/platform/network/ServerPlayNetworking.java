package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

public final class ServerPlayNetworking {
    private ServerPlayNetworking() {}

    public record Context(ServerPlayer player) {
        public MinecraftServer server() { return player.level().getServer(); }
    }

    public static <T extends CustomPacketPayload> void registerGlobalReceiver(Type<T> type, BiConsumer<T, Context> receiver) {
        PayloadTypeRegistry.serverboundPlay().receive(type, (message, player) -> receiver.accept(message, new Context(player)));
    }

    public static boolean canSend(ServerPlayer player, Type<?> type) {
        return player.connection != null && player.connection.isAcceptingMessages()
                && PayloadTypeRegistry.clientboundPlay().payloads.containsKey(type) && NativeNetworking.canSend(player, type);
    }

    public static void send(ServerPlayer player, CustomPacketPayload message) {
        if (canSend(player, message.type())) NativeNetworking.send(player, message);
    }
}
