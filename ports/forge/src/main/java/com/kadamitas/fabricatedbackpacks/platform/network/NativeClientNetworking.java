package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

final class NativeClientNetworking {
    private NativeClientNetworking() {}

    static boolean canSend(ClientPacketListener listener, CustomPacketPayload.Type<?> type) {
        return NativeNetworking.present(listener.getConnection());
    }

    static void send(CustomPacketPayload message) { NativeNetworking.sendToServer(message); }
}
