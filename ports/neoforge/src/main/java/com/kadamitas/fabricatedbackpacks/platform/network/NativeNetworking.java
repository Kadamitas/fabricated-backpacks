package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NativeNetworking {
    private NativeNetworking() {}

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        for (var payload : PayloadTypeRegistry.serverboundPlay().payloads.values()) serverbound(registrar, payload);
        for (var payload : PayloadTypeRegistry.clientboundPlay().payloads.values()) clientbound(registrar, payload);
    }

    private static <T extends CustomPacketPayload> void serverbound(PayloadRegistrar registrar, PayloadTypeRegistry.Payload<T> payload) {
        registrar.playToServer(payload.type, payload.codec, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) payload.handle(message, player);
        });
    }

    private static <T extends CustomPacketPayload> void clientbound(PayloadRegistrar registrar, PayloadTypeRegistry.Payload<T> payload) {
        registrar.playToClient(payload.type, payload.codec, (message, context) -> payload.handle(message, null));
    }

    static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) { return player.connection.hasChannel(type); }
    static void send(ServerPlayer player, CustomPacketPayload message) { PacketDistributor.sendToPlayer(player, message); }
}
