package com.kadamitas.fabricatedbackpacks.platform.transfer;

public final class FluidConstants {
    private FluidConstants() {}

    /** Keep saved tank amounts exact even when the native loader exchanges whole millibuckets. */
    public static final long BUCKET = 81_000L;
    public static final long BOTTLE = BUCKET / 3;
}
