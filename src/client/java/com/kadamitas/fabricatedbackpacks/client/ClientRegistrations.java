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
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Screen and renderer factories use the same IDs on all four loaders. */
public final class ClientRegistrations {
    private ClientRegistrations() {}

    @FunctionalInterface
    public interface ScreenRegistrar {
        <M extends AbstractContainerMenu, S extends Screen & MenuAccess<M>> void register(
                MenuType<M> type, MenuScreens.ScreenConstructor<M, S> factory);
    }

    @FunctionalInterface
    public interface RendererRegistrar {
        <T extends BlockEntity, S extends BlockEntityRenderState> void register(
                BlockEntityType<T> type, BlockEntityRendererProvider<T, S> provider);
    }

    public static void screens(ScreenRegistrar register) {
        register.register(BackpackMenus.BACKPACK.type(), BackpackScreen::new);
        register.register(BackpackMenus.EQUIPMENT.type(), EquipmentScreen::new);
        register.register(ConduitMenus.CONDUIT.type(), ConduitScreen::new);
        register.register(SteamEngineMenus.STEAM_ENGINE.type(), SteamEngineScreen::new);
        register.register(SteamEngineMenus.SIDES.type(), SteamEngineSideScreen::new);
    }

    public static void renderers(RendererRegistrar register) {
        register.register(BackpackRegistry.BLOCK_ENTITY, BackpackRendering.renderer());
        register.register(AutomationRegistry.CONDUIT_BUNDLE_ENTITY, ConduitFlowRenderer.provider());
        register.register(AutomationRegistry.STEAM_ENGINE_ENTITY, AutomationRendering.renderer());
    }
}
