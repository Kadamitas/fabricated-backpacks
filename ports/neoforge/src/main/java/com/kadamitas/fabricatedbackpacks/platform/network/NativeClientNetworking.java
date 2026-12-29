package com.kadamitas.fabricatedbackpacks.platform.network;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

final class NativeClientNetworking {
    private NativeClientNetworking() {}

    static boolean canSend(ClientPacketListener listener, CustomPacketPayload.Type<?> type) { return listener.hasChannel(type); }
    static void send(CustomPacketPayload message) { PacketDistributor.sendToServer(message); }
}
