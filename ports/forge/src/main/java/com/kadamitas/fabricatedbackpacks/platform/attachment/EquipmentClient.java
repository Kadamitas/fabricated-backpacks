package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.kadamitas.fabricatedbackpacks.item.BackpackVisuals;
import com.kadamitas.fabricatedbackpacks.platform.network.ClientPlayNetworking;
import net.minecraft.world.entity.player.Player;

public final class EquipmentClient {
    private EquipmentClient() {}

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(EquipmentSync.TYPE, (packet, context) -> context.client().execute(() -> {
            var client = context.client();
            if (client.level == null || !(client.level.getEntity(packet.entityId()) instanceof Player wearer)) return;
            if (packet.owner() != (wearer == client.player)) return;
            if (packet.owner()) {
                Attachments.setEquipped(wearer, packet.stack());
                Attachments.setVisual(wearer, BackpackVisuals.snapshot(packet.stack()));
            } else {
                Attachments.setVisual(wearer, packet.stack());
            }
        }));
    }
}
