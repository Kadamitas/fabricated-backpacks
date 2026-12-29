package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.client.ClientRegistrations;
import com.kadamitas.fabricatedbackpacks.client.ClientSession;
import com.kadamitas.fabricatedbackpacks.client.automation.AutomationRendering;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackInput;
import com.kadamitas.fabricatedbackpacks.client.tooltip.BackpackTooltips;
import com.kadamitas.fabricatedbackpacks.item.BackpackTooltip;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSources;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

@Mod(value = "fabricated_backpacks", dist = Dist.CLIENT)
public final class NeoForgeClient {
    public NeoForgeClient(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(ClientSession::setup));
        modBus.addListener((RegisterEvent event) -> {
            event.register(ClientRegistries.MENU_SCREEN, helper -> ClientRegistrations.screens(helper::register));
            event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper -> ClientRegistrations.renderers(helper::register));
        });
        modBus.addListener((EntityRenderersEvent.AddLayers event) -> {
            for (var skin : event.getSkins()) BackpackRendering.addLayer(event.getPlayerRenderer(skin), event.getContext());
        });
        modBus.addListener((RegisterColorHandlersEvent.BlockTintSources event) ->
                event.register(BackpackRendering.tints(), BackpackRendering.blocks()));
        modBus.addListener((RegisterFluidModelsEvent event) -> event.register(ExperienceFluid.INSTANCE,
                new FluidModel.Unbaked(new Material(Identifier.withDefaultNamespace("block/water_still")),
                        new Material(Identifier.withDefaultNamespace("block/water_flow")), null,
                        FluidTintSources.constant(ExperienceFluid.TINT))));
        modBus.addListener((ModelEvent.ModifyBakingResult event) -> AutomationRendering.wrapConduits(event.getBakingResult()));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent event) ->
                event.register(BackpackTooltip.class, BackpackTooltips::create));
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            var category = new KeyMapping.Category(BackpackRegistry.id("backpacks"));
            event.registerCategory(category);
            BackpackInput.initialize(category, event::register);
        });
        modBus.addListener((AddClientReloadListenersEvent event) ->
                event.addListener(BackpackRegistry.id("recipe_browser_cache"),
                        (ResourceManagerReloadListener) manager -> RecipeBrowserClient.refresh()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> RecipeBrowserClient.refresh());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientSession.disconnected());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ClientHooks.tick());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) ->
                ClientHooks.initScreen(event.getScreen(), event::addListener));
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent.ClientPacketReceived event) ->
                Minecraft.getInstance().execute(RecipeBrowserClient::refresh));
    }
}
