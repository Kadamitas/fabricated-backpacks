package com.kadamitas.fabricatedbackpacks.gametest;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "fabricated_backpacks", value = Dist.CLIENT)
public final class ClientSmoke {
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        MachineClient.tick();
    }
}
