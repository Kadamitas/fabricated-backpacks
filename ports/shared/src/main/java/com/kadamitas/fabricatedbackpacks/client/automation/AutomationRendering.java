package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenu;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Original native chunk models, moving engine geometry and server-backed menus. */
public final class AutomationRendering {
    private static boolean initialized;
    private AutomationRendering() {}
    public static void initialize() {
        if (initialized) return;
        initialized = true;
        ClientPlayNetworking.registerGlobalReceiver(ConduitFilterState.TYPE, (state, context) -> {
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof ConduitMenu menu) menu.applyFilters(state);
        });
    }
}
