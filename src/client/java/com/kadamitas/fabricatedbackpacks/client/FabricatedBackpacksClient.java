package com.kadamitas.fabricatedbackpacks.client;

import com.kadamitas.fabricatedbackpacks.client.automation.AutomationRendering;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackInput;
import com.kadamitas.fabricatedbackpacks.client.tooltip.BackpackTooltips;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public final class FabricatedBackpacksClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ClientRegistrations.screens((id, factory) -> Registry.register(BuiltInClientRegistries.MENU_SCREEN, id, factory));
        ClientRegistrations.renderers((id, provider) -> Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, id, provider));
        BackpackRendering.initialize();
        AutomationRendering.initialize();
        BackpackTooltips.initialize();
        ClientSession.setup();
        BackpackInput.initialize(KeyMapping.Category.register(BackpackRegistry.id("backpacks")), KeyMappingHelper::registerKeyMapping);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> RecipeBrowserClient.refresh());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSession.disconnected());
        Identifier reload = BackpackRegistry.id("recipe_browser_cache");
        ResourceLoader resources = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        resources.registerReloadListener(reload, (ResourceManagerReloadListener) manager -> RecipeBrowserClient.refresh());
        resources.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, reload);
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (client) Minecraft.getInstance().execute(RecipeBrowserClient::refresh);
        });
    }
}
