package com.kadamitas.fabricatedbackpacks.platform;

import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;

public final class MenuPlatform {
    private MenuPlatform() { }

    public static <M extends AbstractContainerMenu, D> MenuType<M> create(MenuBinding.Factory<M, D> factory,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        return IForgeMenuType.create((id, inventory, buffer) -> factory.create(id, inventory,
                codec.decode(new RegistryFriendlyByteBuf(buffer, inventory.player.registryAccess()))));
    }

    public static <D> boolean open(ServerPlayer player, MenuProvider provider, D data,
            StreamCodec<? super RegistryFriendlyByteBuf, D> codec) {
        var previous = player.containerMenu;
        player.openMenu(provider, buffer -> codec.encode(new RegistryFriendlyByteBuf(buffer, player.registryAccess()), data));
        return player.containerMenu != previous && player.containerMenu != player.inventoryMenu;
    }
}
