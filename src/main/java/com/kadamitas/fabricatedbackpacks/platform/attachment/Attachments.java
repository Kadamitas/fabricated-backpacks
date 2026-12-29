package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Fabric owns persistence and copy-on-death. Only the visual projection is public. */
public final class Attachments {
    private static final AttachmentType<ItemStack> EQUIPPED = AttachmentRegistry.create(BackpackRegistry.id("equipped_backpack"),
            builder -> builder.initializer(() -> ItemStack.EMPTY).persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));
    private static final AttachmentType<ItemStack> VISUAL = AttachmentRegistry.create(BackpackRegistry.id("equipped_visual"),
            builder -> builder.initializer(() -> ItemStack.EMPTY).copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));
    private static final AttachmentType<CustomData> PLAYER_SETTINGS = AttachmentRegistry.create(BackpackRegistry.id("player_settings"),
            builder -> builder.initializer(() -> CustomData.EMPTY).persistent(CustomData.CODEC).copyOnDeath());
    private static final AttachmentType<Boolean> SPAWN_CHECKED = AttachmentRegistry.create(BackpackRegistry.id("spawn_checked"),
            builder -> builder.persistent(Codec.BOOL));
    private static final AttachmentType<Float> PENDING_DIFFICULTY = AttachmentRegistry.create(BackpackRegistry.id("pending_spawn_difficulty"),
            builder -> builder.persistent(Codec.floatRange(0, 100)));

    private Attachments() { }
    public static void initialize() { }

    public static ItemStack getEquipped(Player player) { return player.getAttachedOrElse(EQUIPPED, ItemStack.EMPTY); }
    public static void setEquipped(Player player, ItemStack stack) { player.setAttached(EQUIPPED, stack); }
    public static ItemStack getVisual(Player player) { return player.getAttachedOrElse(VISUAL, ItemStack.EMPTY); }
    public static void setVisual(Player player, ItemStack stack) { player.setAttached(VISUAL, stack); }
    public static CustomData getSettings(ServerPlayer player) { return player.getAttachedOrElse(PLAYER_SETTINGS, CustomData.EMPTY); }
    public static void setSettings(ServerPlayer player, CustomData settings) { player.setAttached(PLAYER_SETTINGS, settings); }
    public static boolean spawnChecked(Mob mob) { return mob.getAttachedOrElse(SPAWN_CHECKED, false); }
    public static void markSpawnChecked(Mob mob) { mob.setAttached(SPAWN_CHECKED, true); }
    public static Float pendingDifficulty(Mob mob) { return mob.getAttached(PENDING_DIFFICULTY); }
    public static void setPendingDifficulty(Mob mob, float difficulty) { mob.setAttached(PENDING_DIFFICULTY, difficulty); }
    public static void clearPendingDifficulty(Mob mob) { mob.removeAttached(PENDING_DIFFICULTY); }
}
