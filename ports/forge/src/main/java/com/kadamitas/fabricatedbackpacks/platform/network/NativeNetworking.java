package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.payload.PayloadFlow;

public final class NativeNetworking {
    private static Channel<CustomPacketPayload> channel;

    private NativeNetworking() {}

    public static void initialize() {
        if (channel != null) return;
        var play = ChannelBuilder.named(ResourceLocation.fromNamespaceAndPath("fabricated_backpacks", "play"))
                .networkProtocolVersion(1).payloadChannel().play();
        var server = play.serverbound();
        var client = play.clientbound();
        for (var payload : PayloadTypeRegistry.serverboundPlay().payloads.values()) serverbound(server, payload);
        for (var payload : PayloadTypeRegistry.clientboundPlay().payloads.values()) clientbound(client, payload);
        channel = server.build();
    }

    private static <T extends CustomPacketPayload> void serverbound(PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow,
                                                                  PayloadTypeRegistry.Payload<T> payload) {
        flow.addMain(payload.type, payload.codec, (message, context) -> {
            var player = context.getSender();
            if (context.isServerSide() && player != null) payload.handle(message, player);
        });
    }

    private static <T extends CustomPacketPayload> void clientbound(PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow,
                                                                  PayloadTypeRegistry.Payload<T> payload) {
        flow.addMain(payload.type, payload.codec, (message, context) -> {
            if (context.isClientSide()) payload.handle(message, null);
        });
    }

    static boolean present(Connection connection) {
        return channel != null && (connection.isMemoryConnection() || channel.isRemotePresent(connection));
    }

    static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return present(player.connection.getConnection());
    }

    static void send(ServerPlayer player, CustomPacketPayload message) { channel.send(message, PacketDistributor.PLAYER.with(player)); }
    static void sendToServer(CustomPacketPayload message) { channel.send(message, PacketDistributor.SERVER.noArg()); }
}
