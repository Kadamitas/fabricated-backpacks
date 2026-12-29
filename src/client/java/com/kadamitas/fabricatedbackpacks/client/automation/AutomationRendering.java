package com.kadamitas.fabricatedbackpacks.client.automation;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;

/** Original native chunk models, moving engine geometry and server-backed menus. */
public final class AutomationRendering {
    private static boolean initialized;
    private AutomationRendering() {}
    public static BlockEntityRendererProvider<SteamEngineBlockEntity, SteamEngineRenderer.State> renderer() {
        return SteamEngineRenderer::new;
    }

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) ->
                context.state().is(AutomationRegistry.CONDUIT_BUNDLE) ? new ConduitBlockModel(model, context.baker()) : model));
    }
}
