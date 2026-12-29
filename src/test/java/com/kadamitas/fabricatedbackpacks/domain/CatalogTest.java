package com.kadamitas.fabricatedbackpacks.domain;

import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class CatalogTest {
    @ParameterizedTest
    @CsvSource({
            "LEATHER,backpack,27,1", "COPPER,copper_backpack,45,1",
            "IRON,iron_backpack,54,2", "GOLD,gold_backpack,81,3",
            "DIAMOND,diamond_backpack,108,5", "NETHERITE,netherite_backpack,120,7"
    })
    void tierIdsAndDefaultCapacities(BackpackTier tier, String id, int slots, int upgrades) {
        assertEquals(tier, BackpackTier.byId(id).orElseThrow());
        assertEquals(slots, tier.slots());
        assertEquals(upgrades, tier.upgradeSlots());
    }

    @Test
    void onlyRegisteredPathsResolveToUpgrades() {
        for (UpgradeKind kind : UpgradeKind.values()) {
            assertEquals(kind, UpgradeKind.byId(kind.id()).orElseThrow());
        }
        assertTrue(UpgradeKind.byId("hopper_upgrade").isEmpty());
        assertTrue(UpgradeKind.byId("stack_upgrade_tier_1_to_tier_2_conversion").isEmpty());
        assertTrue(UpgradeKind.byId("other:pickup_upgrade").isEmpty());
        assertTrue(UpgradeKind.byId(null).isEmpty());
        assertTrue(BackpackTier.byId("BACKPACK").isEmpty());
    }

    @Test
    void physicalInventoriesExcludeGhostFiltersAndWorkstationResults() {
        var rules = UpgradeConfig.defaults();
        assertEquals(0, rules.inventorySlots(UpgradeKind.ADVANCED_FILTER));
        assertEquals(9, rules.inventorySlots(UpgradeKind.CRAFTING));
        assertEquals(1, rules.inventorySlots(UpgradeKind.STONECUTTER));
        assertEquals(2, rules.inventorySlots(UpgradeKind.ANVIL));
        assertEquals(3, rules.inventorySlots(UpgradeKind.SMITHING));
        assertEquals(4, rules.inventorySlots(UpgradeKind.TANK));
        assertEquals(2, rules.inventorySlots(UpgradeKind.BATTERY));
        for (UpgradeKind kind : UpgradeKind.values()) {
            if (kind.family().equals("cooking")) assertEquals(3, rules.inventorySlots(kind), kind.id());
        }
    }

    @Test
    void advancedVariantsShareFamilyLimitsWithoutLosingFilters() {
        var rules = UpgradeConfig.defaults();
        for (UpgradeKind kind : UpgradeKind.values()) {
            if (!kind.id().startsWith("advanced_")) continue;
            var basic = UpgradeKind.byId(kind.id().substring("advanced_".length())).orElseThrow();
            assertTrue(kind.advanced(), kind.id());
            assertFalse(basic.advanced(), basic.id());
            assertEquals(basic.family(), kind.family(), kind.id());
            assertTrue(rules.filterSlots(kind) >= rules.filterSlots(basic), kind.id());
        }
        assertEquals(3, rules.groupLimit(UpgradeKind.STACK_DOWNGRADE_TIER_1));
        assertEquals(2, rules.groupLimit(UpgradeKind.TANK));
        assertEquals(1, rules.groupLimit(UpgradeKind.ADVANCED_JUKEBOX));
        assertEquals(UpgradeKind.SMELTING.family(), UpgradeKind.AUTO_BLASTING.family());
    }
}
