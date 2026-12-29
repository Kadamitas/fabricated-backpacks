package com.kadamitas.fabricatedbackpacks.client;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterState;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenu;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.client.screen.WorkstationControls;
import com.kadamitas.fabricatedbackpacks.client.sound.BackpackAudio;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.config.ConfigFile;
import com.kadamitas.fabricatedbackpacks.config.ServerConfig;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackStashing;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import com.kadamitas.fabricatedbackpacks.network.BagSettings;
import com.kadamitas.fabricatedbackpacks.network.JukeboxAudio;
import com.kadamitas.fabricatedbackpacks.network.ServerRules;
import com.kadamitas.fabricatedbackpacks.platform.client.ClientHooks;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

/** Gameplay and packet handling shared by the client entry points. */
public final class ClientSession {
    private static ServerConfig localRules;

    private ClientSession() {}

    public static void setup() {
        BackpackStashing.setClientScreenAllowed(() -> !(Minecraft.getInstance().gui.screen() instanceof CreativeModeInventoryScreen));
        localRules = BackpackConfig.get();
        ClientPlayNetworking.registerGlobalReceiver(ServerRules.TYPE, (packet, context) ->
                BackpackConfig.configure(ConfigFile.decode(packet.json())));
        ClientPlayNetworking.registerGlobalReceiver(ConduitFilterState.TYPE, (packet, context) -> {
            if (context.player().containerMenu instanceof ConduitMenu menu) menu.applyFilters(packet);
        });
        ClientPlayNetworking.registerGlobalReceiver(JukeboxAudio.TYPE, (packet, context) -> BackpackAudio.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(BagSettings.TYPE, (packet, context) -> {
            if (context.player().containerMenu instanceof BackpackMenu menu && menu.containerId == packet.containerId()) {
                var stack = menu.bag().stack();
                var customName = net.minecraft.core.component.DataComponents.CUSTOM_NAME;
                String name = packet.settings().copyTag().getStringOr("ui_name", "");
                if (name.isEmpty()) stack.remove(customName);
                else if (!stack.getHoverName().getString().equals(name))
                    stack.set(customName, net.minecraft.network.chat.Component.literal(name));
                stack.set(BagComponents.SETTINGS, packet.settings());
                stack.set(BagComponents.MEMORY, packet.memory());
            }
        });
        WorkstationControls.initialize();
        RecipeBrowserClient.initialize();
        ClientHooks.onTick(BackpackAudio::tick);
    }

    public static void disconnected() {
        if (localRules != null) BackpackConfig.configure(localRules);
        WorkstationControls.disconnected();
        RecipeBrowserClient.disconnected();
    }
}
