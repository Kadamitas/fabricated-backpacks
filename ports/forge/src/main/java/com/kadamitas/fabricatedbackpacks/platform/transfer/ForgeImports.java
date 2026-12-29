package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.platform.bridge.ExternalStorage;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import java.util.function.Function;

import static com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots.bounded;

final class ForgeImports {
    private static final int MB = FluidAmount.DROPLETS_PER_MB;

    private ForgeImports() {}

    static void initialize() {
        ItemStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(entity, side, ForgeCapabilities.ITEM_HANDLER, Items::new));
        FluidStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(entity, side, ForgeCapabilities.FLUID_HANDLER, Fluids::new));
        EnergyStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(entity, side, ForgeCapabilities.ENERGY, Energy::new));
        ItemStorage.ITEM.setFallback((stack, context) -> item(stack, context, ForgeCapabilities.ITEM_HANDLER, Items::new));
        FluidStorage.ITEM.setFallback((stack, context) -> item(stack, context, ForgeCapabilities.FLUID_HANDLER_ITEM, Fluids::new));
        EnergyStorage.ITEM.setFallback((stack, context) -> item(stack, context, ForgeCapabilities.ENERGY, Energy::new));
    }

    @FunctionalInterface
    private interface Action<H> {
        int move(H handler, int amount, boolean simulate);
    }

    private interface Port<H> {
        H read();
        long move(int maximum, TransactionContext transaction, Action<H> action);
    }

    private static <H, S> S block(BlockEntity entity, Direction side, Capability<H> capability, Function<Port<H>, S> factory) {
        if (entity == null) return null;
        LazyOptional<H> handle = entity.getCapability(capability, side);
        H handler = handle.resolve().orElse(null);
        if (handler == null) return null;
        return factory.apply(new Port<>() {
            @Override public H read() { return handler; }
            @Override public long move(int maximum, TransactionContext tx, Action<H> action) {
                if (maximum <= 0 || !handle.isPresent() || entity.isRemoved()) return 0;
                int offered = action.move(handler, maximum, true);
                if (offered <= 0 || offered > maximum || !tx.reserve(entity)) return 0;
                // Forge handlers have no rollback API. Validate every reservation before the
                // first EXECUTE call. An aborted probe only discards its pending operation.
                tx.beforeCommit(() -> handle.isPresent() && !entity.isRemoved()
                                && action.move(handler, offered, true) == offered,
                        () -> {
                            if (action.move(handler, offered, false) != offered)
                                throw new IllegalStateException("Forge capability disagreed with its transfer simulation at " + entity.getBlockPos());
                        });
                return offered;
            }
        });
    }

    private static <H, S> S item(ItemStack stack, ContainerItemContext context, Capability<H> capability, Function<Port<H>, S> factory) {
        H initial = stack.copyWithCount(1).getCapability(capability).resolve().orElse(null);
        if (initial == null) return null;
        var original = ItemVariant.of(stack);
        return factory.apply(new Port<>() {
            @Override public H read() { return initial; }
            @Override public long move(int maximum, TransactionContext tx, Action<H> action) {
                if (maximum <= 0 || !original.equals(context.getItemVariant())) return 0;
                // Mutate an isolated one-item copy. The exchange owns inventory rollback and
                // sends a changed container to the configured output slot when applicable.
                ItemStack copy = original.toStack();
                H handler = copy.getCapability(capability).resolve().orElse(null);
                if (handler == null) return 0;
                int moved = action.move(handler, maximum, false);
                if (moved <= 0 || moved > maximum) return 0;
                ItemStack result = handler instanceof IFluidHandlerItem fluid ? fluid.getContainer() : copy;
                if (result.getCount() != 1 || original.matches(result)) return 0;
                return context.exchange(ItemVariant.of(result), 1, tx) == 1 ? moved : 0;
            }
        });
    }

    private static final class Items extends ExternalStorage<ItemVariant> {
        private final Port<IItemHandler> port;
        private Items(Port<IItemHandler> port) { this.port = port; }

        @Override public int getSlotCount() { return port.read().getSlots(); }
        @Override public SingleSlotStorage<ItemVariant> getSlot(int index) {
            return new Slot<>() {
                @Override public ItemVariant getResource() { return ItemVariant.of(port.read().getStackInSlot(index)); }
                @Override public long getAmount() { return port.read().getStackInSlot(index).getCount(); }
                @Override public long getCapacity() { return port.read().getSlotLimit(index); }
                @Override public long insert(ItemVariant value, long max, TransactionContext tx) {
                    return port.move(bounded(max), tx, (handler, count, simulate) -> {
                        ItemStack left = handler.insertItem(index, value.toStack(count), simulate);
                        return left.isEmpty() ? count : value.matches(left) ? count - left.getCount() : 0;
                    });
                }
                @Override public long extract(ItemVariant value, long max, TransactionContext tx) {
                    return port.move(bounded(max), tx, (handler, count, simulate) -> {
                        if (!value.matches(handler.getStackInSlot(index))) return 0;
                        ItemStack taken = handler.extractItem(index, count, simulate);
                        return value.matches(taken) ? taken.getCount() : 0;
                    });
                }
            };
        }
    }

    private static final class Fluids extends ExternalStorage<FluidVariant> {
        private final Port<? extends IFluidHandler> port;
        private Fluids(Port<? extends IFluidHandler> port) { this.port = port; }

        @Override public int getSlotCount() { return port.read().getTanks(); }
        @Override public SingleSlotStorage<FluidVariant> getSlot(int index) {
            return new Slot<>() {
                @Override public FluidVariant getResource() { return NativeTransfers.variant(port.read().getFluidInTank(index)); }
                @Override public long getAmount() { return (long) port.read().getFluidInTank(index).getAmount() * MB; }
                @Override public long getCapacity() { return (long) port.read().getTankCapacity(index) * MB; }
                @Override public long insert(FluidVariant value, long max, TransactionContext tx) {
                    return Fluids.this.insert(value, max, tx);
                }
                @Override public long extract(FluidVariant value, long max, TransactionContext tx) {
                    return value.equals(getResource()) ? Fluids.this.extract(value, Math.min(max, getAmount()), tx) : 0;
                }
            };
        }
        @Override public long insert(FluidVariant value, long max, TransactionContext tx) {
            return move(value, max, tx, true);
        }
        @Override public long extract(FluidVariant value, long max, TransactionContext tx) {
            return move(value, max, tx, false);
        }
        private long move(FluidVariant value, long max, TransactionContext tx, boolean insert) {
            return MB * port.move(bounded(max / MB), tx, (handler, count, simulate) -> {
                var action = simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE;
                FluidStack offered = NativeTransfers.fluid(value, count);
                if (offered.isEmpty()) return 0;
                if (insert) return handler.fill(offered, action);
                FluidStack taken = handler.drain(offered, action);
                return offered.isFluidEqual(taken) ? taken.getAmount() : 0;
            });
        }
    }

    private record Energy(Port<IEnergyStorage> port) implements EnergyStorage {
        @Override public boolean supportsInsertion() { return port.read().canReceive(); }
        @Override public boolean supportsExtraction() { return port.read().canExtract(); }
        @Override public long getAmount() { return port.read().getEnergyStored(); }
        @Override public long getCapacity() { return port.read().getMaxEnergyStored(); }
        @Override public long insert(long maximum, TransactionContext tx) {
            return port.move(bounded(maximum), tx, IEnergyStorage::receiveEnergy);
        }
        @Override public long extract(long maximum, TransactionContext tx) {
            return port.move(bounded(maximum), tx, IEnergyStorage::extractEnergy);
        }
    }
}
