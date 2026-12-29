package com.kadamitas.fabricatedbackpacks.automation.conduit;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
import com.kadamitas.fabricatedbackpacks.resource.ResourceTransfers;
import com.kadamitas.fabricatedbackpacks.resource.FluidAmount;
import com.kadamitas.fabricatedbackpacks.automation.AutomationRegistry;
import com.kadamitas.fabricatedbackpacks.config.AutomationConfig;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.TransferVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import team.reborn.energy.api.EnergyStorage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Loaded-world routing. Conduits never own transferred items, fluid or energy between transactions. */
public final class ConduitNetworks {
    private static final Logger LOGGER = LoggerFactory.getLogger("FabricatedBackpacks/Conduits");
    private static final Map<ServerLevel, WorldNetworks> WORLDS = new IdentityHashMap<>();
    private static final Set<ServerLevel> CLOSED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Direction[] SIDES = Direction.values();
    private static final ConduitKind[] KINDS = ConduitKind.values();
    private static final Comparator<Component> ROUTE_ORDER = Comparator.comparing((Component route) -> route.lane.kind)
            .thenComparingLong(route -> route.topology.nodes().getLong(0));
    private static boolean initialized;

    private ConduitNetworks() {}

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        ItemStorage.SIDED.registerForBlockEntity((bundle, side) -> side == null ? Storage.empty()
                : new ForwardStorage<>(bundle, ConduitKind.ITEM, side), AutomationRegistry.CONDUIT_BUNDLE_ENTITY);
        FluidStorage.SIDED.registerForBlockEntity((bundle, side) -> side == null ? Storage.empty()
                : new ForwardStorage<>(bundle, ConduitKind.FLUID, side), AutomationRegistry.CONDUIT_BUNDLE_ENTITY);
        EnergyStorage.SIDED.registerForBlockEntity((bundle, side) -> side == null ? EnergyStorage.EMPTY
                : new ForwardEnergy(bundle, side), AutomationRegistry.CONDUIT_BUNDLE_ENTITY);
    }

    private static AutomationConfig.Conduits limits() { return BackpackConfig.get().automation().conduits(); }
    private static WorldNetworks world(ServerLevel level) {
        return CLOSED.contains(level) ? null : WORLDS.computeIfAbsent(level, WorldNetworks::new);
    }
    private static void endpointChanged(ServerLevel level, BlockEntity entity) {
        WorldNetworks world = WORLDS.get(level);
        if (world != null) world.endpointChanged(entity.getBlockPos());
    }
    public static void levelLoaded(ServerLevel level) { CLOSED.remove(level); }
    public static void levelUnloaded(ServerLevel level) {
        WORLDS.remove(level);
        CLOSED.add(level);
    }

    public static void blockEntityLoaded(BlockEntity entity, ServerLevel level) {
        if (entity instanceof ConduitBundleBlockEntity bundle) {
            // A chunk may not have reached FULL yet. Defer routing until the entity is current.
            WorldNetworks world = world(level);
            if (world != null) world.track(bundle);
        } else endpointChanged(level, entity);
    }

    public static void blockEntityUnloaded(BlockEntity entity, ServerLevel level) {
        if (entity instanceof ConduitBundleBlockEntity bundle) unregister(bundle);
        else endpointChanged(level, entity);
    }

    public static void chunkChanged(ServerLevel level, ChunkPos chunk, boolean loaded) {
        WorldNetworks world = WORLDS.get(level);
        if (world == null) return;
        world.chunkChanged(chunk, loaded);
    }

    public static void register(ConduitBundleBlockEntity bundle) {
        if (!(bundle.getLevel() instanceof ServerLevel level) || !bundle.current()) return;
        WorldNetworks world = world(level);
        if (world != null) world.track(bundle);
    }
    public static void unregister(ConduitBundleBlockEntity bundle) {
        if (!(bundle.getLevel() instanceof ServerLevel level)) return;
        WorldNetworks world = WORLDS.get(level);
        if (world != null && world.nodes.remove(bundle.getBlockPos().asLong(), bundle)) {
            world.chunks.track(bundle.getBlockPos(), false);
            for (ConduitKind kind : KINDS) if (bundle.has(kind)) world.lanes.get(kind).invalidateAround(bundle.getBlockPos());
        }
    }
    public static void changed(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        if (!(bundle.getLevel() instanceof ServerLevel level) || !bundle.current()) return;
        WorldNetworks world = world(level);
        if (world == null) return;
        world.track(bundle);
        world.lanes.get(kind).invalidateAround(bundle.getBlockPos());
    }
    public static void neighborChanged(ServerLevel level, BlockPos position) {
        WorldNetworks world = WORLDS.get(level);
        if (world != null) {
            ConduitBundleBlockEntity node = world.nodes.get(position.asLong());
            if (node != null) {
                // Link membership is owned by lane installation/mode and chunk lifecycle changes.
                // A redstone/comparator notification only needs to refresh adjacent machine slots.
                for (ConduitKind kind : KINDS) if (node.has(kind)) world.lanes.get(kind).refreshEndpoints(position);
            } else world.endpointChanged(position);
        }
    }
    static ConduitTopology.Component topology(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        var route = component(bundle, kind);
        return route == null ? null : route.topology;
    }

    public static int networkSize(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        Component component = component(bundle, kind);
        return component == null ? 0 : component.topology.size();
    }
    public static boolean oversized(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        Component component = component(bundle, kind);
        return component != null && component.topology.oversized();
    }
    private static Component component(ConduitBundleBlockEntity bundle, ConduitKind kind) {
        if (!(bundle.getLevel() instanceof ServerLevel level) || !bundle.current()) return null;
        WorldNetworks world = WORLDS.get(level);
        return world == null ? null : world.lanes.get(kind).component(bundle.getBlockPos().asLong());
    }

    /** A public tick entry is also useful to embedders; repeated calls share the same live tick allowance. */
    public static void tick(ServerLevel level) {
        WorldNetworks world = WORLDS.get(level);
        if (world != null && !CLOSED.contains(level)) world.tick();
    }

    static boolean powered(ConduitBundleBlockEntity entity) {
        if (!(entity.getLevel() instanceof ServerLevel level)) return false;
        WorldNetworks world = WORLDS.get(level);
        if (world == null) return false;
        // Vanilla conductor checks can inspect two blocks away. Do not let a gate load a border chunk.
        int range = ConduitChunkIndex.SIGNAL_RANGE;
        for (int x = -range; x <= range; x += range) for (int z = -range; z <= range; z += range)
            if (!world.loaded(entity.getBlockPos().offset(x, 0, z))) return false;
        return level.hasNeighborSignal(entity.getBlockPos());
    }

    public static ConduitVisualState describe(ConduitBundleBlockEntity bundle) {
        if (!(bundle.getLevel() instanceof ServerLevel level)) return bundle.visualState();
        if (!bundle.current()) return new ConduitVisualState(bundle.installedMask(), 0, 0, 0, 0, 0);
        WorldNetworks world = world(level);
        if (world == null) return ConduitVisualState.EMPTY;
        int connections = 0, endpoints = 0, extract = 0, insert = 0, neighbors = 0;
        for (Direction side : SIDES) {
            BlockPos target = bundle.getBlockPos().relative(side);
            LoadedEndpoint endpoint = world.endpoint(target);
            if (endpoint == null) continue;
            BlockEntity entity = endpoint.entity();
            if (entity instanceof ConduitBundleBlockEntity other) neighbors |= other.installedMask() << (side.ordinal() * 3);
            else if (endpoint.state().isAir()) continue;
            for (ConduitKind kind : KINDS) {
                if (!bundle.has(kind)) continue;
                int bit = ConduitVisualState.bit(kind, side);
                if (entity instanceof ConduitBundleBlockEntity other) {
                    if (bundle.mode(kind, side).connects() && other.has(kind) && other.mode(kind, side.getOpposite()).connects()) connections |= bit;
                } else {
                    Object storage = switch (kind) {
                        case ITEM -> endpoint.items(side.getOpposite());
                        case FLUID -> endpoint.fluids(side.getOpposite());
                        case ENERGY -> endpoint.energy(side.getOpposite());
                    };
                    if (storage == null || !supports(storage)) continue;
                    // A disabled external port retains a wrenchable tube, but no interface plate.
                    // Routing still checks the actual mode, independently of this public geometry.
                    connections |= bit;
                    ConduitMode mode = bundle.mode(kind, side);
                    if (mode.connects()) endpoints |= bit;
                    if (mode.extracts()) extract |= bit;
                    if (mode.inserts()) insert |= bit;
                }
            }
        }
        return new ConduitVisualState(bundle.installedMask(), connections, endpoints, extract, insert, neighbors);
    }

    private static boolean supports(Object storage) {
        return storage instanceof EnergyStorage energy ? energy.supportsInsertion() || energy.supportsExtraction()
                : storage instanceof Storage<?> resource && (resource.supportsInsertion() || resource.supportsExtraction());
    }

    private static long limit(ConduitKind kind) {
        return switch (kind) {
            case ITEM -> limits().itemsPerOperation();
            case FLUID -> FluidAmount.dropletsForMb(limits().fluidMbPerTick());
            case ENERGY -> limits().energyPerTick();
        };
    }
    private static int interval(ConduitKind kind) { return kind == ConduitKind.ITEM ? limits().itemIntervalTicks() : 1; }

    private static final class WorldNetworks {
        final ServerLevel level;
        final Long2ObjectOpenHashMap<ConduitBundleBlockEntity> nodes = new Long2ObjectOpenHashMap<>();
        final ConduitChunkIndex chunks = new ConduitChunkIndex();
        final EnumMap<ConduitKind, Lane> lanes = new EnumMap<>(ConduitKind.class);
        final EnumMap<ConduitKind, Map<Object, ConduitBudget>> budgets = new EnumMap<>(ConduitKind.class);
        long workTick = Long.MIN_VALUE;
        int workUsed;
        int firstComponent;
        int networkLimit;
        List<Component> routes;

        WorldNetworks(ServerLevel level) {
            this.level = level;
            for (ConduitKind kind : KINDS) { lanes.put(kind, new Lane(this, kind)); budgets.put(kind, new HashMap<>()); }
        }
        void track(ConduitBundleBlockEntity bundle) {
            ConduitBundleBlockEntity previous = nodes.put(bundle.getBlockPos().asLong(), bundle);
            if (previous == null) chunks.track(bundle.getBlockPos(), true);
            if (previous != bundle) for (ConduitKind kind : KINDS)
                if (bundle.has(kind) || previous != null && previous.has(kind)) lanes.get(kind).invalidateAround(bundle.getBlockPos());
        }
        LoadedEndpoint endpoint(BlockPos position) {
            return chunks.unloading(position) ? null : LoadedEndpoint.at(level, position);
        }
        boolean loaded(BlockPos position) { return endpoint(position) != null; }
        void invalidateAll() { for (Lane lane : lanes.values()) lane.invalidate(); }
        void endpointChanged(BlockPos position) {
            for (Direction side : SIDES) {
                ConduitBundleBlockEntity adjacent = nodes.get(position.relative(side).asLong());
                if (adjacent != null) for (ConduitKind kind : KINDS)
                    if (adjacent.has(kind) && adjacent.mode(kind, side.getOpposite()).connects())
                        lanes.get(kind).refreshEndpoints(adjacent.getBlockPos());
            }
        }
        void chunkChanged(ChunkPos chunk, boolean loaded) {
            var nearby = chunks.changed(chunk, loaded);
            if (nearby.isEmpty()) return;
            EnumMap<ConduitKind, LongArrayList> affected = new EnumMap<>(ConduitKind.class);
            for (long id : nearby) {
                ConduitBundleBlockEntity node = nodes.get(id);
                if (node == null || !ConduitChunkIndex.touchesFace(node.getBlockPos(), chunk)) continue;
                for (ConduitKind kind : KINDS) if (node.has(kind))
                    affected.computeIfAbsent(kind, ignored -> new LongArrayList()).add(id);
            }
            affected.forEach((kind, positions) -> lanes.get(kind).invalidate(positions));
        }
        boolean takeWork() {
            long now = level.getGameTime();
            if (workTick != now) { workTick = now; workUsed = 0; }
            if (workUsed >= limits().maximumEndpointVisitsPerTick()) return false;
            workUsed++;
            return true;
        }
        ConduitBudget budget(ConduitKind kind, Object identity) {
            ConduitBudget result = budgets.get(kind).computeIfAbsent(identity, ignored -> new ConduitBudget());
            result.touched = level.getGameTime();
            return result;
        }
        Object endpointIdentity(BlockPos position) {
            LoadedEndpoint endpoint = endpoint(position);
            if (endpoint == null) return null;
            BlockEntity entity = endpoint.entity();
            if (entity instanceof ConduitBundleBlockEntity) return null;
            return entity == null ? position : entity;
        }
        boolean automaticEnergyStorage(Object identity) {
            BlockPos position = identity instanceof BlockEntity entity ? entity.getBlockPos() : (BlockPos) identity;
            if (!identity.equals(endpointIdentity(position))) return false;
            boolean receives = false, exports = false;
            // Some batteries expose separate input-only and output-only faces. Classify their
            // connected physical endpoint, not whichever single facade this route happened to find.
            for (Direction face : SIDES) {
                BlockPos neighbor = position.relative(face);
                ConduitBundleBlockEntity bundle = nodes.get(neighbor.asLong());
                if (bundle == null || !loaded(neighbor) || !bundle.current() || !bundle.has(ConduitKind.ENERGY)) continue;
                ConduitMode mode = bundle.mode(ConduitKind.ENERGY, face.getOpposite());
                if (!mode.connects()) continue;
                EnergyStorage storage = EnergyStorage.SIDED.find(level, position, face);
                if (storage == null) continue;
                receives |= mode.inserts() && storage.supportsInsertion();
                exports |= mode.extracts() && storage.supportsExtraction();
                if (receives && exports) return true;
            }
            return false;
        }
        void tick() {
            if (networkLimit != limits().maximumNetworkNodes()) { networkLimit = limits().maximumNetworkNodes(); invalidateAll(); }
            for (Lane lane : lanes.values()) lane.advance(limits().maximumEndpointVisitsPerTick());
            if (routes == null) {
                routes = lanes.values().stream().flatMap(lane -> lane.components.values().stream())
                        .filter(Component::routable).sorted(ROUTE_ORDER).toList();
            }
            // Callbacks during transfers may invalidate the next schedule. Finish using this snapshot.
            if (!routes.isEmpty()) route(routes);
            if (level.getGameTime() % 200 == 0) {
                long oldest = level.getGameTime() - Math.max(1_200, limits().itemIntervalTicks());
                for (Map<Object, ConduitBudget> values : budgets.values()) values.values().removeIf(value -> value.touched < oldest);
            }
        }
        private void route(List<Component> active) {
            // Resume at the first unpaid component. Reset counts lazily so a small work
            // limit need not walk all networks, or retry short source lists in the same tick.
            long tick = level.getGameTime();
            firstComponent %= active.size();
            int skipped = 0;
            while (skipped < active.size()) {
                Component component = active.get(firstComponent);
                if (component.routeTick != tick) {
                    component.routeTick = tick;
                    component.unvisited = component.sources.size();
                }
                if (component.unvisited > 0) {
                    if (!takeWork()) break;
                    component.unvisited -= component.attempt(component.unvisited);
                    skipped = 0;
                } else {
                    skipped++;
                }
                firstComponent = (firstComponent + 1) % active.size();
            }
        }
    }

    private static final class Lane {
        final WorldNetworks world;
        final ConduitKind kind;
        final Map<ConduitTopology.Component, Component> components = new IdentityHashMap<>();
        long generation;
        ConduitTopology topology;

        Lane(WorldNetworks world, ConduitKind kind) { this.world = world; this.kind = kind; }
        void invalidate() { generation++; topology = null; components.clear(); world.routes = null; }
        void invalidateAround(BlockPos position) {
            if (topology == null) return;
            var affected = new LongArrayList(1 + SIDES.length);
            affected.add(position.asLong());
            for (Direction side : SIDES) affected.add(position.relative(side).asLong());
            invalidate(affected);
        }
        void invalidate(LongArrayList affected) {
            if (topology == null || affected.isEmpty()) return;
            for (ConduitTopology.Component previous : topology.invalidate(affected)) {
                Component component = components.remove(previous);
                if (component != null) {
                    component.invalidated = true;
                    world.routes = null;
                }
            }
        }
        void refreshEndpoints(BlockPos position) {
            Component component = component(position.asLong());
            if (component != null && component.live()) component.refreshEndpoints(position.asLong());
        }
        boolean present(long position) {
            ConduitBundleBlockEntity entity = world.nodes.get(position);
            return entity != null && entity.has(kind) && world.loaded(entity.getBlockPos()) && entity.current();
        }
        long[] adjacent(long position) {
            ConduitBundleBlockEntity entity = world.nodes.get(position);
            if (entity == null) return new long[0];
            long[] result = new long[SIDES.length];
            int count = 0;
            for (Direction side : SIDES) {
                if (!entity.mode(kind, side).connects()) continue;
                long neighbor = entity.getBlockPos().relative(side).asLong();
                // Topology checks presence before enqueuing. Only inspect the stored link mode here.
                ConduitBundleBlockEntity other = world.nodes.get(neighbor);
                if (other != null && other.mode(kind, side.getOpposite()).connects()) result[count++] = neighbor;
            }
            return count == result.length ? result : java.util.Arrays.copyOf(result, count);
        }
        void advance(int work) {
            if (topology == null) {
                var roots = LongArrayList.wrap(world.nodes.keySet().longStream().filter(this::present).sorted().toArray());
                topology = new ConduitTopology(roots, limits().maximumNetworkNodes(), this::present, this::adjacent);
            }
            if (!topology.complete()) for (ConduitTopology.Component discovered : topology.advance(work))
                components.put(discovered, new Component(this, discovered, generation));
        }
        Component component(long position) { return topology == null ? null : components.get(topology.component(position)); }
    }

    private static final class Endpoint {
        final Component component;
        final ConduitBundleBlockEntity conduit;
        final Direction side;
        final BlockPos position;
        final long installedGeneration;
        final BlockApiCache<?, Direction> cache;
        Iterator<? extends StorageView<?>> scan;
        Object scanIdentity;
        Storage<?> scanStorage;
        StorageView<?> pending;
        int attemptedTargets;
        int slotCursor;
        int pendingSlot = -1;

        Endpoint(Component component, ConduitBundleBlockEntity conduit, Direction side) {
            this.component = component;
            this.conduit = conduit;
            this.side = side;
            position = conduit.getBlockPos().relative(side);
            installedGeneration = conduit.laneGeneration(component.lane.kind);
            ServerLevel level = component.lane.world.level;
            cache = switch (component.lane.kind) {
                case ITEM -> BlockApiCache.create(ItemStorage.SIDED, level, position);
                case FLUID -> BlockApiCache.create(FluidStorage.SIDED, level, position);
                case ENERGY -> BlockApiCache.create(EnergyStorage.SIDED, level, position);
            };
        }
        Object identity() {
            Lane lane = component.lane;
            if (!component.live() || !conduit.current() || !conduit.has(lane.kind)
                    || conduit.laneGeneration(lane.kind) != installedGeneration) return null;
            return lane.world.endpointIdentity(position);
        }
        Located locate() {
            Object identity = identity();
            if (identity == null) return null;
            BlockState state = component.lane.world.level.getBlockState(position);
            if (state.isAir()) return null;
            Object storage = cache.find(state, side.getOpposite());
            return storage == null ? null : new Located(this, storage, identity, state);
        }
        StorageView<?> nextView(Storage<?> storage, Object identity, Predicate<TransferVariant<?>> accepts) {
            if (!java.util.Objects.equals(scanIdentity, identity)) {
                scan = null; scanStorage = null; pending = null; pendingSlot = -1; slotCursor = 0; attemptedTargets = 0;
            }
            scanIdentity = identity;
            if (storage instanceof SlottedStorage<?> slots) {
                // A fresh wrapper may be returned at every lookup. Retain only the slot ordinal,
                // never an old provider's view, and use direct indexing for bounded high-slot scans.
                scan = null;
                scanStorage = storage;
                pending = null;
                int count = slots.getSlotCount();
                if (count == 0) { pendingSlot = -1; return null; }
                if (pendingSlot >= 0 && pendingSlot < count) {
                    StorageView<?> view = slots.getSlot(pendingSlot);
                    if (eligible(view, accepts)) return view;
                }
                pendingSlot = -1;
                attemptedTargets = 0;
                for (int checked = 0; checked < Math.min(64, count); checked++) {
                    int index = Math.floorMod(slotCursor, count);
                    slotCursor = (index + 1) % count;
                    StorageView<?> view = slots.getSlot(index);
                    if (eligible(view, accepts)) { pendingSlot = index; return view; }
                }
                return null;
            }
            if (scanStorage != storage) {
                scan = null; pending = null; pendingSlot = -1; attemptedTargets = 0;
                scanStorage = storage;
            }
            if (pending != null && eligible(pending, accepts)) return pending;
            if (scan == null || !scan.hasNext()) scan = storage.iterator();
            attemptedTargets = 0;
            for (int checked = 0; checked < 64 && scan.hasNext(); checked++) {
                pending = scan.next();
                if (eligible(pending, accepts)) return pending;
            }
            pending = null;
            return null;
        }
        private boolean eligible(StorageView<?> view, Predicate<TransferVariant<?>> accepts) {
            return !view.isResourceBlank() && view.getAmount() > 0
                    && view.getResource() instanceof TransferVariant<?> resource && accepts.test(resource);
        }
        void triedView(boolean moved) {
            if (moved || ++attemptedTargets >= component.destinations.size()) { pending = null; pendingSlot = -1; attemptedTargets = 0; }
        }
    }

    private record Located(Endpoint endpoint, Object storage, Object identity, BlockState state) {
        ConduitMode mode() { return endpoint.conduit.mode(endpoint.component.lane.kind, endpoint.side); }
        boolean accepts(TransferVariant<?> resource) {
            return endpoint.conduit.accepts(endpoint.component.lane.kind, endpoint.side, resource);
        }
        boolean acceptsInsertion(TransferVariant<?> resource) {
            return current() && mode().inserts() && accepts(resource);
        }
        boolean current() {
            // A block without an entity uses the endpoint's fixed position and must keep its state.
            return endpoint.identity() == identity && (identity instanceof BlockEntity
                    || endpoint.component.lane.world.level.getBlockState(endpoint.position) == state);
        }
    }

    private static final class Cursor extends SnapshotParticipant<Integer> {
        int next;
        int choose(int size, TransactionContext transaction) {
            if (size < 1) throw new IllegalArgumentException("Empty route list");
            updateSnapshots(transaction);
            int chosen = Math.floorMod(next, size);
            next = (chosen + 1) % size;
            return chosen;
        }
        @Override protected Integer createSnapshot() { return next; }
        @Override protected void readSnapshot(Integer value) { next = value; }
    }

    private static final class Component {
        final Lane lane;
        final ConduitTopology.Component topology;
        final long generation;
        final List<Endpoint> sources = new ArrayList<>();
        final List<Endpoint> destinations = new ArrayList<>();
        final Map<Long, Endpoint[]> endpointsByNode = new HashMap<>();
        final Map<Object, Cursor> destinationsBySource = new HashMap<>();
        int sourceIndex;
        long routeTick = Long.MIN_VALUE;
        int unvisited;
        boolean routing;
        boolean invalidated;
        long lastFailure = Long.MIN_VALUE;

        Component(Lane lane, ConduitTopology.Component topology, long generation) {
            this.lane = lane;
            this.topology = topology;
            this.generation = generation;
            if (topology.oversized()) return;
            for (long node : topology.nodes()) refreshEndpoints(node);
        }
        boolean live() { return !invalidated && lane.generation == generation && !topology.oversized() && !CLOSED.contains(lane.world.level); }
        boolean routable() { return live() && !sources.isEmpty() && !destinations.isEmpty(); }
        void refreshEndpoints(long node) {
            boolean wasRoutable = routable();
            ConduitBundleBlockEntity entity = lane.world.nodes.get(node);
            if (entity == null) return;
            Endpoint[] endpoints = endpointsByNode.computeIfAbsent(node, ignored -> new Endpoint[SIDES.length]);
            for (Direction side : SIDES) {
                BlockPos target = entity.getBlockPos().relative(side);
                LoadedEndpoint neighbor = entity.mode(lane.kind, side).connects() ? lane.world.endpoint(target) : null;
                boolean present = neighbor != null && !neighbor.state().isAir()
                        && !(neighbor.entity() instanceof ConduitBundleBlockEntity);
                Endpoint endpoint = endpoints[side.ordinal()];
                if (!present && endpoint != null) {
                    sources.remove(endpoint); destinations.remove(endpoint); endpoints[side.ordinal()] = null;
                } else if (present && endpoint == null) {
                    endpoint = new Endpoint(this, entity, side);
                    endpoints[side.ordinal()] = endpoint;
                    if (entity.mode(lane.kind, side).extracts()) sources.add(endpoint);
                    if (entity.mode(lane.kind, side).inserts()) destinations.add(endpoint);
                }
            }
            if (wasRoutable != routable()) lane.world.routes = null;
            pruneSourceCursors();
        }
        private void pruneSourceCursors() {
            // Endpoint refresh deliberately preserves this component. Do not let that retain every
            // replaced machine forever, or reset the destination cursor of a still-live source.
            destinationsBySource.keySet().removeIf(source -> {
                BlockPos position = source instanceof BlockEntity blockEntity ? blockEntity.getBlockPos() : (BlockPos) source;
                LoadedEndpoint current = lane.world.endpoint(position);
                if (current == null) return true;
                return source instanceof BlockEntity previous ? current.entity() != previous
                        : current.entity() != null || current.state().isAir();
            });
        }
        int attempt(int maximumSources) {
            if (routing || !routable()) return 1;
            int visited = 0;
            while (visited < Math.min(maximumSources, sources.size())) {
                // The caller paid for the first source. Inert faces do not consume the whole
                // component turn, but every additional physical probe still costs shared work.
                if (visited > 0 && !lane.world.takeWork()) return visited;
                visited++;
                sourceIndex = Math.floorMod(sourceIndex, sources.size());
                Endpoint source = sources.get(sourceIndex);
                sourceIndex = (sourceIndex + 1) % sources.size();
                if (source.identity() == null || !source.conduit.extracts(lane.kind, source.side)) continue;
                Located located = source.locate();
                if (located == null) continue;
                boolean extracts;
                try {
                    extracts = lane.kind == ConduitKind.ENERGY
                            ? located.storage instanceof EnergyStorage energy && energy.supportsExtraction() && energy.getAmount() > 0
                            : located.storage instanceof Storage<?> storage && storage.supportsExtraction();
                } catch (RuntimeException failure) {
                    failure(failure);
                    continue;
                }
                if (!extracts) continue;
                long maximum = sourceAllowance(located.identity());
                if (maximum == 0) continue;
                routing = true;
                try (Transaction transaction = Transaction.openOuter()) {
                    if (lane.kind == ConduitKind.ENERGY && located.storage instanceof EnergyStorage energy)
                        energy(located, energy, maximum, transaction);
                    else if (located.storage instanceof Storage<?> storage)
                        resource(located, storage, maximum, transaction);
                    if (live()) transaction.commit();
                } catch (RuntimeException failure) { failure(failure); }
                finally { routing = false; }
                return visited;
            }
            return visited;
        }
        private Located target(Object source, TransactionContext transaction) {
            if (destinations.isEmpty()) return null;
            Cursor cursor = destinationsBySource.computeIfAbsent(source, ignored -> new Cursor());
            for (int probe = 0; probe < destinations.size(); probe++) {
                // The scheduler/forwarder already paid for the first probe. Extra skips still
                // consume the shared work budget, even when the enclosing transfer is aborted.
                if (probe > 0 && !lane.world.takeWork()) return null;
                Endpoint endpoint = destinations.get(cursor.choose(destinations.size(), transaction));
                if (!endpoint.conduit.mode(lane.kind, endpoint.side).inserts()) continue;
                Located located = endpoint.locate();
                if (located == null || source.equals(located.identity())) continue;
                boolean inserts = lane.kind == ConduitKind.ENERGY
                        ? located.storage instanceof EnergyStorage energy && energy.supportsInsertion()
                        : located.storage instanceof Storage<?> storage && storage.supportsInsertion();
                if (inserts) return located;
            }
            return null;
        }
        private long sourceAllowance(Object identity) {
            long now = lane.world.level.getGameTime();
            ConduitBudget budget = lane.world.budget(lane.kind, identity);
            return budget.receivedThisTick(now) ? 0 : budget.available(now, limit(lane.kind), interval(lane.kind));
        }
        private long maximum(Located target, long requested) {
            if (target == null) return 0;
            long now = lane.world.level.getGameTime();
            return Math.min(requested, lane.world.budget(lane.kind, target.identity()).available(now, limit(lane.kind), interval(lane.kind)));
        }
        private void charge(Located source, Located target, long amount, TransactionContext tx) {
            charge(source.identity(), source.endpoint.conduit, source.endpoint.side, target, amount, tx);
        }
        private void charge(Object source, ConduitBundleBlockEntity entry, Direction from, Located target,
                            long amount, TransactionContext transaction) {
            if (amount == 0) return;
            long now = lane.world.level.getGameTime();
            lane.world.budget(lane.kind, source).charge(now, amount, interval(lane.kind), false, transaction);
            lane.world.budget(lane.kind, target.identity()).charge(now, amount, interval(lane.kind), true, transaction);
            entry.recordFlow(lane.kind, from, false, transaction);
            target.endpoint.conduit.recordFlow(lane.kind, target.endpoint.side, true, transaction);
        }
        @SuppressWarnings("unchecked")
        private void resource(Located source, Storage<?> sourceStorage, long requested, TransactionContext transaction) {
            Located target = target(source.identity(), transaction);
            long maximum = maximum(target, requested);
            if (maximum == 0 || !(target.storage instanceof Storage<?> storage) || !storage.supportsInsertion()) return;
            // Filter while scanning, not after selecting the first resource. Fresh wrapper providers
            // must not repeatedly return a denied first slot and hide allowed later items or tanks.
            // Both endpoints use the same lane's API, so their variant types agree.
            StorageView<TransferVariant<?>> view = (StorageView<TransferVariant<?>>) source.endpoint.nextView(
                    sourceStorage, source.identity(), resource -> source.accepts(resource) && target.accepts(resource));
            if (view == null) return;
            TransferVariant<?> resource = view.getResource();
            Storage<TransferVariant<?>> sink = (Storage<TransferVariant<?>>) storage;
            long moved = ResourceTransfers.move(
                    (amount, tx) -> view.extract(resource, amount, tx),
                    (amount, tx) -> sink.insert(resource, amount, tx), maximum,
                    () -> source.current() && source.endpoint.conduit.extracts(lane.kind, source.endpoint.side)
                            && source.accepts(resource) && target.acceptsInsertion(resource), transaction);
            charge(source, target, moved, transaction);
            source.endpoint.triedView(moved > 0);
        }
        private void energy(Located source, EnergyStorage storage, long requested, TransactionContext transaction) {
            Located target = target(source.identity(), transaction);
            long maximum = maximum(target, requested);
            if (maximum == 0 || !(target.storage instanceof EnergyStorage sink) || !sink.supportsInsertion()) return;
            // Two automatic storage ports must not shuttle charge back and forth. Explicit EXTRACT/INSERT modes opt in.
            if (source.mode() == ConduitMode.BOTH && target.mode() == ConduitMode.BOTH
                    && lane.world.automaticEnergyStorage(source.identity()) && lane.world.automaticEnergyStorage(target.identity())) return;
            long moved = ResourceTransfers.move(storage::extract, sink::insert, maximum,
                    () -> source.current() && target.current(), transaction);
            charge(source, target, moved, transaction);
        }
        private void failure(RuntimeException failure) {
            long now = lane.world.level.getGameTime();
            if (lastFailure == Long.MIN_VALUE || now - lastFailure >= 200) {
                LOGGER.warn("Aborted {} conduit transfer near {}", lane.kind, BlockPos.of(topology.nodes().getLong(0)), failure);
                lastFailure = now;
            }
        }
    }

    private abstract static class ForwardPort {
        final ConduitBundleBlockEntity entity;
        final ConduitKind kind;
        final Direction side;
        final BlockPos sourcePosition;
        final long generation;

        ForwardPort(ConduitBundleBlockEntity entity, ConduitKind kind, Direction side) {
            this.entity = entity;
            this.kind = kind;
            this.side = side;
            sourcePosition = entity.getBlockPos().relative(side);
            generation = entity.laneGeneration(kind);
        }
        boolean current() {
            return entity.current() && entity.has(kind) && entity.laneGeneration(kind) == generation
                    && entity.extracts(kind, side);
        }
        public final boolean supportsExtraction() { return false; }
        public final boolean supportsInsertion() {
            if (entity.getLevel() != null && entity.getLevel().isClientSide()) {
                return !entity.isRemoved() && entity.has(kind) && entity.mode(kind, side).extracts()
                        && entity.getLevel().isLoaded(entity.getBlockPos())
                        && entity.getLevel().getBlockEntity(entity.getBlockPos()) == entity;
            }
            return current();
        }
        private boolean sourceCurrent(Component component, Object source, TransferVariant<?> resource) {
            return current() && component.live() && source.equals(component.lane.world.endpointIdentity(sourcePosition))
                    && (kind == ConduitKind.ENERGY || entity.accepts(kind, side, resource));
        }
        /** Energy has no variant. All three lanes share the same work, budget and rollback rules. */
        @SuppressWarnings("unchecked")
        final <T extends TransferVariant<?>> long forward(T resource, long maximum, TransactionContext parent) {
            if (maximum == 0 || !current()) return 0;
            Component component = component(entity, kind);
            if (component == null || !component.live() || component.routing || component.destinations.isEmpty()) return 0;
            boolean energy = kind == ConduitKind.ENERGY;
            if (!energy && !entity.accepts(kind, side, resource)) return 0;
            WorldNetworks world = component.lane.world;
            Object source = world.endpointIdentity(sourcePosition);
            if (source == null) return 0;
            long offered = Math.min(maximum, component.sourceAllowance(source));
            if (offered == 0) return 0;
            boolean automaticStorage = energy && entity.mode(kind, side) == ConduitMode.BOTH && world.automaticEnergyStorage(source);
            component.routing = true;
            try (Transaction transaction = parent.openNested()) {
                long inserted = 0;
                List<Located> filteredTargets = energy ? List.of() : new ArrayList<>();
                for (int attempt = 0; attempt < component.destinations.size() && inserted < offered && world.takeWork(); attempt++) {
                    if (!energy && !sourceCurrent(component, source, resource)) return 0;
                    Located target = component.target(source, transaction);
                    long request = component.maximum(target, offered - inserted);
                    if (request == 0) continue;
                    long accepted;
                    if (energy) {
                        if (!(target.storage instanceof EnergyStorage storage) || !storage.supportsInsertion()) continue;
                        if (automaticStorage && target.mode() == ConduitMode.BOTH && world.automaticEnergyStorage(target.identity())) continue;
                        accepted = storage.insert(request, transaction);
                    } else {
                        if (!(target.storage instanceof Storage<?> storage) || !storage.supportsInsertion()
                                || !target.acceptsInsertion(resource)) continue;
                        accepted = ((Storage<T>) storage).insert(resource, request, transaction);
                    }
                    if (accepted < 0 || accepted > request) return 0;
                    if (energy ? !target.current() : !target.acceptsInsertion(resource)) return 0;
                    if (!sourceCurrent(component, source, resource)) return 0;
                    component.charge(source, entity, side, target, accepted, transaction);
                    if (!energy && accepted > 0) filteredTargets.add(target);
                    inserted += accepted;
                }
                // A later destination callback may edit a policy on an earlier accepted destination.
                if (!sourceCurrent(component, source, resource)) return 0;
                for (Located target : filteredTargets) if (!target.acceptsInsertion(resource)) return 0;
                transaction.commit();
                return inserted;
            } catch (RuntimeException failure) { component.failure(failure); return 0; }
            finally { component.routing = false; }
        }
    }

    private static final class ForwardStorage<T extends TransferVariant<?>> extends ForwardPort implements Storage<T> {
        ForwardStorage(ConduitBundleBlockEntity entity, ConduitKind kind, Direction side) { super(entity, kind, side); }
        @Override public long extract(T resource, long maximum, TransactionContext transaction) {
            StoragePreconditions.notBlankNotNegative(resource, maximum);
            return 0;
        }
        @Override public Iterator<StorageView<T>> iterator() { return Collections.emptyIterator(); }
        @Override public long insert(T resource, long maximum, TransactionContext parent) {
            StoragePreconditions.notBlankNotNegative(resource, maximum);
            return forward(resource, maximum, parent);
        }
    }

    private static final class ForwardEnergy extends ForwardPort implements EnergyStorage {
        ForwardEnergy(ConduitBundleBlockEntity entity, Direction side) { super(entity, ConduitKind.ENERGY, side); }
        @Override public long getAmount() { return 0; }
        @Override public long getCapacity() { return current() ? limit(kind) : 0; }
        @Override public long extract(long maximum, TransactionContext transaction) {
            if (maximum < 0) throw new IllegalArgumentException("Negative energy extraction");
            return 0;
        }
        @Override public long insert(long maximum, TransactionContext parent) {
            if (maximum < 0) throw new IllegalArgumentException("Negative energy insertion");
            return forward(null, maximum, parent);
        }
    }
}
