package com.kadamitas.fabricatedbackpacks.equipment;

import com.kadamitas.fabricatedbackpacks.platform.attachment.Attachments;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/** One native backpack slot, independent of the player's armor and hands. */
public final class BackpackEquipment {
    private record Live(ItemStack attachment, BagInventory inventory) {}
    private static final java.util.Map<Player, Live> LIVE = new java.util.WeakHashMap<>();
    private BackpackEquipment() {}
    public static ItemStack get(Player player) { return Attachments.getEquipped(player); }
    public static ItemStack visual(Player player) { return Attachments.getVisual(player); }
    public static void synchronizeVisual(Player player) {
        ItemStack visual = com.kadamitas.fabricatedbackpacks.item.BackpackVisuals.snapshot(get(player));
        if (!ItemStack.matches(visual(player), visual)) Attachments.setVisual(player, visual);
    }
    public static java.util.Optional<BagInventory> inventory(Player player) {
        ItemStack attached = get(player);
        if (!BackpackRegistry.isBackpack(attached)) { LIVE.remove(player); return java.util.Optional.empty(); }
        Live live = LIVE.get(player);
        if (live == null || live.attachment() != attached) {
            live = new Live(attached, BagInventory.of(attached));
            LIVE.put(player, live);
        }
        return java.util.Optional.of(live.inventory());
    }
    public static boolean isCurrent(Player player, BagInventory inventory) {
        Live live = LIVE.get(player);
        return live != null && live.attachment() == get(player) && live.inventory() == inventory;
    }
    public static boolean setFromInventory(Player player, BagInventory inventory) {
        if (!isCurrent(player, inventory)) return false;
        ItemStack published = inventory.stack().copy();
        Attachments.setEquipped(player, published);
        LIVE.put(player, new Live(published, inventory));
        synchronizeVisual(player);
        return true;
    }
    public static void set(Player player, ItemStack stack) {
        if (!stack.isEmpty() && (!BackpackRegistry.isBackpack(stack) || stack.getCount() != 1)) throw new IllegalArgumentException("Invalid backpack equipment");
        Attachments.setEquipped(player, stack.copy());
        LIVE.remove(player);
        synchronizeVisual(player);
    }
    public static void drop(ServerPlayer player) {
        if (player.level().getGameRules().get(GameRules.KEEP_INVENTORY)) return;
        ItemStack equipped = get(player);
        if (equipped.isEmpty()) return;
        set(player, ItemStack.EMPTY);
        if (!net.minecraft.world.item.enchantment.EnchantmentHelper.has(equipped,
                net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
            player.drop(equipped.copy(), true, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }
}
