package com.kadamitas.fabricatedbackpacks.platform.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class ClientHooks {
    private ClientHooks() {}

    public static void onTick(Consumer<Minecraft> listener) {
        ClientTickEvents.END_CLIENT_TICK.register(listener::accept);
    }

    public static void onScreenInit(BiConsumer<Screen, Consumer<AbstractWidget>> listener) {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                listener.accept(screen, widget -> Screens.getWidgets(screen).add(widget)));
    }
}
