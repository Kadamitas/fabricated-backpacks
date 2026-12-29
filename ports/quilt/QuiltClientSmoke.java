package com.kadamitas.fabricatedbackpacks.gametest;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Entry point of the separate client test companion. */
public final class QuiltClientSmoke {
    private QuiltClientSmoke() {}

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> MachineClient.tick());
    }
}
