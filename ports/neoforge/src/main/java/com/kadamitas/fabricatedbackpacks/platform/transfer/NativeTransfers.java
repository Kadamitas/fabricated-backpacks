package com.kadamitas.fabricatedbackpacks.platform.transfer;

import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.Arrays;
import java.util.Set;

import static com.kadamitas.fabricatedbackpacks.platform.bridge.NativeSlots.bounded;

/** The mod owns the transaction. Native probes can simulate without spending the per-tick budget. */
public final class NativeTransfers {
    private static final int MB = FluidAmount.DROPLETS_PER_MB;

    private NativeTransfers() {}

    public static void initialize() {
        NeoForgeImports.initialize();
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        register(event, BackpackRegistry.BLOCK_ENTITY);
        register(event, AutomationRegistry.CONDUIT_BUNDLE_ENTITY);
        register(event, AutomationRegistry.STEAM_ENGINE_ENTITY);
        Item[] bags = Arrays.stream(BackpackTier.values()).map(BackpackRegistry::item).toArray(Item[]::new);
        event.registerItem(Capabilities.ItemHandler.ITEM, (stack, ignored) ->
                items(ItemStorage.ITEM.local(stack, context(stack))), bags);
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ignored) ->
                fluids(FluidStorage.ITEM.local(stack, context(stack)), stack), bags);
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ignored) ->
                energy(EnergyStorage.ITEM.local(stack, context(stack))), bags);
    }

    private static ContainerItemContext context(ItemStack stack) {
        return ContainerItemContext.ofSingleSlot(new BackpackSlot(stack));
    }

    private static void register(RegisterCapabilitiesEvent event, BlockEntityType<?> type) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type,
                (entity, side) -> items(ItemStorage.SIDED.local(entity, side)));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type,
                (entity, side) -> fluids(FluidStorage.SIDED.local(entity, side), null));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type,
                (entity, side) -> energy(EnergyStorage.SIDED.local(entity, side)));
    }

    private static Items items(Storage<ItemVariant> storage) {
        return storage == null ? null : new Items(new NativeSlots<>(storage));
    }

    private static Fluids fluids(Storage<FluidVariant> storage, ItemStack stack) {
        return storage == null ? null : new Fluids(new NativeSlots<>(storage), stack);
    }

    private static Energy energy(EnergyStorage storage) {
        return storage == null ? null : new Energy(storage);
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
        return stack.isEmpty() ? FluidVariant.blank() : FluidVariant.of(stack.getFluid(), stack.getComponentsPatch());
    }

    static FluidStack fluid(FluidVariant value, int amount) {
        if (amount <= 0 || value.isBlank()) return FluidStack.EMPTY;
        var stack = new FluidStack(value.getFluid(), amount);
        stack.applyComponents(value.getComponentsPatch());
        return stack;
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
                var drained = drain(stack.copyWithAmount(maximum), action);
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
