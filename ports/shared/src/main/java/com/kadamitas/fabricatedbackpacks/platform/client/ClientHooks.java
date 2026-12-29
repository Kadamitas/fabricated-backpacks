package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.client.sound.BackpackAudio;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.network.BagSettings;
import com.kadamitas.fabricatedbackpacks.network.JukeboxAudio;
import com.kadamitas.fabricatedbackpacks.network.MenuAction;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import com.kadamitas.fabricatedbackpacks.platform.network.ClientPlayNetworking;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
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

    private static final List<Runnable> LEAVE = new ArrayList<>();
    private static Consumer<KeyMapping> registrar;
    public static void onDisconnect(Runnable listener) { LEAVE.add(listener); }
    static void disconnected() { LEAVE.forEach(Runnable::run); }
    static void refresh() { RecipeBrowserClient.refresh(); }

    static void setup() {
        com.kadamitas.fabricatedbackpacks.gameplay.BackpackStashing.setClientScreenAllowed(() ->
                !(net.minecraft.client.Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen));
        var localRules = com.kadamitas.fabricatedbackpacks.config.BackpackConfig.get();
        ClientPlayNetworking.registerGlobalReceiver(com.kadamitas.fabricatedbackpacks.network.ServerRules.TYPE, (packet, context) -> context.client().execute(() ->
                com.kadamitas.fabricatedbackpacks.config.BackpackConfig.configure(com.kadamitas.fabricatedbackpacks.config.ConfigFile.decode(packet.json()))));
        onDisconnect(() ->
                com.kadamitas.fabricatedbackpacks.config.BackpackConfig.configure(localRules));

        com.kadamitas.fabricatedbackpacks.client.automation.AutomationRendering.initialize();
        com.kadamitas.fabricatedbackpacks.client.screen.WorkstationControls.initialize();
        ClientPlayNetworking.registerGlobalReceiver(JukeboxAudio.TYPE, (packet, context) -> context.client().execute(() -> BackpackAudio.receive(packet)));
        ClientPlayNetworking.registerGlobalReceiver(BagSettings.TYPE, (packet, context) -> context.client().execute(() -> {
            if (context.player().containerMenu instanceof BackpackMenu menu && menu.containerId == packet.containerId()) {
                menu.bag().stack().set(BagComponents.SETTINGS, packet.settings());
                menu.bag().stack().set(BagComponents.MEMORY, packet.memory());
            }
        }));
        com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient.initialize();
    }

    public static KeyMapping key(KeyMapping mapping) {
        registrar.accept(mapping);
        return mapping;
    }
    static void keys(Consumer<KeyMapping> register) {
        registrar = register;
        var category = "key.category.fabricated_backpacks.backpacks";
        var open = key("open", GLFW.GLFW_KEY_B, category);
        var gear = key("equipment", GLFW.GLFW_KEY_G, category);
        var browser = key("browser", GLFW.GLFW_KEY_V, category);
        var transfer = key("transfer", GLFW.GLFW_KEY_C, category);
        var deposit = key("deposit", GLFW.GLFW_KEY_UNKNOWN, category);
        var restock = key("restock", GLFW.GLFW_KEY_UNKNOWN, category);
        var tool = key("tool_cycle", GLFW.GLFW_KEY_K, category);
        com.kadamitas.fabricatedbackpacks.client.screen.BackpackInput.initialize(category);
        registrar = null;
        onTick(client -> {
            BackpackAudio.tick(client);
            consumeInWorld(client, open, () -> send("open"));
            consumeInWorld(client, gear, () -> send("equipment"));
            consumeInWorld(client, transfer, () -> send("transfer"));
            consumeInWorld(client, deposit, () -> send("deposit"));
            consumeInWorld(client, restock, () -> send("restock"));
            consumeInWorld(client, tool, () -> send("tool_cycle"));
            consumeInWorld(client, browser, () -> com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient.open(null));
        });
    }
    private static KeyMapping key(String action, int code, String category) {
        return key(new KeyMapping("key.fabricated_backpacks." + action, code, category));
    }
    private static void consumeInWorld(Minecraft client, KeyMapping mapping, Runnable action) {
        while (mapping.consumeClick()) if (client.player != null && client.screen == null) action.run();
    }
    private static void send(String action) { ClientPlayNetworking.send(new MenuAction(-1, action, 0, 0, "")); }
}
