package com.kadamitas.fabricatedbackpacks.domain;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Actual item cells and existing captures both block rectangular mob space. */
public record CaptureLayout(int columns, int slots, Set<Integer> occupied) {
    public static final int MAX_SLOTS = 144;

    public CaptureLayout {
        if (columns < 1 || columns > MAX_SLOTS || slots < 0 || slots > MAX_SLOTS) {
            throw new IllegalArgumentException("Invalid backpack grid dimensions");
        }
        occupied = Set.copyOf(Objects.requireNonNull(occupied, "occupied"));
        for (int slot : occupied) Objects.checkIndex(slot, slots);
    }

    public int rows() { return Math.ceilDiv(slots, columns); }

    public record Rectangle(int x, int y, int width, int height) {
        public Rectangle {
            if (x < 0 || y < 0 || width < 1 || height < 1
                    || x > MAX_SLOTS || y > MAX_SLOTS || width > MAX_SLOTS || height > MAX_SLOTS) {
                throw new IllegalArgumentException("Invalid capture rectangle");
            }
        }

        public int area() { return width * height; }
    }

    /** Finds the first complete empty rectangle in row-major order, without wrapping rows. */
    public Optional<Rectangle> find(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("Capture dimensions must be positive");
        if (width > columns || height > rows()) return Optional.empty();
        for (int y = 0; y <= rows() - height; y++) {
            for (int x = 0; x <= columns - width; x++) {
                if (free(x, y, width, height)) return Optional.of(new Rectangle(x, y, width, height));
            }
        }
        return Optional.empty();
    }

    /**
     * Chooses a fitting shape close to entity proportions, penalizing wasted area. The nominal
     * cost is a minimum area, never permission to ignore blocked cells or truncate a rectangle.
     */
    public Optional<Rectangle> allocate(int nominalCost, double entityWidth, double entityHeight) {
        if (nominalCost < 1) throw new IllegalArgumentException("Capture cost must be positive");
        requirePositiveFinite(entityWidth, "entityWidth");
        requirePositiveFinite(entityHeight, "entityHeight");
        if (nominalCost > slots - occupied.size()) return Optional.empty();
        double targetLogRatio = Math.log(entityWidth) - Math.log(entityHeight);
        Rectangle best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int width = 1; width <= columns; width++) {
            for (int height = 1; height <= rows(); height++) {
                int area = width * height;
                if (area < nominalCost) continue;
                double score = Math.abs(Math.log((double) width / height) - targetLogRatio)
                        + (double) (area - nominalCost) / nominalCost;
                if (score > bestScore || (score == bestScore && best != null && area >= best.area())) continue;
                Optional<Rectangle> available = find(width, height);
                if (available.isPresent()) {
                    best = available.get();
                    bestScore = score;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    // Only materialize the cell set for the selected rectangle, never for each candidate.
    private boolean free(int x, int y, int width, int height) {
        for (int row = y; row < y + height; row++) {
            int start = row * columns + x;
            if (start + width > slots) return false;
            for (int slot = start; slot < start + width; slot++) if (occupied.contains(slot)) return false;
        }
        return true;
    }

    public Set<Integer> cells(Rectangle rectangle) {
        Objects.requireNonNull(rectangle, "rectangle");
        if (!fits(rectangle)) throw new IllegalArgumentException("Capture rectangle extends outside real inventory cells");
        Set<Integer> result = new HashSet<>();
        for (int y = rectangle.y; y < rectangle.y + rectangle.height; y++) {
            for (int x = rectangle.x; x < rectangle.x + rectangle.width; x++) result.add(y * columns + x);
        }
        return Set.copyOf(result);
    }

    private boolean fits(Rectangle rectangle) {
        return rectangle.x + rectangle.width <= columns && rectangle.y + rectangle.height <= rows()
                && (rectangle.y + rectangle.height - 1) * columns + rectangle.x + rectangle.width <= slots;
    }

    /** Cost is not clamped to an upgrade's ceiling: an oversized entity must fail eligibility. */
    public static int captureCost(double currentHealth, double effectiveMaximumHealth, boolean hostile) {
        if (!Double.isFinite(currentHealth) || currentHealth < 0) throw new IllegalArgumentException("Invalid current health");
        requirePositiveFinite(effectiveMaximumHealth, "effectiveMaximumHealth");
        double halfHealth = effectiveMaximumHealth / 2 + Math.min(currentHealth, effectiveMaximumHealth) / 2;
        double cost = Math.ceil(halfHealth * (hostile ? 2 : 1));
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, cost));
    }

    public static boolean withinUpgradeLimit(int cost, boolean hostile, boolean advanced, int maximumCost) {
        if (cost < 1 || maximumCost < 1 || maximumCost > 120) throw new IllegalArgumentException("Invalid capture limit");
        return (!hostile || advanced) && cost <= maximumCost;
    }

    private static void requirePositiveFinite(double value, String name) {
        if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException(name + " must be finite and positive");
    }
}
