package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

import java.util.function.BiConsumer;

public final class ClientPlayNetworking {
    private ClientPlayNetworking() {}

    public record Context(Minecraft client) {
        public net.minecraft.client.player.LocalPlayer player() { return client.player; }
    }

    public static <T extends CustomPacketPayload> void registerGlobalReceiver(Type<T> type, BiConsumer<T, Context> receiver) {
        PayloadTypeRegistry.clientboundPlay().receive(type, (message, ignored) ->
                receiver.accept(message, new Context(Minecraft.getInstance())));
    }

    public static boolean canSend(Type<?> type) {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.isAcceptingMessages()
                && PayloadTypeRegistry.serverboundPlay().payloads.containsKey(type)
                && NativeClientNetworking.canSend(connection, type);
    }

    public static void send(CustomPacketPayload message) {
        if (canSend(message.type())) NativeClientNetworking.send(message);
    }
}
