package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;

import java.util.stream.IntStream;

public final class ContainerStorage implements SlottedStorage<ItemVariant> {
    private final Container container;
    private final Direction side;
    private final WorldlyContainer sided;
    private final int[] slots;
    private final Cell[] cells;

    public static ContainerStorage of(Container container, Direction side) { return new ContainerStorage(container, side); }

    private ContainerStorage(Container container, Direction side) {
        this.container = container;
        this.side = side;
        sided = side != null && container instanceof WorldlyContainer worldly ? worldly : null;
        slots = sided == null ? IntStream.range(0, container.getContainerSize()).toArray() : sided.getSlotsForFace(side);
        cells = new Cell[slots.length];
    }

    @Override public int getSlotCount() { return slots.length; }
    @Override public SingleSlotStorage<ItemVariant> getSlot(int index) {
        if (cells[index] == null) cells[index] = new Cell(slots[index]);
        return cells[index];
    }

    @Override public long insert(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        long inserted = 0;
        // Top up existing stacks before occupying new slots.
        for (int pass = 0; pass < 2 && inserted < maximum; pass++) {
            for (int i = 0; i < slots.length && inserted < maximum; i++) {
                if (container.getItem(slots[i]).isEmpty() == (pass == 1))
                    inserted += getSlot(i).insert(resource, maximum - inserted, transaction);
            }
        }
        return inserted;
    }

    @Override public long extract(ItemVariant resource, long maximum, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maximum);
        long extracted = 0;
        for (int i = 0; i < slots.length && extracted < maximum; i++)
            extracted += getSlot(i).extract(resource, maximum - extracted, transaction);
        return extracted;
    }

    private final class Cell extends ItemSlot {
        private final int index;
        Cell(int index) { this.index = index; }
        @Override ItemStack read() { return container.getItem(index); }
        @Override void write(ItemStack stack) { container.setItem(index, stack); }
        @Override int limit(ItemStack stack) {
            return stack.isEmpty() ? container.getMaxStackSize() : container.getMaxStackSize(stack);
        }
        @Override boolean mayInsert(ItemStack stack) {
            return container.canPlaceItem(index, stack) && (sided == null || sided.canPlaceItemThroughFace(index, stack, side));
        }
        @Override boolean mayExtract(ItemStack stack) {
            return container.canTakeItem(null, index, stack) && (sided == null || sided.canTakeItemThroughFace(index, stack, side));
        }
        @Override protected void onFinalCommit() { container.setChanged(); }
    }
}
