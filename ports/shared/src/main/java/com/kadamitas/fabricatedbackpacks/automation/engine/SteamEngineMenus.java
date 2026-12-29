package com.kadamitas.fabricatedbackpacks.automation.engine;

import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class SteamEngineMenus {
    public static final MenuBinding<SteamEngineMenu, BlockPos> STEAM_ENGINE = MenuBinding.define(
            "steam_engine", SteamEngineMenu::new, BlockPos.STREAM_CODEC);
    public static final MenuBinding<SteamEngineSideMenu, BlockPos> SIDES = MenuBinding.define(
            "steam_engine_sides", SteamEngineSideMenu::new, BlockPos.STREAM_CODEC);

    private SteamEngineMenus() { }
    public static void register() {
        STEAM_ENGINE.register();
        SIDES.register();
    }

    public static boolean open(ServerPlayer player, SteamEngineBlockEntity engine) {
        return engine.stillValid(player) && STEAM_ENGINE.open(player, engine.getBlockPos(), engine);
    }
    public static boolean openSides(ServerPlayer player, SteamEngineBlockEntity engine, Direction face) {
        if (face == null || !engine.stillValid(player)) return false;
        Component title = engine.hasCustomName() ? engine.getName() : Component.translatable("screen.fabricated_backpacks.steam_engine_sides");
        return SIDES.open(player, engine.getBlockPos(), title,
                (id, inventory, viewer) -> new SteamEngineSideMenu(id, inventory, engine, face));
    }
}
