package com.kadamitas.fabricatedbackpacks.platform.attachment;

import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

record EquipmentSync(int entityId, boolean owner, ItemStack stack) implements CustomPacketPayload {
    static final Type<EquipmentSync> TYPE = new Type<>(BackpackRegistry.id("equipment_sync"));
    static final StreamCodec<RegistryFriendlyByteBuf, EquipmentSync> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EquipmentSync::entityId, ByteBufCodecs.BOOL, EquipmentSync::owner,
            ItemStack.OPTIONAL_STREAM_CODEC, EquipmentSync::stack, EquipmentSync::new);
    @Override public Type<EquipmentSync> type() { return TYPE; }
}
