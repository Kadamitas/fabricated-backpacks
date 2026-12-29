package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

final class NativeClientNetworking {
    private NativeClientNetworking() {}

    static boolean canSend(ClientPacketListener listener, CustomPacketPayload.Type<?> type) { return listener.hasChannel(type); }
    static void send(CustomPacketPayload message) { ClientPacketDistributor.sendToServer(message); }
}
