package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.client.ClientRegistrations;
import com.kadamitas.fabricatedbackpacks.client.ClientSession;
import com.kadamitas.fabricatedbackpacks.client.automation.AutomationRendering;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackInput;
import com.kadamitas.fabricatedbackpacks.client.tooltip.BackpackTooltips;
import com.kadamitas.fabricatedbackpacks.item.BackpackTooltip;
import com.kadamitas.fabricatedbackpacks.platform.attachment.EquipmentClient;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = "fabricated_backpacks", value = Dist.CLIENT)
public final class ForgeClient {
    private ForgeClient() {}

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            EquipmentClient.initialize();
            ClientSession.setup();
        });
    }

    @SubscribeEvent public static void register(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, helper -> ClientRegistrations.screens(helper::register));
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper -> ClientRegistrations.renderers(helper::register));
    }

    @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getModelTypes()) {
            AvatarRenderer<AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
            BackpackRendering.addLayer(renderer, event.getContext());
        }
    }

    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Block event) {
        event.register(BackpackRendering.tints(), BackpackRendering.blocks());
    }

    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event) {
        AutomationRendering.wrapConduits(event.getResults());
    }

    @SubscribeEvent public static void tooltip(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(BackpackTooltip.class, BackpackTooltips::create);
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        BackpackInput.initialize(KeyMapping.Category.register(BackpackRegistry.id("backpacks")), event::register);
    }

    @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        RecipeBrowserClient.refresh();
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientSession.disconnected();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        ClientHooks.tick();
    }

    @SubscribeEvent public static void screen(ScreenEvent.Init.Post event) {
        ClientHooks.initScreen(event.getScreen(), event::addListener);
    }

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> RecipeBrowserClient.refresh());
    }

    @SubscribeEvent public static void tags(TagsUpdatedEvent event) {
        if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
            Minecraft.getInstance().execute(RecipeBrowserClient::refresh);
        }
    }
}
