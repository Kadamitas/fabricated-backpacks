package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;

public final class MenuPlatform {
    private MenuPlatform() { }

    public static <M extends AbstractContainerMenu, D> MenuType<M> create(MenuBinding.Factory<M, D> factory,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return IMenuTypeExtension.create((id, inventory, buffer) -> factory.create(id, inventory, codec.decode(buffer)));
    }

    public static <D> boolean open(ServerPlayer player, MenuProvider provider, D data,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return player.openMenu(new MenuProvider() {
            @Override public Component getDisplayName() { return provider.getDisplayName(); }
            @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player viewer) {
                return provider.createMenu(id, inventory, viewer);
            }
            @Override public void writeClientSideData(ServerPlayer viewer, AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                codec.encode(buffer, data);
            }
        }).isPresent();
    }
}
