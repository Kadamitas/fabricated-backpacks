package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Objects;

@EventBusSubscriber(modid = "fabricated_backpacks")
public final class Attachments {
    private static final AttachmentType<ItemStack> EQUIPPED = AttachmentType.builder(() -> ItemStack.EMPTY)
            .serialize(ItemStack.OPTIONAL_CODEC.fieldOf("stack")).copyOnDeath()
            .sync((holder, recipient) -> holder == recipient, ItemStack.OPTIONAL_STREAM_CODEC).build();
    // Rebuilt from the equipped bag at login and respawn. Only the public projection goes to observers.
    private static final AttachmentType<ItemStack> VISUAL = AttachmentType.builder(() -> ItemStack.EMPTY)
            .sync(ItemStack.OPTIONAL_STREAM_CODEC).build();
    private static final AttachmentType<CustomData> SETTINGS = AttachmentType.builder(() -> CustomData.EMPTY)
            .serialize(CustomData.CODEC.fieldOf("settings")).copyOnDeath().build();
    private static final AttachmentType<Boolean> SPAWN_CHECKED = AttachmentType.builder(() -> false)
            .serialize(Codec.BOOL.fieldOf("checked")).build();
    private static final AttachmentType<Float> PENDING = AttachmentType.builder(() -> 0F)
            .serialize(Codec.floatRange(0, 100).fieldOf("difficulty")).build();

    private Attachments() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, registry -> {
            registry.register(id("equipped_backpack"), EQUIPPED);
            registry.register(id("equipped_visual"), VISUAL);
            registry.register(id("player_settings"), SETTINGS);
            registry.register(id("spawn_checked"), SPAWN_CHECKED);
            registry.register(id("pending_spawn_difficulty"), PENDING);
        });
    }

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("fabricated_backpacks", path); }

    public static ItemStack getEquipped(Player player) {
        return Objects.requireNonNullElse(player.getExistingDataOrNull(EQUIPPED), ItemStack.EMPTY);
    }

    public static void setEquipped(Player player, ItemStack stack) { player.setData(EQUIPPED, stack); }

    public static ItemStack getVisual(Player player) {
        return Objects.requireNonNullElse(player.getExistingDataOrNull(VISUAL), ItemStack.EMPTY);
    }

    public static void setVisual(Player player, ItemStack visual) { player.setData(VISUAL, visual); }

    public static CustomData getSettings(ServerPlayer player) {
        return Objects.requireNonNullElse(player.getExistingDataOrNull(SETTINGS), CustomData.EMPTY);
    }

    public static void setSettings(ServerPlayer player, CustomData settings) { player.setData(SETTINGS, settings); }

    public static boolean spawnChecked(Mob mob) { return Boolean.TRUE.equals(mob.getExistingDataOrNull(SPAWN_CHECKED)); }
    public static void markSpawnChecked(Mob mob) { mob.setData(SPAWN_CHECKED, true); }
    public static Float pendingDifficulty(Mob mob) { return mob.getExistingDataOrNull(PENDING); }
    public static void setPendingDifficulty(Mob mob, float difficulty) { mob.setData(PENDING, difficulty); }
    public static void clearPendingDifficulty(Mob mob) { mob.removeData(PENDING); }
}
