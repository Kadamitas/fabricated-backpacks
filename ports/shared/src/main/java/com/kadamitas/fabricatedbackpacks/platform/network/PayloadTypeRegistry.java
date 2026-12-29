package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/** The common initializer declares codecs. Client receivers are installed only on a physical client. */
public final class PayloadTypeRegistry {
    private static final PayloadTypeRegistry SERVER = new PayloadTypeRegistry();
    private static final PayloadTypeRegistry CLIENT = new PayloadTypeRegistry();
    public static PayloadTypeRegistry playC2S() { return SERVER; }
    public static PayloadTypeRegistry playS2C() { return CLIENT; }
    final Map<Type<?>, Payload<?>> payloads = new LinkedHashMap<>();

    private PayloadTypeRegistry() {}

    public static PayloadTypeRegistry serverboundPlay() { return SERVER; }
    public static PayloadTypeRegistry clientboundPlay() { return CLIENT; }

    public <T extends CustomPacketPayload> void register(Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        if (payloads.putIfAbsent(type, new Payload<>(type, codec)) != null)
            throw new IllegalArgumentException("Duplicate play payload " + type.id());
    }

    @SuppressWarnings("unchecked") // Type<T> is the key used to register the matching codec.
    <T extends CustomPacketPayload> void receive(Type<T> type, BiConsumer<T, ServerPlayer> handler) {
        var payload = (Payload<T>) payloads.get(type);
        if (payload == null) throw new IllegalStateException("Missing play payload " + type.id());
        if (payload.receiver != null) throw new IllegalStateException("Duplicate play receiver " + type.id());
        payload.receiver = handler;
    }

    static final class Payload<T extends CustomPacketPayload> {
        final Type<T> type;
        final StreamCodec<RegistryFriendlyByteBuf, T> codec;
        private volatile BiConsumer<T, ServerPlayer> receiver;

        Payload(Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
            this.type = type;
            this.codec = codec;
        }

        void handle(T message, ServerPlayer sender) {
            var handler = receiver;
            if (handler == null) throw new IllegalStateException("Missing play receiver " + type.id());
            handler.accept(message, sender);
        }
    }
}
