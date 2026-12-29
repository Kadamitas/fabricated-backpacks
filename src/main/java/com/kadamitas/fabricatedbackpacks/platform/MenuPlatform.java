package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class MenuPlatform {
    private MenuPlatform() { }

    public static <M extends AbstractContainerMenu, D> MenuType<M> create(MenuBinding.Factory<M, D> factory,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return new ExtendedMenuType<>(factory::create, codec);
    }

    public static <D> boolean open(ServerPlayer player, MenuProvider provider, D data,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return player.openMenu(new ExtendedMenuProvider<D>() {
            @Override public D getScreenOpeningData(ServerPlayer viewer) { return data; }
            @Override public Component getDisplayName() { return provider.getDisplayName(); }
            @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player viewer) {
                return provider.createMenu(id, inventory, viewer);
            }
        }).isPresent();
    }
}
