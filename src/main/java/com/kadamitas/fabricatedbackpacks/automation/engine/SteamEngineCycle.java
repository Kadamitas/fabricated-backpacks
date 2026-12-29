package com.kadamitas.fabricatedbackpacks.automation.engine;

/** One indivisible boiler work tick. Blocked ticks consume neither water nor unfinished fuel. */
public final class SteamEngineCycle {
    private SteamEngineCycle() { }

    public record Limits(long waterCapacity, long energyCapacity, long waterPerTick, long energyPerTick) {
        public Limits {
            if (waterCapacity <= 0 || energyCapacity <= 0 || waterPerTick <= 0 || energyPerTick <= 0
                    || waterPerTick > waterCapacity || energyPerTick > energyCapacity)
                throw new IllegalArgumentException("Invalid steam engine capacities or work quantum");
        }
    }

    public enum Status { IDLE, PAUSED, ADD_WATER, DRAIN_WATER, POWER_FULL, ADD_FUEL, CLEAR_OUTPUT, WORKING, CLEAR_BUCKETS, CHECK_BUCKET }

    public record Result(SteamEngineState state, Status status, boolean consumeFuel) {
        public boolean generated() { return status == Status.WORKING; }
    }

    public static Result step(SteamEngineState state, Limits limits, int freshFuelTicks, boolean remainderFits) {
        if (!state.enabled()) return new Result(state, Status.PAUSED, false);
        if (state.waterDroplets() < limits.waterPerTick()) return new Result(state, Status.ADD_WATER, false);
        if (state.waterDroplets() > limits.waterCapacity()) return new Result(state, Status.DRAIN_WATER, false);
        if (state.energy() > limits.energyCapacity() - limits.energyPerTick()) return new Result(state, Status.POWER_FULL, false);
        boolean newFuel = state.burnRemaining() == 0;
        if (newFuel && freshFuelTicks <= 0) return new Result(state, Status.ADD_FUEL, false);
        if (newFuel && !remainderFits) return new Result(state, Status.CLEAR_OUTPUT, false);
        int remaining = newFuel ? freshFuelTicks : state.burnRemaining();
        int duration = newFuel ? freshFuelTicks : state.burnDuration();
        return new Result(new SteamEngineState(state.waterDroplets() - limits.waterPerTick(),
                state.energy() + limits.energyPerTick(), remaining - 1, duration, true), Status.WORKING, newFuel);
    }
}
