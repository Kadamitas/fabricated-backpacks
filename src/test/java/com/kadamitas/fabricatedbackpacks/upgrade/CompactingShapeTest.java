package com.kadamitas.fabricatedbackpacks.upgrade;

import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig.Shape;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CompactingShapeTest {
    @Test void countsHollowAndAsymmetricPatternsExactly() {
        assertEquals(8, new Shape(3, 3, "111101111").ingredients());
        assertEquals(3, new Shape(2, 2, "1110").ingredients());
        assertEquals(2, new Shape(1, 2, "11").ingredients());
    }

    @Test void rejectsMalformedOversizedAndSingleIngredientPatterns() {
        assertThrows(IllegalArgumentException.class, () -> new Shape(4, 1, "1111"));
        assertThrows(IllegalArgumentException.class, () -> new Shape(2, 2, "111"));
        assertThrows(IllegalArgumentException.class, () -> new Shape(2, 2, "1x11"));
        assertThrows(IllegalArgumentException.class, () -> new Shape(2, 2, "1000"));
        assertThrows(IllegalArgumentException.class, () -> new Shape(0, 0, ""));
    }
}
