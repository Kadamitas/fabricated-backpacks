package com.kadamitas.fabricatedbackpacks.client;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenus;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineMenus;
import com.kadamitas.fabricatedbackpacks.client.automation.AutomationRendering;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitFlowRenderer;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineSideScreen;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.EquipmentScreen;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;

import java.util.function.BiConsumer;

/** Screen and renderer factories use the same IDs on all four loaders. */
public final class ClientRegistrations {
    private ClientRegistrations() {}

    public static void screens(BiConsumer<Identifier, MenuScreens.ScreenConstructor<?, ?>> register) {
        screen(register, BackpackMenus.BACKPACK, BackpackScreen::new);
        screen(register, BackpackMenus.EQUIPMENT, EquipmentScreen::new);
        screen(register, ConduitMenus.CONDUIT, ConduitScreen::new);
        screen(register, SteamEngineMenus.STEAM_ENGINE, SteamEngineScreen::new);
        screen(register, SteamEngineMenus.SIDES, SteamEngineSideScreen::new);
    }

    private static <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void screen(
            BiConsumer<Identifier, MenuScreens.ScreenConstructor<?, ?>> register, MenuBinding<M, ?> binding,
            MenuScreens.ScreenConstructor<M, S> factory) {
        register.accept(binding.id(), factory);
    }

    public static void renderers(BiConsumer<Identifier, BlockEntityRendererProvider<?, ?>> register) {
        register.accept(BackpackRegistry.BACKPACK_ID, BackpackRendering.renderer());
        register.accept(AutomationRegistry.CONDUIT_BUNDLE_ID, ConduitFlowRenderer.provider());
        register.accept(AutomationRegistry.STEAM_ENGINE_ID, AutomationRendering.renderer());
    }
}
