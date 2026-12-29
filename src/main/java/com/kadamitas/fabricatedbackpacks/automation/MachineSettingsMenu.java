package com.kadamitas.fabricatedbackpacks.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** A settings screen owns no items. Read a consistent snapshot once per sync, never once per word. */
public abstract class MachineSettingsMenu extends AbstractContainerMenu {
    protected final Player owner;
    protected final int[] state;
    private final BlockPos position;
    private boolean fullSync;

    protected MachineSettingsMenu(MenuType<?> type, int id, Player owner, BlockPos position, int words) {
        super(type, id);
        this.owner = owner;
        this.position = position.immutable();
        state = new int[words];
        for (int i = 0; i < words; i++) addDataSlot(DataSlot.shared(state, i));
    }

    protected abstract void refresh();
    public final BlockPos position() { return position; }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override public void sendAllDataToRemote() {
        if (!fullSync) refresh();
        super.sendAllDataToRemote();
    }

    @Override public final void broadcastFullState() {
        // Vanilla notifies listeners, then calls sendAllDataToRemote for the same snapshot.
        refresh();
        fullSync = true;
        try { super.broadcastFullState(); }
        finally { fullSync = false; }
    }

    @Override public final ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public final void clicked(int slot, int button, ContainerInput input, Player player) {}
}
