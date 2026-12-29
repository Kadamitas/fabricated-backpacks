package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.kadamitas.fabricatedbackpacks.platform.network.PayloadTypeRegistry;
import com.kadamitas.fabricatedbackpacks.platform.network.PlayerLookup;
import com.kadamitas.fabricatedbackpacks.platform.network.ServerPlayNetworking;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "fabricated_backpacks")
public final class Attachments {
    private static final String CHECKED = "fabricated_backpacks:spawn_checked";
    private static final String PENDING = "fabricated_backpacks:pending_spawn_difficulty";

    private Attachments() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(EquipmentSync.TYPE, EquipmentSync.STREAM_CODEC);
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<net.minecraft.world.entity.Entity> event) {
        if (!(event.getObject() instanceof Player)) return;
        var data = new PlayerBackpackData();
        event.addCapability(BackpackRegistry.id("player_data"), data);
        event.addListener(data::invalidate);
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        PlayerBackpackData.copy(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) { sendOwner(event.getEntity()); }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) { sendOwner(event.getEntity()); }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) { sendOwner(event.getEntity()); }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer wearer) {
            sendVisual(observer, wearer);
        }
    }

    private static void sendOwner(Player player) {
        if (player instanceof ServerPlayer owner) {
            ServerPlayNetworking.send(owner, new EquipmentSync(owner.getId(), true, getEquipped(owner).copy()));
        }
    }

    private static void sendVisual(ServerPlayer observer, ServerPlayer wearer) {
        if (observer != wearer) {
            ServerPlayNetworking.send(observer, new EquipmentSync(wearer.getId(), false, getVisual(wearer).copy()));
        }
    }

    public static ItemStack getEquipped(Player player) { return PlayerBackpackData.of(player).equipped; }

    public static void setEquipped(Player player, ItemStack stack) {
        PlayerBackpackData.of(player).equipped = stack;
        sendOwner(player);
    }

    public static ItemStack getVisual(Player player) { return PlayerBackpackData.of(player).visual; }

    public static void setVisual(Player player, ItemStack visual) {
        PlayerBackpackData.of(player).visual = visual;
        if (player instanceof ServerPlayer wearer) {
            for (ServerPlayer observer : PlayerLookup.tracking(wearer)) sendVisual(observer, wearer);
        }
    }

    public static CustomData getSettings(ServerPlayer player) { return PlayerBackpackData.of(player).settings; }
    public static void setSettings(ServerPlayer player, CustomData settings) { PlayerBackpackData.of(player).settings = settings; }

    public static boolean spawnChecked(Mob mob) { return mob.getPersistentData().getBoolean(CHECKED); }
    public static void markSpawnChecked(Mob mob) { mob.getPersistentData().putBoolean(CHECKED, true); }
    public static Float pendingDifficulty(Mob mob) { return mob.getPersistentData().contains(PENDING) ? mob.getPersistentData().getFloat(PENDING) : null; }
    public static void setPendingDifficulty(Mob mob, float difficulty) { mob.getPersistentData().putFloat(PENDING, difficulty); }
    public static void clearPendingDifficulty(Mob mob) { mob.getPersistentData().remove(PENDING); }
}
