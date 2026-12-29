package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.platform.bridge.ExternalStorage;
import com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Arrays;
import java.util.function.Function;

import static com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots.bounded;

/** Native handlers operate in the caller's transaction, including nested conduit routes. */
public final class NativeTransfers {
    private static final Conversion<ItemVariant, ItemResource> ITEMS = new Conversion<>(1, ItemResource.EMPTY,
            value -> ItemResource.of(value.getItem(), value.getComponentsPatch()),
            item -> ItemVariant.of(item.getItem(), item.getComponentsPatch()));
    private static final Conversion<FluidVariant, FluidResource> FLUIDS = new Conversion<>(FluidAmount.DROPLETS_PER_MB,
            FluidResource.EMPTY, value -> FluidResource.of(value.getFluid(), value.getComponentsPatch()),
            fluid -> fluid.isEmpty() ? FluidVariant.blank() : FluidVariant.of(fluid.getFluid(), fluid.getComponentsPatch()));

    private NativeTransfers() {}

    public static void initialize() {
        ItemStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                ITEMS.wrap(Capabilities.Item.BLOCK.getCapability(level, pos, state, entity, side)));
        FluidStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                FLUIDS.wrap(Capabilities.Fluid.BLOCK.getCapability(level, pos, state, entity, side)));
        EnergyStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                energy(Capabilities.Energy.BLOCK.getCapability(level, pos, state, entity, side)));
        ItemStorage.ITEM.setFallback((stack, context) ->
                ITEMS.wrap(Capabilities.Item.ITEM.getCapability(stack, access(context))));
        FluidStorage.ITEM.setFallback((stack, context) ->
                FLUIDS.wrap(Capabilities.Fluid.ITEM.getCapability(stack, access(context))));
        EnergyStorage.ITEM.setFallback((stack, context) ->
                energy(Capabilities.Energy.ITEM.getCapability(stack, access(context))));
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        register(event, BackpackRegistry.BLOCK_ENTITY);
        register(event, AutomationRegistry.CONDUIT_BUNDLE_ENTITY);
        register(event, AutomationRegistry.STEAM_ENGINE_ENTITY);
        Item[] backpacks = Arrays.stream(BackpackTier.values()).map(BackpackRegistry::item).toArray(Item[]::new);
        event.registerItem(Capabilities.Item.ITEM, (stack, access) ->
                ITEMS.expose(ItemStorage.ITEM.local(stack, context(access))), backpacks);
        event.registerItem(Capabilities.Fluid.ITEM, (stack, access) ->
                FLUIDS.expose(FluidStorage.ITEM.local(stack, context(access))), backpacks);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) ->
                expose(EnergyStorage.ITEM.local(stack, context(access))), backpacks);
    }

    private static void register(RegisterCapabilitiesEvent event, BlockEntityType<?> type) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, type, (entity, side) -> ITEMS.expose(ItemStorage.SIDED.local(entity, side)));
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, (entity, side) -> FLUIDS.expose(FluidStorage.SIDED.local(entity, side)));
        event.registerBlockEntity(Capabilities.Energy.BLOCK, type, (entity, side) -> expose(EnergyStorage.SIDED.local(entity, side)));
    }

    private record Conversion<T extends TransferVariant<?>, N extends Resource>(
            int scale, N empty, Function<T, N> toNative, Function<N, T> fromNative) {
        ResourceHandler<N> expose(Storage<T> storage) {
            if (storage == null) return null;
            var slots = new NativeSlots<>(storage);
            return new ResourceHandler<>() {
                @Override public int size() { return slots.size(); }
                @Override public N getResource(int index) {
                    var view = slots.view(index);
                    return view == null || view.getAmount() < scale || view.isResourceBlank() ? empty : toNative.apply(view.getResource());
                }
                @Override public long getAmountAsLong(int index) {
                    var view = slots.view(index);
                    return view == null ? 0 : view.getAmount() / scale;
                }
                @Override public long getCapacityAsLong(int index, N resource) { return slots.capacity(index) / scale; }
                @Override public boolean isValid(int index, N resource) { return index >= 0 && index < size() && storage.supportsInsertion(); }
                @Override public int insert(int index, N resource, int amount, TransactionContext tx) {
                    TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
                    T value = fromNative.apply(resource);
                    return NativeSlots.whole(amount, scale, () -> tx, (max, nested) -> slots.insert(index, value, max, nested));
                }
                @Override public int extract(int index, N resource, int amount, TransactionContext tx) {
                    TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
                    T value = fromNative.apply(resource);
                    return NativeSlots.whole(amount, scale, () -> tx, (max, nested) -> slots.extract(index, value, max, nested));
                }
                @Override public int insert(N resource, int amount, TransactionContext tx) {
                    TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
                    T value = fromNative.apply(resource);
                    return NativeSlots.whole(amount, scale, () -> tx, (max, nested) -> storage.insert(value, max, nested));
                }
                @Override public int extract(N resource, int amount, TransactionContext tx) {
                    TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
                    T value = fromNative.apply(resource);
                    return NativeSlots.whole(amount, scale, () -> tx, (max, nested) -> storage.extract(value, max, nested));
                }
            };
        }

        private long localAmount(long count) { return Math.min(count, Long.MAX_VALUE / scale) * scale; }

        Storage<T> wrap(ResourceHandler<N> handler) {
            if (handler == null) return null;
            return new ExternalStorage<>() {
                @Override public int getSlotCount() { return handler.size(); }
                @Override public SingleSlotStorage<T> getSlot(int index) {
                    return new Slot<>() {
                        @Override public T getResource() { return fromNative.apply(handler.getResource(index)); }
                        @Override public long getAmount() { return localAmount(handler.getAmountAsLong(index)); }
                        @Override public long getCapacity() { return localAmount(handler.getCapacityAsLong(index, handler.getResource(index))); }
                        @Override public long insert(T value, long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                            return localAmount(handler.insert(index, toNative.apply(value), bounded(maximum / scale), tx.nativeContext()));
                        }
                        @Override public long extract(T value, long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                            return localAmount(handler.extract(index, toNative.apply(value), bounded(maximum / scale), tx.nativeContext()));
                        }
                    };
                }
            };
        }
    }

    private static ContainerItemContext context(ItemAccess access) {
        return ContainerItemContext.ofSingleSlot(new ExternalStorage.Slot<ItemVariant>() {
            @Override public ItemVariant getResource() { return ITEMS.fromNative.apply(access.getResource()); }
            @Override public long getAmount() { return access.getAmount(); }
            @Override public long getCapacity() { return 1; }
            @Override public long insert(ItemVariant value, long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                return access.insert(ITEMS.toNative.apply(value), bounded(maximum), tx.nativeContext());
            }
            @Override public long extract(ItemVariant value, long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                return access.extract(ITEMS.toNative.apply(value), bounded(maximum), tx.nativeContext());
            }
        });
    }

    private static ItemAccess access(ContainerItemContext context) {
        return new ItemAccess() {
            @Override public ItemResource getResource() { return ITEMS.toNative.apply(context.getItemVariant()); }
            @Override public int getAmount() { return bounded(context.getMainSlot().getAmount()); }
            @Override public int insert(ItemResource resource, int amount, TransactionContext tx) {
                return bounded(context.insert(ITEMS.fromNative.apply(resource), amount, () -> tx));
            }
            @Override public int extract(ItemResource resource, int amount, TransactionContext tx) {
                return bounded(context.getMainSlot().extract(ITEMS.fromNative.apply(resource), amount, () -> tx));
            }
        };
    }

    private static EnergyHandler expose(EnergyStorage storage) {
        if (storage == null) return null;
        return new EnergyHandler() {
            @Override public long getAmountAsLong() { return storage.getAmount(); }
            @Override public long getCapacityAsLong() { return storage.getCapacity(); }
            @Override public int insert(int amount, TransactionContext tx) { return bounded(storage.insert(amount, () -> tx)); }
            @Override public int extract(int amount, TransactionContext tx) { return bounded(storage.extract(amount, () -> tx)); }
        };
    }

    private static EnergyStorage energy(EnergyHandler handler) {
        if (handler == null) return null;
        return new EnergyStorage() {
            @Override public long getAmount() { return handler.getAmountAsLong(); }
            @Override public long getCapacity() { return handler.getCapacityAsLong(); }
            @Override public long insert(long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                return handler.insert(bounded(maximum), tx.nativeContext());
            }
            @Override public long extract(long maximum, com.kadamitas.fabricatedbackpacks.platform.transfer.TransactionContext tx) {
                return handler.extract(bounded(maximum), tx.nativeContext());
            }
            @Override public boolean supportsInsertion() { return canTransfer(true); }
            @Override public boolean supportsExtraction() { return canTransfer(false); }
            // These two capability hints have no transaction parameter and can run during a transfer.
            @SuppressWarnings("deprecation")
            private boolean canTransfer(boolean insert) {
                if (Transaction.getLifecycle() == Transaction.Lifecycle.CLOSING) return false;
                try (var probe = Transaction.open(Transaction.getCurrentOpenedTransaction())) {
                    return (insert ? handler.insert(1, probe) : handler.extract(1, probe)) > 0;
                }
            }
        };
    }
}
