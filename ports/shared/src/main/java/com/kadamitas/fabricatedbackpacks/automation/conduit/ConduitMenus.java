package com.kadamitas.fabricatedbackpacks.automation.conduit;

import com.kadamitas.fabricatedbackpacks.platform.network.PayloadTypeRegistry;
import com.kadamitas.fabricatedbackpacks.platform.network.ServerPlayNetworking;

import com.kadamitas.fabricatedbackpacks.menu.MenuBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class ConduitMenus {
    public static final MenuBinding<ConduitMenu, BlockPos> CONDUIT = MenuBinding.define(
            "conduit", ConduitMenu::new, BlockPos.STREAM_CODEC);
    private ConduitMenus() {}
    public static void register() {
        CONDUIT.register();
    }

    public static void initializeNetwork() {
        PayloadTypeRegistry.playC2S().register(ConduitFilterAction.TYPE, ConduitFilterAction.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ConduitFilterState.TYPE, ConduitFilterState.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ConduitFilterAction.TYPE, (action, context) ->
                context.server().execute(() -> {
                    ServerPlayer player = context.player();
                    if (player.containerMenu instanceof ConduitMenu menu) menu.applyFilterAction(player, action);
                }));
    }
    public static void open(ServerPlayer player, ConduitBundleBlockEntity bundle, Direction face) {
        if (!bundle.stillValid(player)) return;
        CONDUIT.open(player, bundle.getBlockPos(), Component.translatable("screen.fabricated_backpacks.conduit"),
                (id, inventory, viewer) -> new ConduitMenu(id, inventory, bundle, face));
    }
}
