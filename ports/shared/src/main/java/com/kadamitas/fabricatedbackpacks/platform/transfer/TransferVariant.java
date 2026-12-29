package com.kadamitas.fabricatedbackpacks.platform.transfer;

import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentPatch;

public interface TransferVariant<T> extends DataComponentHolder {
    T getObject();
    DataComponentPatch getComponentsPatch();
    boolean isBlank();
}
