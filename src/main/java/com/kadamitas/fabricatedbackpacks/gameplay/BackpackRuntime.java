package com.kadamitas.fabricatedbackpacks.gameplay;

import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.equipment.BackpackEquipment;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import com.kadamitas.fabricatedbackpacks.upgrade.UpgradeEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BackpackRuntime {
    private static final Map<MinecraftServer, Map<ItemStack, BagInventory>> LIVE = new IdentityHashMap<>();
    private BackpackRuntime() {}
    public static void stop(MinecraftServer server) {
        LIVE.remove(server);
        BackpackTraversal.stop(server);
        BackpackIdentities.stop(server);
        UpgradeEngine.stopAll(server);
    }

    public static void attackBlock(Player player, InteractionHand hand, BlockPos pos) {
        if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND) return;
        var state = serverPlayer.level().getBlockState(pos);
        for (BagInventory bag : carried(serverPlayer)) if (UpgradeEngine.blockAttack(bag, serverPlayer, state, false)) break;
    }

    public static void attackEntity(Player player, Entity entity) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(entity instanceof LivingEntity target)) return;
        for (BagInventory bag : carried(serverPlayer)) if (UpgradeEngine.entityAttack(bag, serverPlayer, target, false)) break;
    }

    public static void pickBlock(ServerPlayer player, BlockPos pos, BlockState state) {
        ItemStack desired = state.getCloneItemStack(player.level(), pos, false);
        for (BagInventory bag : carried(player)) if (UpgradeEngine.pickBlock(bag, player, desired)) break;
    }

    private static BagInventory handle(ServerPlayer player, ItemStack stack) {
        Map<ItemStack, BagInventory> live = LIVE.computeIfAbsent(player.level().getServer(), ignored -> new IdentityHashMap<>());
        if (player.containerMenu instanceof com.kadamitas.fabricatedbackpacks.menu.BackpackSessionMenu menu
                && menu.backpack().stack() == stack) {
            // Inventory sessions retain their actual physical source. Equal UUIDs
            // on two independent stacks must not redirect one lease to the other.
            live.put(stack, menu.backpack());
            return menu.backpack();
        }
        BagInventory current = BagInventory.of(stack);
        // This map keeps active handles alive; BagInventory.of is the single source of handle identity.
        live.put(stack, current);
        return current;
    }
    public static List<BagInventory> carried(ServerPlayer player) {
        return roots(player, !com.kadamitas.fabricatedbackpacks.config.BackpackConfig.get().storage().onlyWornUpgrades());
    }
    /** Physical roots are still archived when inventory-bag automation is disabled. */
    public static List<BagInventory> physicalCarried(ServerPlayer player) { return roots(player, true); }
    private static List<BagInventory> roots(ServerPlayer player, boolean includeInventory) {
        List<BagInventory> result = new ArrayList<>();
        Set<ItemStack> physical = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        BackpackEquipment.inventory(player).ifPresent(bag -> {
            result.add(bag);
            physical.add(bag.stack());
            physical.add(BackpackEquipment.get(player));
            LIVE.computeIfAbsent(player.level().getServer(), ignored -> new IdentityHashMap<>()).put(bag.stack(), bag);
        });
        if (!includeInventory) return result;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (BackpackRegistry.isBackpack(stack) && physical.add(stack)) result.add(handle(player, stack));
        }
        return result;
    }
    public static void tick(MinecraftServer server) {
        Set<ItemStack> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !player.isSpectator()) {
                com.kadamitas.fabricatedbackpacks.config.BurdenRuntime.tick(player);
                for (BagInventory bag : carried(player)) {
                    seen.add(bag.stack());
                    var before = bag.stack().getComponentsPatch();
                    BackpackTraversal.tick(bag, player.level(), player.blockPosition(), player);
                    if (!before.equals(bag.stack().getComponentsPatch()) && BackpackEquipment.isCurrent(player, bag)) {
                        BackpackEquipment.setFromInventory(player, bag);
                    }
                }
            }
            if (server.getTickCount() % 20 == 0) for (BagInventory bag : physicalCarried(player)) {
                seen.add(bag.stack());
                archiveTree(bag, player.level(), player);
            }
        }
        LIVE.computeIfAbsent(server, ignored -> new IdentityHashMap<>()).keySet().removeIf(stack -> !seen.contains(stack));
        UpgradeEngine.endServerTick(server);
    }
    public static void archiveTree(BagInventory bag, net.minecraft.server.level.ServerLevel level, ServerPlayer owner) {
        for (var child : BackpackTraversal.children(bag))
            com.kadamitas.fabricatedbackpacks.admin.BackpackArchives.record(level, child.inventory(), owner);
        com.kadamitas.fabricatedbackpacks.admin.BackpackArchives.record(level, bag, owner);
    }
    public static void pickup(ItemEntity item, ServerPlayer player) {
        for (BagInventory bag : carried(player)) {
            if (item.isRemoved() || item.getItem().isEmpty()) return;
            UpgradeEngine.pickup(bag, item, player);
            if (BackpackEquipment.isCurrent(player, bag)) BackpackEquipment.setFromInventory(player, bag);
        }
    }
    public static boolean everlasting(ItemStack stack) {
        return BackpackRegistry.isBackpack(stack) && stack.getOrDefault(BagComponents.UPGRADES, InventorySnapshot.EMPTY).items().stream()
                .anyMatch(item -> BackpackRegistry.kind(item).orElse(null) == UpgradeKind.EVERLASTING);
    }
    public static void protectDropped(ItemEntity entity) {
        BackpackIdentities.tickDropped(entity);
        if (!everlasting(entity.getItem())) return;
        entity.setUnlimitedLifetime();
        if (entity.getY() < entity.level().getMinY() + 2) {
            int safeY = entity.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    entity.blockPosition().getX(), entity.blockPosition().getZ());
            entity.setPos(entity.getX(), Math.max(safeY + 1, entity.level().getMinY() + 4), entity.getZ());
            entity.setDeltaMovement(Vec3.ZERO);
        } else if (entity.isInWater() || entity.isInLava()) {
            Vec3 velocity = entity.getDeltaMovement();
            entity.setDeltaMovement(velocity.x * 0.9, Math.max(velocity.y, 0.09), velocity.z * 0.9);
        }
    }
}
