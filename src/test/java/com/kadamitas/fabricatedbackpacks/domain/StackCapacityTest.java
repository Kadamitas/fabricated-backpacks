package com.kadamitas.fabricatedbackpacks.domain;

import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StackCapacityTest {
    private static final UpgradeConfig DEFAULTS = UpgradeConfig.defaults();

    @ParameterizedTest
    @CsvSource({
            "64,1,64", "64,1.5,96", "16,1.5,24", "1,1.5,1", "64,0.125,8",
            "1,0.0001,1", "64,4096,262144",
            "64,2147483647,2147483647"
    })
    void itemCapacityMultipliesFloorsAndClamps(int normalLimit, double multiplier, int expected) {
        assertEquals(expected, StackCapacity.itemLimit(normalLimit, multiplier, true));
    }

    @Test
    void exclusionsNeverCreateAnOverstackedContainer() {
        assertEquals(1, StackCapacity.itemLimit(1, Double.MAX_VALUE, false));
        assertEquals(16, StackCapacity.itemLimit(16, 4, false));
        assertEquals(2, StackCapacity.itemLimit(16, 0.125, false));
        assertEquals(Integer.MAX_VALUE, StackCapacity.itemLimit(Integer.MAX_VALUE, Double.MAX_VALUE, true));
    }

    @Test
    void multipliersComposeAndClampOnlyAfterAllFactors() {
        var stack = DEFAULTS.stack();
        assertEquals(1, stack.multiplier(List.of()));
        assertEquals(3, stack.multiplier(List.of(UpgradeKind.STACK_UPGRADE_STARTER_TIER,
                UpgradeKind.STACK_UPGRADE_TIER_1, UpgradeKind.MAGNET)));
        var factors = List.of(UpgradeKind.STACK_UPGRADE_OMEGA_TIER,
                UpgradeKind.STACK_UPGRADE_TIER_4, UpgradeKind.STACK_DOWNGRADE_TIER_3);
        assertEquals(Integer.MAX_VALUE / 2.0, stack.multiplier(factors));
        assertEquals(stack.multiplier(factors), stack.multiplier(factors.reversed()));
    }

    @ParameterizedTest
    @CsvSource({
            "3,1,12000,30000", "3,1.5,18000,45000", "6,0.5,12000,30000",
            "10,0.03125,1250,3125", "9,4096,147456000,368640000",
            "10,2147483647,2147483647,2147483647"
    })
    void capacitiesScaleByStorageRows(int rows, double multiplier, int tank, int battery) {
        assertEquals(tank, DEFAULTS.tank().capacity(rows, multiplier));
        assertEquals(battery, DEFAULTS.battery().capacity(rows, multiplier));
    }

    @Test
    void resourceRatioInterpolatesWithoutOverflow() {
        assertEquals(12_000, StackCapacity.resourceCapacity(3, 4_000, 16, 0, Integer.MAX_VALUE));
        assertEquals(102_000, StackCapacity.resourceCapacity(3, 4_000, 16, 0.5, Integer.MAX_VALUE));
        assertEquals(6_750, StackCapacity.resourceCapacity(3, 4_000, 0.125, 0.5, Integer.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, StackCapacity.resourceCapacity(3, Long.MAX_VALUE, 1, 1, Long.MAX_VALUE));
        assertEquals(1, StackCapacity.resourceCapacity(1, 1, Double.MIN_VALUE, 1, Long.MAX_VALUE));
    }

    @Test
    void rateFloorIsSpecificToTankOperations() {
        assertEquals(1_000, DEFAULTS.tank().transfer(3, 1.5));
        assertEquals(90, DEFAULTS.battery().transfer(3, 1.5));
        assertEquals(1_920, DEFAULTS.tank().transfer(6, 16));
        assertEquals(1, DEFAULTS.battery().transfer(1, 0.03125));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void invalidMultipliersAreRejected(double invalid) {
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.itemLimit(64, invalid, true));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(1, 1, invalid, 1, 1));
    }

    @Test
    void invalidDimensionsAndRatiosAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.itemLimit(0, 1, true));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(0, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(1, 0, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(1, 1, 1, -0.1, 1));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(1, 1, 1, 1.1, 1));
        assertThrows(IllegalArgumentException.class, () -> StackCapacity.resourceCapacity(1, 1, 1, Double.NaN, 1));
    }
}
