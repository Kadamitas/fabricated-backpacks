package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.kadamitas.fabricatedbackpacks.item.BackpackVisuals;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraftforge.common.capabilities.AutoRegisterCapability;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;

/** Store the live stack until the entity is saved. The public appearance is always derived. */
@AutoRegisterCapability
final class PlayerBackpackData implements ICapabilitySerializable<CompoundTag> {
    private static final Capability<PlayerBackpackData> TYPE = CapabilityManager.get(new CapabilityToken<>() {});
    private LazyOptional<PlayerBackpackData> view = LazyOptional.of(() -> this);
    ItemStack equipped = ItemStack.EMPTY;
    ItemStack visual = ItemStack.EMPTY;
    CustomData settings = CustomData.EMPTY;

    static PlayerBackpackData of(Player player) {
        return player.getCapability(TYPE).orElseThrow(() -> new IllegalStateException("Missing backpack player capability"));
    }

    static void copy(Player original, Player replacement) {
        // Forge can invalidate the old player before the clone event. Reopen it only for the copy.
        boolean revive = !original.getCapability(TYPE).isPresent();
        if (revive) original.reviveCaps();
        try {
            var before = of(original);
            var after = of(replacement);
            after.settings = before.settings;
            // Shared death handling has already dropped and cleared equipment when keepInventory is off.
            after.equipped = before.equipped.copy();
            after.visual = BackpackVisuals.snapshot(after.equipped);
        } finally {
            if (revive) original.invalidateCaps();
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability != TYPE) return LazyOptional.empty();
        if (!view.isPresent()) view = LazyOptional.of(() -> this);
        return view.cast();
    }

    void invalidate() { view.invalidate(); }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (!equipped.isEmpty()) {
            tag.store("equipped_backpack", ItemStack.OPTIONAL_CODEC, registries.createSerializationContext(NbtOps.INSTANCE), equipped);
        }
        if (!settings.isEmpty()) tag.put("player_settings", settings.copyTag());
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        equipped = tag.read("equipped_backpack", ItemStack.OPTIONAL_CODEC, registries.createSerializationContext(NbtOps.INSTANCE))
                .orElse(ItemStack.EMPTY);
        visual = BackpackVisuals.snapshot(equipped);
        settings = CustomData.of(tag.getCompoundOrEmpty("player_settings"));
    }
}
