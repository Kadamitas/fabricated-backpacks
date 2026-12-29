package com.kadamitas.fabricatedbackpacks.automation.conduit;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongImmutableList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

/** Incremental, iterative component discovery; incomplete and oversized components never become routes. */
final class ConduitTopology {
    record Component(LongList nodes, int size, boolean oversized) {}

    private static final class Group {
        // Insertion order gives us a FIFO during discovery. Keep every member for local invalidation,
        // including queued positions and entries beyond the display limit of an oversized group.
        final LongArrayList members = new LongArrayList();
        int next;
        int size;
        Component completed;
    }

    private final LongLinkedOpenHashSet seeds;
    private final Long2ObjectOpenHashMap<Group> seen = new Long2ObjectOpenHashMap<>();
    private final LongArrayList sample = new LongArrayList();
    private Group current;
    private final LongPredicate present;
    private final LongFunction<long[]> adjacent;
    private final int maximumNodes;

    ConduitTopology(Collection<Long> roots, int maximumNodes, LongPredicate present, LongFunction<long[]> adjacent) {
        if (maximumNodes < 1) throw new IllegalArgumentException("A network must allow at least one node");
        seeds = new LongLinkedOpenHashSet(roots);
        this.maximumNodes = maximumNodes;
        this.present = Objects.requireNonNull(present);
        this.adjacent = Objects.requireNonNull(adjacent);
    }

    /** Each examined seed or expanded node consumes work, including duplicates and removed nodes. */
    List<Component> advance(int work) {
        if (work < 1) throw new IllegalArgumentException("Work must be positive");
        List<Component> completed = new ArrayList<>();
        while (work-- > 0) {
            if (current == null) {
                if (seeds.isEmpty()) break;
                enqueue(seeds.removeFirstLong());
                continue;
            }
            long node = current.members.getLong(current.next++);
            if (present.test(node)) {
                current.size++;
                if (sample.size() < maximumNodes) sample.add(node);
                for (long neighbor : adjacent.apply(node)) enqueue(neighbor);
            }
            if (current.next == current.members.size()) {
                current.completed = new Component(new LongImmutableList(sample), current.size, current.size > maximumNodes);
                if (current.size > 0) completed.add(current.completed);
                sample.clear();
                current = null;
            }
        }
        return completed;
    }

    private void enqueue(long node) {
        // Check membership before asking the world about an already discovered node.
        if (seen.containsKey(node) || !present.test(node)) return;
        if (current == null) current = new Group();
        seen.put(node, current);
        current.members.add(node);
    }

    /**
     * Invalidates only groups touching a changed node or edge. Unrelated completed routes and the
     * current discovery keep their progress. All members of an oversized group are re-seeded too;
     * its capped display sample must never split it into apparently valid fragments.
     */
    List<Component> invalidate(Collection<Long> affected) {
        Set<Group> removed = new HashSet<>();
        for (long node : affected) {
            seeds.add(node);
            Group group = seen.get(node);
            if (group != null) removed.add(group);
        }
        if (removed.isEmpty()) return List.of();
        List<Component> result = new ArrayList<>();
        for (Group group : removed) {
            if (group.completed != null) result.add(group.completed);
            if (group == current) {
                sample.clear();
                current = null;
            }
            for (int i = 0; i < group.members.size(); i++) {
                long node = group.members.getLong(i);
                seen.remove(node);
                seeds.add(node);
            }
        }
        return List.copyOf(result);
    }

    Component component(long node) { Group group = seen.get(node); return group == null ? null : group.completed; }
    boolean complete() { return seeds.isEmpty() && current == null; }
}
