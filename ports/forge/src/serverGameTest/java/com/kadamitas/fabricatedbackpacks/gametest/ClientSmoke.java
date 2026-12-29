package com.kadamitas.fabricatedbackpacks.gametest;

import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;

@Mod.EventBusSubscriber(modid = "fabricated_backpacks", value = Dist.CLIENT)
public final class ClientSmoke {
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        MachineClient.tick();
    }
}
