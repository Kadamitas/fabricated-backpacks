package com.kadamitas.fabricatedbackpacks.menu;

import com.kadamitas.fabricatedbackpacks.platform.MenuPlatform;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.inventory.MenuType;

/** One opening codec per menu, used by both the client constructor and the server sender. */
public record MenuBinding<M extends AbstractContainerMenu, D>(ResourceLocation id, MenuType<M> type,
        StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
    @FunctionalInterface public interface Factory<M, D> {
        M create(int id, Inventory inventory, D data);
    }

    public static <M extends AbstractContainerMenu, D> MenuBinding<M, D> define(
            String path, Factory<M, D> factory, StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return new MenuBinding<>(BackpackRegistry.id(path), MenuPlatform.create(factory, codec), codec);
    }

    // NeoForge builds the client screen registry before opening the server menu registry.
    public void register() {
        Registry.register(BuiltInRegistries.MENU, id, type);
    }

    public boolean open(ServerPlayer player, D data, MenuProvider provider) {
        return MenuPlatform.open(player, provider, data, codec);
    }

    public boolean open(ServerPlayer player, D data, Component title, MenuConstructor constructor) {
        return open(player, data, new SimpleMenuProvider(constructor, title));
    }
}
