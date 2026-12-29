package com.kadamitas.fabricatedbackpacks.platform.client;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenus;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineMenus;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineRenderer;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineScreen;
import com.kadamitas.fabricatedbackpacks.client.automation.SteamEngineSideScreen;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackBlockRenderer;
import com.kadamitas.fabricatedbackpacks.client.render.BackpackRendering;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.EquipmentScreen;
import com.kadamitas.fabricatedbackpacks.client.tooltip.BackpackTooltips;
import com.kadamitas.fabricatedbackpacks.item.BackpackTooltip;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.platform.attachment.EquipmentClient;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "fabricated_backpacks", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ForgeClient {
    private ForgeClient() {}

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            EquipmentClient.initialize();
            ClientHooks.setup();
            MenuScreens.register(BackpackMenus.BACKPACK.type(), BackpackScreen::new);
            MenuScreens.register(BackpackMenus.EQUIPMENT.type(), EquipmentScreen::new);
            MenuScreens.register(SteamEngineMenus.STEAM_ENGINE.type(), SteamEngineScreen::new);
            MenuScreens.register(SteamEngineMenus.SIDES.type(), SteamEngineSideScreen::new);
            MenuScreens.register(ConduitMenus.CONDUIT.type(), ConduitScreen::new);
        });
    }

    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(BackpackRegistry.BLOCK_ENTITY, BackpackBlockRenderer::new);
        event.registerBlockEntityRenderer(AutomationRegistry.STEAM_ENGINE_ENTITY, SteamEngineRenderer::new);
    }

    @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers event) {
        for (var type : BuiltInRegistries.ENTITY_TYPE)
            if (type.getCategory() == MobCategory.MONSTER) addMonsterLayer(event, type);
        for (var skin : event.getSkins()) {
            PlayerRenderer renderer = event.getPlayerSkin(skin);
            if (renderer != null) BackpackRendering.addLayer(renderer, event);
        }
    }

    @SuppressWarnings("unchecked")
    private static void addMonsterLayer(EntityRenderersEvent.AddLayers event, EntityType<?> type) {
        if (event.getEntityRenderer((EntityType<LivingEntity>) type) instanceof LivingEntityRenderer<?, ?> living)
            BackpackRendering.addLayer(living, event);
    }

    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Block event) {
        event.register(BackpackRendering.blockColor(), BackpackRendering.blocks());
    }

    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item event) {
        event.register(BackpackRendering.itemColor(), BackpackRendering.blocks());
    }

    @SubscribeEvent public static void models(ModelEvent.ModifyBakingResult event) {
        var bundle = BackpackRegistry.id("conduit_bundle");
        event.getModels().replaceAll((id, model) -> id.id().equals(bundle) && !id.variant().equals("inventory")
                ? new ConduitBlockModel(model) : model);
    }

    @SubscribeEvent public static void tooltip(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(BackpackTooltip.class, BackpackTooltips::create);
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        ClientHooks.keys(event::register);
    }

    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> ClientHooks.refresh());
    }

    @Mod.EventBusSubscriber(modid = "fabricated_backpacks", value = Dist.CLIENT)
    public static final class Gameplay {
        @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn event) { ClientHooks.refresh(); }
        @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { ClientHooks.disconnected(); }
        @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) { ClientHooks.tick(); }

        @SubscribeEvent public static void screen(ScreenEvent.Init.Post event) {
            ClientHooks.initScreen(event.getScreen(), event::addListener);
        }

        @SubscribeEvent public static void tags(TagsUpdatedEvent event) {
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED)
                Minecraft.getInstance().execute(ClientHooks::refresh);
        }
    }
}
