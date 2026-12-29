package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.platform.bridge.ExternalStorage;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.function.Function;

import static com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots.bounded;

final class NeoForgeImports {
    private static final int MB = FluidAmount.DROPLETS_PER_MB;

    private NeoForgeImports() {}

    static void initialize() {
        ItemStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(level, pos, state, entity, side, Capabilities.ItemHandler.BLOCK, Items::new));
        FluidStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(level, pos, state, entity, side, Capabilities.FluidHandler.BLOCK, Fluids::new));
        EnergyStorage.SIDED.setFallback((level, pos, state, entity, side) ->
                block(level, pos, state, entity, side, Capabilities.EnergyStorage.BLOCK, Energy::new));
        ItemStorage.ITEM.setFallback((stack, context) -> item(stack, context, Capabilities.ItemHandler.ITEM, Items::new));
        FluidStorage.ITEM.setFallback((stack, context) -> item(stack, context, Capabilities.FluidHandler.ITEM, Fluids::new));
        EnergyStorage.ITEM.setFallback((stack, context) -> item(stack, context, Capabilities.EnergyStorage.ITEM, Energy::new));
    }

    @FunctionalInterface
    private interface Action<H> {
        int move(H handler, int amount, boolean simulate);
    }

    private interface Port<H> {
        H read();
        long move(int maximum, TransactionContext transaction, Action<H> action);
    }

    private static <H, S> S block(Level level, BlockPos pos, BlockState state, BlockEntity entity, Direction side,
                                  BlockCapability<H, Direction> capability, Function<Port<H>, S> factory) {
        H handler = capability.getCapability(level, pos, state, entity, side);
        if (handler == null) return null;
        var target = pos.immutable();
        return factory.apply(new Port<>() {
            @Override public H read() { return handler; }

            @Override public long move(int maximum, TransactionContext tx, Action<H> action) {
                if (maximum <= 0 || entity != null && entity.isRemoved()) return 0;
                int offered = action.move(handler, maximum, true);
                if (offered <= 0 || offered > maximum || !tx.reserve(entity == null ? handler : entity)) return 0;
                // Providers may have been invalidated after lookup. Reacquire a live handler
                // for validation and use exactly that instance for the committed write.
                class Reservation {
                    private H live;
                    boolean validate() {
                        if (!level.isLoaded(target) || level.getBlockState(target) != state
                                || entity != null && entity.isRemoved()) return false;
                        live = capability.getCapability(level, target, state, entity, side);
                        return live != null && action.move(live, offered, true) == offered;
                    }
                    void apply() {
                        if (action.move(live, offered, false) != offered)
                            throw new IllegalStateException("NeoForge handler disagreed with its simulation at " + target);
                    }
                }
                var reservation = new Reservation();
                tx.beforeCommit(reservation::validate, reservation::apply);
                return offered;
            }
        });
    }

    private static <H, S> S item(ItemStack stack, ContainerItemContext context, ItemCapability<H, Void> capability, Function<Port<H>, S> factory) {
        H initial = stack.copyWithCount(1).getCapability(capability);
        if (initial == null) return null;
        var original = ItemVariant.of(stack);
        return factory.apply(new Port<>() {
            @Override public H read() { return initial; }
            @Override public long move(int maximum, TransactionContext tx, Action<H> action) {
                if (maximum <= 0 || !original.equals(context.getItemVariant())) return 0;
                // Mutate an isolated one-item copy. The exchange owns inventory rollback and
                // sends a changed container to the configured output slot when applicable.
                ItemStack copy = original.toStack();
                H handler = copy.getCapability(capability);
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
                return FluidStack.isSameFluidSameComponents(offered, taken) ? taken.getAmount() : 0;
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
