package com.kadamitas.fabricatedbackpacks;

import com.kadamitas.fabricatedbackpacks.admin.BackpackAdmin;
import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitMenus;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitNetworks;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineComponents;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineMenus;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineRuntime;
import com.kadamitas.fabricatedbackpacks.browser.RecipeBrowserServer;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackRuntime;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenus;
import com.kadamitas.fabricatedbackpacks.network.BackpackNetworking;
import com.kadamitas.fabricatedbackpacks.platform.Registration;
import com.kadamitas.fabricatedbackpacks.recipe.BackpackRecipes;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.ExperienceFluid;
import com.kadamitas.fabricatedbackpacks.resource.ResourceComponents;
import com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.upgrade.ToolRules;
import com.kadamitas.fabricatedbackpacks.world.WorldBackpacks;
import com.kadamitas.fabricatedbackpacks.world.WorldComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Shared registrations and gameplay hooks. Each loader controls when its registries accept writes. */
public final class FabricatedBackpacks {
    public static final String MOD_ID = "fabricated_backpacks";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private FabricatedBackpacks() { }

    private record Phase(ResourceKey<? extends Registry<?>> key, Runnable register) { }
    private static final List<Phase> PHASES = List.of(
            new Phase(Registries.DATA_COMPONENT_TYPE, () -> {
                BagComponents.initialize();
                WorldComponents.initialize();
                ResourceComponents.register();
                SteamEngineComponents.initialize();
            }),
            new Phase(Registries.FLUID, ExperienceFluid::register),
            new Phase(Registries.BLOCK, () -> {
                BackpackRegistry.registerBlocks();
                AutomationRegistry.registerBlocks();
            }),
            new Phase(Registries.ITEM, () -> {
                BackpackRegistry.registerItems();
                AutomationRegistry.registerItems();
            }),
            new Phase(Registries.BLOCK_ENTITY_TYPE, () -> {
                BackpackRegistry.registerBlockEntities();
                AutomationRegistry.registerBlockEntities();
            }),
            new Phase(Registries.RECIPE_SERIALIZER, BackpackRecipes::initialize),
            new Phase(Registries.MENU, () -> {
                BackpackMenus.register();
                ConduitMenus.register();
                SteamEngineMenus.register();
            }),
            new Phase(Registries.CREATIVE_MODE_TAB, FabricatedBackpacks::registerTab));

    public static void registerAll() { PHASES.forEach(phase -> phase.register().run()); }
    public static void register(ResourceKey<? extends Registry<?>> key) {
        for (Phase phase : PHASES) if (phase.key().equals(key)) phase.register().run();
    }

    private static void registerTab() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, BackpackRegistry.id("backpacks"),
                Registration.tab().title(Component.literal("Fabricated Backpacks"))
                        .icon(() -> new ItemStack(BackpackRegistry.item(BackpackTier.DIAMOND)))
                        .displayItems((parameters, output) -> Stream.concat(
                                BackpackRegistry.items().entrySet().stream(), AutomationRegistry.items().entrySet().stream())
                                .sorted(Map.Entry.comparingByKey()).forEach(entry -> output.accept(entry.getValue()))).build());
    }

    public static void initialize() {
        BackpackConfig.initialize();
        BackpackNetworking.initialize();
        ConduitMenus.initializeNetwork();
        RecipeBrowserServer.initialize();
    }

    public static void registerTransfers() {
        BackpackRuntime.initialize();
        ResourceRuntime.register();
        ConduitNetworks.initialize();
        SteamEngineRuntime.initialize();
        LOGGER.info("Fabricated Backpacks initialized with {} registered items",
                BackpackRegistry.items().size() + AutomationRegistry.items().size());
    }

    public static void join(ServerPlayer player) {
        BackpackEquipment.synchronizeVisual(player);
        BackpackNetworking.sendRules(player);
    }

    public static void died(LivingEntity entity, DamageSource source) {
        if (entity instanceof Mob mob) WorldBackpacks.drop(mob, source);
        if (entity instanceof ServerPlayer player) BackpackEquipment.drop(player);
    }

    public static void reload(MinecraftServer server) {
        ToolRules.reload(server);
        RecipeBrowserServer.reload(server);
    }

    public static void stop(MinecraftServer server) {
        BackpackAdmin.stop(server);
        BackpackRuntime.stop(server);
        ToolRules.stop(server);
        RecipeBrowserServer.stop(server);
    }
}
