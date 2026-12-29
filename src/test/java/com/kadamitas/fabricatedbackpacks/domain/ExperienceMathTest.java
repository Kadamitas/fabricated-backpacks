package com.kadamitas.fabricatedbackpacks.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class ExperienceMathTest {
    @ParameterizedTest
    @CsvSource({
            "0,0,7", "1,7,9", "15,315,37", "16,352,42", "17,394,47",
            "30,1395,112", "31,1507,121", "32,1628,130", "100,30970,742"
    })
    void thresholdsFollowVanillaLevelBands(int level, long total, long next) {
        assertEquals(total, ExperienceMath.pointsAtLevel(level));
        assertEquals(next, ExperienceMath.pointsToNextLevel(level));
        assertEquals(level, ExperienceMath.levelAtPoints(total));
        assertEquals(level, ExperienceMath.levelAtPoints(total + next - 1));
        assertEquals(level + 1, ExperienceMath.levelAtPoints(total + next));
        if (level > 0) assertEquals(level - 1, ExperienceMath.levelAtPoints(total - 1));
    }

    @Test
    void totalsMatchAccumulatedLevelCosts() {
        long accumulated = 0;
        for (int level = 0; level < 10_001; level++) {
            assertEquals(accumulated, ExperienceMath.pointsAtLevel(level), "Level " + level);
            accumulated += ExperienceMath.pointsToNextLevel(level);
        }
    }

    @Test
    void fractionalProgressAndHugeTotalsStayInsideTheirLevel() {
        ExperienceMath.LevelProgress partial = ExperienceMath.splitPoints(373);
        assertEquals(16, partial.level());
        assertEquals(21, partial.pointsIntoLevel());
        assertEquals(Long.MAX_VALUE, ExperienceMath.pointsAtLevel(Integer.MAX_VALUE));
        for (long points : new long[]{Integer.MAX_VALUE, Long.MAX_VALUE / 2, Long.MAX_VALUE}) {
            ExperienceMath.LevelProgress split = ExperienceMath.splitPoints(points);
            assertTrue(split.level() < Integer.MAX_VALUE);
            assertEquals(points, ExperienceMath.pointsAtLevel(split.level()) + split.pointsIntoLevel());
            assertTrue(split.pointsIntoLevel() < ExperienceMath.pointsToNextLevel(split.level()));
        }
    }

    @Test
    void malformedLevelsAndPointTotalsFail() {
        assertThrows(IllegalArgumentException.class, () -> ExperienceMath.pointsAtLevel(-1));
        assertThrows(IllegalArgumentException.class, () -> ExperienceMath.levelAtPoints(-1));
        assertThrows(IllegalArgumentException.class, () -> new ExperienceMath.LevelProgress(0, 7));
    }
}
