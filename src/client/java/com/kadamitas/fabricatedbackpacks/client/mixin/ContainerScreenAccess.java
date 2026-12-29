package com.kadamitas.fabricatedbackpacks.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.gui.components.inventory.SlotWidget;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
    @Invoker("getHoveredSlot") SlotWidget fabricatedBackpacks$hoveredWidget();
    @Accessor("isQuickCrafting") boolean fabricatedBackpacks$isQuickCrafting();
    @Accessor("isQuickCrafting") void fabricatedBackpacks$setQuickCrafting(boolean active);
    @Accessor("leftPos") int fabricatedBackpacks$left();
    @Accessor("topPos") int fabricatedBackpacks$top();
}
