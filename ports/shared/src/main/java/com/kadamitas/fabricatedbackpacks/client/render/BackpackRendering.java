package com.kadamitas.fabricatedbackpacks.client.render;

import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.List;

public final class BackpackRendering {
    private BackpackRendering() {}

    public static BlockEntityRendererProvider<BackpackBlockEntity, BackpackBlockRenderer.State> renderer() {
        return BackpackBlockRenderer::new;
    }

    public static void addLayer(AvatarRenderer<?> renderer, EntityRendererProvider.Context context) {
        renderer.addLayer(new BackpackRenderLayer(renderer, NativeBackpackModel.load(context.getResourceManager())));
    }

    public static Block[] blocks() {
        return Arrays.stream(BackpackTier.values()).map(BackpackRegistry::block).toArray(Block[]::new);
    }

    public static List<BlockTintSource> tints() { return List.of(new Tint(0), new Tint(1)); }

    private record Tint(int index) implements BlockTintSource {
        @Override public int color(BlockState state) { return BackpackVisualState.color(ItemStack.EMPTY, index); }
        @Override public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof BackpackBlockEntity bag
                    ? BackpackVisualState.color(bag.stack(), index) : color(state);
        }
    }

    /** Keep the extracted item model on its own avatar render state, including preview renderers. */
    public interface Equipped {
        Worn fabricatedBackpacks$worn();
        void fabricatedBackpacks$setWorn(Worn worn);
    }

    public record Worn(BackpackVisualState visual, BackpackDisplayState display) {
        public static final Worn EMPTY = new Worn(BackpackVisualState.EMPTY, null);
    }

    static BackpackVisualState visual(AvatarRenderState state) { return ((Equipped) state).fabricatedBackpacks$worn().visual(); }
    static BackpackDisplayState display(AvatarRenderState state) { return ((Equipped) state).fabricatedBackpacks$worn().display(); }

    public static void capture(Avatar avatar, AvatarRenderState state) {
        var equipped = (Equipped) state;
        ItemStack stack = avatar instanceof Player player ? BackpackEquipment.visual(player) : ItemStack.EMPTY;
        BackpackVisualState visual = BackpackVisualState.from(stack);
        if (!visual.present()) {
            equipped.fabricatedBackpacks$setWorn(Worn.EMPTY);
            return;
        }
        state.showCape = false;
        BackpackDisplayState display = new BackpackDisplayState();
        if (avatar instanceof Player player) {
            display.extract(stack, Minecraft.getInstance().getItemModelResolver(), player.level(), player, player.getId());
        }
        equipped.fabricatedBackpacks$setWorn(new Worn(visual, display));
    }
}
