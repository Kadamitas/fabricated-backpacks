package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.engine.SteamEngineBlockEntity;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.item.BackpackItem;
import com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import static com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots.bounded;

/** Forge capability exports. All simulated calls leave the inventory and transfer allowances intact. */
public final class NativeTransfers {
    private static final int MB = FluidAmount.DROPLETS_PER_MB;

    private NativeTransfers() {}

    public static void initialize() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class, (AttachCapabilitiesEvent<BlockEntity> event) -> {
            BlockEntity entity = event.getObject();
            if (entity instanceof BackpackBlockEntity || entity instanceof SteamEngineBlockEntity
                    || entity instanceof ConduitBundleBlockEntity) attach(event, new Provider(entity, null));
        });
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addGenericListener(ItemStack.class, (AttachCapabilitiesEvent<ItemStack> event) -> {
            ItemStack stack = event.getObject();
            if (stack.getItem() instanceof BackpackItem) attach(event, new Provider(null, stack));
        });
        ForgeImports.initialize();
    }

    private static void attach(AttachCapabilitiesEvent<?> event, Provider provider) {
        event.addCapability(BackpackRegistry.id("transfer"), provider);
        event.addListener(provider::invalidate);
    }

    private static final class Provider implements ICapabilityProvider {
        private final BlockEntity entity;
        private final ItemStack stack;
        private final ContainerItemContext context;
        private final Set<LazyOptional<?>> handles = Collections.newSetFromMap(new WeakHashMap<>());

        Provider(BlockEntity entity, ItemStack stack) {
            this.entity = entity;
            this.stack = stack;
            this.context = stack == null ? null : ContainerItemContext.ofSingleSlot(new BackpackSlot(stack));
        }

        private void invalidate() {
            handles.forEach(LazyOptional::invalidate);
            handles.clear();
        }

        @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            Object handler;
            if (capability == ForgeCapabilities.ITEM_HANDLER) {
                var storage = entity != null ? ItemStorage.SIDED.local(entity, side) : ItemStorage.ITEM.local(stack, context);
                if (storage == null) return LazyOptional.empty();
                handler = new Items(new NativeSlots<>(storage));
            } else if (capability == (entity != null ? ForgeCapabilities.FLUID_HANDLER : ForgeCapabilities.FLUID_HANDLER_ITEM)) {
                var storage = entity != null ? FluidStorage.SIDED.local(entity, side) : FluidStorage.ITEM.local(stack, context);
                if (storage == null) return LazyOptional.empty();
                handler = new Fluids(new NativeSlots<>(storage), stack);
            } else if (capability == ForgeCapabilities.ENERGY) {
                var storage = entity != null ? EnergyStorage.SIDED.local(entity, side) : EnergyStorage.ITEM.local(stack, context);
                if (storage == null) return LazyOptional.empty();
                handler = new Energy(storage);
            } else return LazyOptional.empty();
            var handle = LazyOptional.of(() -> handler);
            handles.add(handle);
            return handle.cast();
        }
    }

    /** A backpack stays the same physical stack while its data components change on commit. */
    private static final class BackpackSlot extends SnapshotParticipant<ItemVariant> implements SingleSlotStorage<ItemVariant> {
        private final ItemStack stack;
        private ItemVariant pending;
        BackpackSlot(ItemStack stack) { this.stack = stack; }
        @Override public boolean isResourceBlank() { return getResource().isBlank(); }
        @Override public ItemVariant getResource() { return pending == null ? ItemVariant.of(stack) : pending; }
        @Override public long getAmount() { return isResourceBlank() ? 0 : stack.getCount(); }
        @Override public long getCapacity() { return 1; }
        @Override public long extract(ItemVariant value, long max, TransactionContext tx) {
            if (max <= 0 || getAmount() != 1 || !getResource().equals(value)) return 0;
            updateSnapshots(tx);
            pending = ItemVariant.blank();
            return 1;
        }
        @Override public long insert(ItemVariant value, long max, TransactionContext tx) {
            if (max <= 0 || !isResourceBlank() || stack.getItem() != value.getItem()) return 0;
            updateSnapshots(tx);
            pending = value;
            return 1;
        }
        @Override protected ItemVariant createSnapshot() { return pending; }
        @Override protected void readSnapshot(ItemVariant previous) { pending = previous; }
        @Override protected void onFinalCommit() {
            var components = pending.getComponents();
            for (var key : Set.copyOf(stack.getComponents().keySet())) if (!components.has(key)) stack.remove(key);
            stack.applyComponents(components);
            pending = null;
        }
    }

    private static int transfer(int maximum, int scale, boolean simulate, NativeSlots.Transfer operation) {
        if (maximum <= 0) return 0;
        try (Transaction tx = Transaction.openOuter()) {
            int moved = NativeSlots.whole(maximum, scale, tx, operation);
            if (moved > 0 && !simulate) tx.commit();
            return moved;
        }
    }

    private record Items(NativeSlots<ItemVariant> slots) implements IItemHandler {
        @Override public int getSlots() { return slots.size(); }
        @Override public int getSlotLimit(int index) { return bounded(slots.capacity(index)); }
        @Override public ItemStack getStackInSlot(int index) {
            var view = slots.view(index);
            return view == null ? ItemStack.EMPTY : view.getResource().toStack(bounded(view.getAmount()));
        }
        @Override public boolean isItemValid(int index, ItemStack stack) {
            return index >= 0 && index < getSlots() && !stack.isEmpty() && slots.storage().supportsInsertion();
        }
        @Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
            if (!isItemValid(index, stack)) return stack;
            var value = ItemVariant.of(stack);
            int moved = transfer(stack.getCount(), 1, simulate, (max, tx) -> slots.insert(index, value, max, tx));
            return moved == 0 ? stack : stack.copyWithCount(stack.getCount() - moved);
        }
        @Override public ItemStack extractItem(int index, int maximum, boolean simulate) {
            var view = slots.view(index);
            if (view == null || view.isResourceBlank()) return ItemStack.EMPTY;
            var value = view.getResource();
            int limit = Math.min(maximum, value.toStack().getMaxStackSize());
            return value.toStack(transfer(limit, 1, simulate, (max, tx) -> slots.extract(index, value, max, tx)));
        }
    }

    static FluidVariant variant(FluidStack stack) {
        if (!stack.hasTag()) return FluidVariant.of(stack.getFluid());
        var patch = DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(stack.getTag().copy())).build();
        return FluidVariant.of(stack.getFluid(), patch);
    }

    static FluidStack fluid(FluidVariant value, int amount) {
        if (amount <= 0 || value.isBlank()) return FluidStack.EMPTY;
        if (value.getComponentsPatch().isEmpty()) return new FluidStack(value.getFluid(), amount);
        CustomData data = value.get(DataComponents.CUSTOM_DATA);
        // This Forge fluid stack only carries a CompoundTag. Do not silently drop another component.
        if (data == null || value.getComponentsPatch().size() != 1) return FluidStack.EMPTY;
        return new FluidStack(value.getFluid(), amount, data.copyTag());
    }

    private record Fluids(NativeSlots<FluidVariant> slots, ItemStack container) implements IFluidHandlerItem {
        @Override public ItemStack getContainer() { return container == null ? ItemStack.EMPTY : container; }
        @Override public int getTanks() { return slots.size(); }
        @Override public int getTankCapacity(int tank) { return bounded(slots.capacity(tank) / MB); }
        @Override public FluidStack getFluidInTank(int tank) {
            var view = slots.view(tank);
            return view == null ? FluidStack.EMPTY : fluid(view.getResource(), bounded(view.getAmount() / MB));
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return tank >= 0 && tank < getTanks() && !stack.isEmpty() && slots.storage().supportsInsertion();
        }
        @Override public int fill(FluidStack stack, FluidAction action) {
            if (stack.isEmpty()) return 0;
            var value = variant(stack);
            return transfer(stack.getAmount(), MB, action.simulate(), (max, tx) -> slots.storage().insert(value, max, tx));
        }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            if (stack.isEmpty()) return FluidStack.EMPTY;
            var value = variant(stack);
            int moved = transfer(stack.getAmount(), MB, action.simulate(), (max, tx) -> slots.storage().extract(value, max, tx));
            return fluid(value, moved);
        }
        @Override public FluidStack drain(int maximum, FluidAction action) {
            for (int i = 0; i < getTanks() && maximum > 0; i++) {
                var stack = getFluidInTank(i);
                if (stack.isEmpty()) continue;
                var drained = drain(new FluidStack(stack, maximum), action);
                if (!drained.isEmpty()) return drained;
            }
            return FluidStack.EMPTY;
        }
    }

    private record Energy(EnergyStorage storage) implements IEnergyStorage {
        @Override public boolean canReceive() { return storage.supportsInsertion(); }
        @Override public boolean canExtract() { return storage.supportsExtraction(); }
        @Override public int getEnergyStored() { return bounded(storage.getAmount()); }
        @Override public int getMaxEnergyStored() { return bounded(storage.getCapacity()); }
        @Override public int receiveEnergy(int amount, boolean simulate) { return transfer(amount, 1, simulate, storage::insert); }
        @Override public int extractEnergy(int amount, boolean simulate) { return transfer(amount, 1, simulate, storage::extract); }
    }
}
