package com.kadamitas.fabricatedbackpacks.platform.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Shared registration targets for the two client registry and screen event APIs. */
public final class ClientHooks {
    private static final List<Consumer<Minecraft>> TICKS = new ArrayList<>();
    private static final List<BiConsumer<Screen, Consumer<AbstractWidget>>> SCREENS = new ArrayList<>();

    private ClientHooks() {}

    public static void onTick(Consumer<Minecraft> listener) { TICKS.add(listener); }
    public static void onScreenInit(BiConsumer<Screen, Consumer<AbstractWidget>> listener) { SCREENS.add(listener); }

    static void tick() {
        Minecraft client = Minecraft.getInstance();
        for (var listener : TICKS) listener.accept(client);
    }

    static void initScreen(Screen screen, Consumer<AbstractWidget> add) {
        for (var listener : SCREENS) listener.accept(screen, add);
    }
}
