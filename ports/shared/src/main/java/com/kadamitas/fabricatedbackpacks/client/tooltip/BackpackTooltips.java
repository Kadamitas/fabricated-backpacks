package com.kadamitas.fabricatedbackpacks.client.tooltip;

import com.kadamitas.fabricatedbackpacks.item.BackpackTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public final class BackpackTooltips {
    private BackpackTooltips() {}

    public static ClientTooltipComponent create(BackpackTooltip contents) {
        return new BackpackContentsTooltip(contents);
    }
}
