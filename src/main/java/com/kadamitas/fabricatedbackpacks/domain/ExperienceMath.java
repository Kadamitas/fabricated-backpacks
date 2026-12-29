package com.kadamitas.fabricatedbackpacks.domain;

import java.math.BigInteger;

/** Integer XP points are conserved; a tank may retain a remainder smaller than one point. */
public final class ExperienceMath {
    private static final BigInteger LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE);

    private ExperienceMath() {}

    /** Total points at the beginning of a vanilla level, saturated only at the long boundary. */
    public static long pointsAtLevel(int level) {
        return exactPointsAtLevel(level).min(LONG_MAX).longValueExact();
    }

    public static long pointsToNextLevel(int level) {
        requireLevel(level);
        if (level >= 30) return 9L * level - 158;
        if (level >= 15) return 5L * level - 38;
        return 2L * level + 7;
    }

    /** Greatest fully earned level. Comparing exact totals avoids saturated-level ambiguity. */
    public static int levelAtPoints(long points) {
        if (points < 0) throw new IllegalArgumentException("points cannot be negative");
        BigInteger available = BigInteger.valueOf(points);
        int low = 0;
        int high = (int) Math.min(Integer.MAX_VALUE, points / 7 + 1);
        while (low < high) {
            int middle = (int) (low + ((long) high - low + 1) / 2);
            if (exactPointsAtLevel(middle).compareTo(available) <= 0) low = middle;
            else high = middle - 1;
        }
        return low;
    }

    public static LevelProgress splitPoints(long points) {
        int level = levelAtPoints(points);
        return new LevelProgress(level, points - pointsAtLevel(level));
    }

    public record LevelProgress(int level, long pointsIntoLevel) {
        public LevelProgress {
            requireLevel(level);
            if (pointsIntoLevel < 0 || pointsIntoLevel >= pointsToNextLevel(level)) {
                throw new IllegalArgumentException("Points must be inside the selected level");
            }
        }
    }

    private static BigInteger exactPointsAtLevel(int level) {
        requireLevel(level);
        BigInteger n = BigInteger.valueOf(level);
        BigInteger square = n.multiply(n);
        if (level <= 16) return square.add(n.multiply(BigInteger.valueOf(6)));
        if (level <= 31) return square.multiply(BigInteger.valueOf(5))
                .subtract(n.multiply(BigInteger.valueOf(81))).add(BigInteger.valueOf(720)).divide(BigInteger.TWO);
        return square.multiply(BigInteger.valueOf(9)).subtract(n.multiply(BigInteger.valueOf(325)))
                .add(BigInteger.valueOf(4_440)).divide(BigInteger.TWO);
    }

    private static void requireLevel(int level) {
        if (level < 0) throw new IllegalArgumentException("Level cannot be negative");
    }
}
