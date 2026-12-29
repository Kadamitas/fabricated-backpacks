package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelBakery;

public final class AutomationRendering {
    private AutomationRendering() {}

    public static BlockEntityRendererProvider<SteamEngineBlockEntity, SteamEngineRenderer.State> renderer() {
        return SteamEngineRenderer::new;
    }

    public static void wrapConduits(ModelBakery.BakingResult models) {
        for (var state : AutomationRegistry.CONDUIT_BUNDLE.getStateDefinition().getPossibleStates()) {
            models.blockStateModels().put(state, new ConduitBlockModel(models.getBlockStateModel(state)));
        }
    }
}
