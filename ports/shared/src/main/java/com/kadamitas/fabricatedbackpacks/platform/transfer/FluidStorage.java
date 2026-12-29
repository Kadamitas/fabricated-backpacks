package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.function.Function;

public final class FluidStorage {
    public static final BlockLookup<Storage<FluidVariant>> SIDED = new BlockLookup<>();
    public static final ItemLookup<Storage<FluidVariant>> ITEM = new ItemLookup<>();

    private FluidStorage() {}

    static {
        ITEM.registerForItems((stack, context) -> new EmptyItemFluidStorage(context, fluid -> {
            var key = fluid.getFluid().getBucket();
            if (key == null) return ItemVariant.blank();
            var item = BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR);
            return item instanceof BucketItem bucket && bucket.getContent() == fluid.getFluid()
                    ? ItemVariant.of(item) : ItemVariant.blank();
        }, FluidConstants.BUCKET), Items.BUCKET);
        ITEM.registerForItems((stack, context) -> new FullItemFluidStorage(context, Items.BUCKET,
                FluidVariant.of(((BucketItem) stack.getItem()).getContent()), FluidConstants.BUCKET),
                Items.WATER_BUCKET, Items.LAVA_BUCKET);
        ITEM.registerForItems((stack, context) -> new PotionContents(Potions.WATER).equals(stack.get(DataComponents.POTION_CONTENTS))
                ? new FullItemFluidStorage(context, Items.GLASS_BOTTLE, FluidVariant.of(Fluids.WATER), FluidConstants.BOTTLE)
                : null, Items.POTION);
        ITEM.registerForItems((stack, context) -> waterBottle(context), Items.GLASS_BOTTLE);
    }

    private static Storage<FluidVariant> waterBottle(ContainerItemContext context) {
        return new EmptyItemFluidStorage(context, empty -> {
            var water = new ItemStack(Items.POTION);
            water.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
            return ItemVariant.of(water);
        }, Fluids.WATER, FluidConstants.BOTTLE);
    }

    @FunctionalInterface
    public interface ContainerRegistration {
        void register(Function<ContainerItemContext, Storage<FluidVariant>> provider);
    }

    /** Keep vanilla bottle filling when the mod adds its experience recipe. */
    public static ContainerRegistration combinedItemApiProvider(Item item) {
        return provider -> ITEM.registerForItems((stack, context) -> {
            var extended = provider.apply(context);
            return item == Items.GLASS_BOTTLE ? new CombinedStorage<>(List.of(waterBottle(context), extended)) : extended;
        }, item);
    }
}
