package com.kadamitas.fabricatedbackpacks.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class BackpackLayoutTest {
    @ParameterizedTest
    @CsvSource({"9,3,1,4", "12,6,7,6"})
    void panelsAndSlotsFitAroundTheStorageGrid(int columns, int rows, int upgrades, int panelColumns) {
        var layout = new BackpackLayout(columns, rows, upgrades, panelColumns);
        assertEquals(7, layout.storageX() - (layout.upgradeSlotX() + 16));
        assertTrue(layout.upgradeSlotY(upgrades - 1) + 16 <= layout.imageHeight());
        assertThrows(IndexOutOfBoundsException.class, () -> layout.upgradeSlotY(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> layout.upgradeSlotY(upgrades));
        assertEquals(layout.storageX() + (columns - 9) * 18 / 2, layout.inventoryX());
        assertTrue(layout.storageY() + rows * 18 <= layout.inventoryTitleY());
        assertTrue(layout.inventoryTitleY() < layout.inventoryY());
        assertTrue(layout.storageX() + columns * 18 - 2 <= layout.tabX());
        assertEquals(layout.tabX(), layout.panelX());
        assertTrue(layout.panelWidth() >= panelColumns * 18);
        assertEquals(layout.imageWidth(), layout.panelX() + layout.panelWidth());
    }

    @Test
    void retainedUpgradeExtentsDoNotStretchTheVisibleRailOffscreen() {
        var layout = new BackpackLayout(9, 3, 256, 4);
        assertEquals(256, layout.upgradeSlots());
        assertEquals(10, layout.visibleUpgradeSlots());
        assertEquals(BackpackLayout.TOOLBAR_HEIGHT + 172, layout.upgradeRailHeight());
        assertTrue(layout.upgradeRailHeight() <= layout.imageHeight());
        assertTrue(layout.upgradeSlotY(0) >= BackpackLayout.TOOLBAR_HEIGHT);
        var empty = new BackpackLayout(9, 1, 0, 4);
        assertEquals(0, empty.visibleUpgradeSlots());
        assertThrows(IndexOutOfBoundsException.class, () -> empty.upgradeSlotY(0));
    }

    @Test
    void viewportFitsTheMostRowsWithEightPixelsOnEachSide() {
        for (int upgrades : new int[]{0, 7, 10, 256}) {
            for (int rows = 4; rows <= 12; rows++) {
                int exactHeight = new BackpackLayout(12, rows, upgrades, 4).imageHeight() + 16;
                assertEquals(rows, BackpackLayout.rowsForViewport(22, exactHeight, upgrades));
                assertEquals(rows - 1, BackpackLayout.rowsForViewport(22, exactHeight - 1, upgrades));
            }
        }
        assertEquals(3, BackpackLayout.rowsForViewport(1, 148, 0));
        assertEquals(3, BackpackLayout.rowsForViewport(12, 0, 0));
        assertEquals(6, BackpackLayout.rowsForViewport(6, 1000, 0));
        assertEquals(12, BackpackLayout.rowsForViewport(22, Integer.MAX_VALUE, 256));
    }

    @ParameterizedTest
    @CsvSource({
            "8,6,7,4", "10,6,7,4", "12,0,7,4", "12,13,7,4",
            "12,6,-1,4", "12,6,257,4", "12,6,7,0", "12,6,7,7"
    })
    void malformedGeometryIsRejected(int columns, int rows, int upgrades, int panelColumns) {
        assertThrows(IllegalArgumentException.class, () -> new BackpackLayout(columns, rows, upgrades, panelColumns));
    }

    @ParameterizedTest
    @CsvSource({"0,480,0", "1,-1,0", "1,480,-1", "1,480,257"})
    void malformedViewportRequestsAreRejected(int rows, int height, int upgrades) {
        assertThrows(IllegalArgumentException.class, () -> BackpackLayout.rowsForViewport(rows, height, upgrades));
    }
}
