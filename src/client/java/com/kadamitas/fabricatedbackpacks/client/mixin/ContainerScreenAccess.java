package com.kadamitas.fabricatedbackpacks.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import net.minecraft.world.inventory.Slot;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
    @Accessor("hoveredSlot") Slot fabricatedBackpacks$hoveredSlot();
    @Accessor("isQuickCrafting") boolean fabricatedBackpacks$isQuickCrafting();
    @Accessor("isQuickCrafting") void fabricatedBackpacks$setQuickCrafting(boolean active);
    @Accessor("leftPos") int fabricatedBackpacks$left();
    @Accessor("topPos") int fabricatedBackpacks$top();
}
