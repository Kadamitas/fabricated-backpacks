package com.kadamitas.fabricatedbackpacks.client.screen;

import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.network.MenuAction;
import com.kadamitas.fabricatedbackpacks.platform.client.ClientHooks;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;

import java.util.function.Consumer;

/** Global backpack actions and five Alt shortcuts, disabled while a screen is open. */
public final class BackpackInput {
    private BackpackInput() {}

    public static void initialize(KeyMapping.Category category, Consumer<KeyMapping> register) {
        int unbound = InputConstants.UNKNOWN.getValue();
        bind(category, register, "open", InputConstants.KEY_B);
        bind(category, register, "equipment", InputConstants.KEY_G);
        bind(category, register, "transfer", InputConstants.KEY_C);
        bind(category, register, "deposit", unbound);
        bind(category, register, "restock", unbound);
        bind(category, register, "tool_cycle", InputConstants.KEY_K);
        bind(category, register, "browser", InputConstants.KEY_O);
        KeyMapping[] toggles = new KeyMapping[5];
        for (int index = 0; index < toggles.length; index++) {
            int key = index == 0 ? InputConstants.KEY_Z : index == 1 ? InputConstants.KEY_X : unbound;
            toggles[index] = new KeyMapping("key.fabricated_backpacks.upgrade_" + (index + 1), key, category);
            register.accept(toggles[index]);
        }
        ClientHooks.onTick(client -> {
            for (int index = 0; index < toggles.length; index++) while (toggles[index].consumeClick()) {
                if (client.player != null && client.gui.screen() == null &&
                        (InputConstants.isKeyDown(InputConstants.KEY_LALT) || InputConstants.isKeyDown(InputConstants.KEY_RALT))) {
                    ClientPlayNetworking.send(new MenuAction(-1, "toggle_upgrade", index, 0, ""));
                }
            }
        });
    }

    private static void bind(KeyMapping.Category category, Consumer<KeyMapping> register, String action, int key) {
        KeyMapping binding = new KeyMapping("key.fabricated_backpacks." + action, key, category);
        register.accept(binding);
        ClientHooks.onTick(client -> {
            while (binding.consumeClick()) {
                if (client.player == null || client.gui.screen() != null) continue;
                if (action.equals("browser")) RecipeBrowserClient.open(null);
                else ClientPlayNetworking.send(new MenuAction(-1, action, 0, 0, ""));
            }
        });
    }
}
