package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackTraversal;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.storage.BagComponents;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.storage.InventorySnapshot;
import com.mojang.authlib.GameProfile;
import com.kadamitas.fabricatedbackpacks.platform.WorldAccess;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class PumpRuntime {
    private static final Direction[] SIDES = Direction.values();
    private static final GameProfile PROFILE = new GameProfile(
            UUID.nameUUIDFromBytes("fabricated_backpacks:pump".getBytes(StandardCharsets.UTF_8)), "[Backpack]");

    private PumpRuntime() {}

    static void tick(BagInventory bag, InstalledUpgrade upgrade, ServerLevel level, BlockPos position, LivingEntity carrier) {
        CompoundTag settings = bag.settings(upgrade);
        long now = level.getGameTime();
        var rules = BackpackConfig.get().upgrades().pump();
        long next = settings.getLongOr("next_work", 0);
        if (!settings.getBooleanOr("enabled", true) || now < next && next - now <= Math.max(rules.idleTicks(),
                rules.handlerTicks() + rules.worldRange() * rules.worldRange())) return;
        boolean advanced = upgrade.kind() == UpgradeKind.ADVANCED_PUMP;
        boolean output = settings.getStringOr("direction", "input").equals("output");
        PumpFilter filter = new PumpFilter(bag, upgrade, settings);
        long fastUntil = settings.getLongOr("fast_until", 0);
        int cooldown = fastUntil > now && fastUntil - now <= rules.handGraceTicks() ? rules.handTicks() : rules.idleTicks();
        if (advanced && settings.getBooleanOr("hands", true) && hands(bag, level, position, carrier, output, filter, settings.getBooleanOr("held_bags", true))) {
            bag.updateSettings(upgrade, tag -> tag.putLong("fast_until", now + rules.handGraceTicks()));
            cooldown = rules.handTicks();
        } else if (settings.getBooleanOr("handlers", true) && handlers(bag, level, position, output, filter)) {
            cooldown = rules.handlerTicks();
        } else if (advanced && settings.getBooleanOr("world", false)) {
            ServerPlayer actor = carrier instanceof ServerPlayer player ? player : WorldAccess.pumpPlayer(level, PROFILE);
            if (actor != carrier) actor.setPos(net.minecraft.world.phys.Vec3.atCenterOf(position));
            int distance = output ? worldOutput(bag, level, position, actor, filter)
                    : worldInput(bag, level, position, actor, filter);
            if (distance >= 0) cooldown = rules.handlerTicks() + distance;
        }
        int delay = cooldown;
        bag.updateSettings(upgrade, tag -> tag.putLong("next_work", now + delay));
    }

    static void action(BagInventory bag, InstalledUpgrade upgrade, String action) {
        bag.updateSettings(upgrade, tag -> {
            if (action.equals("direction")) {
                tag.putString("direction", tag.getStringOr("direction", "input").equals("input") ? "output" : "input");
            } else if (action.equals("handlers")) {
                tag.putBoolean("handlers", !tag.getBooleanOr("handlers", true));
            } else if (upgrade.kind() == UpgradeKind.ADVANCED_PUMP && (action.equals("hands") || action.equals("held_bags"))) {
                tag.putBoolean(action, !tag.getBooleanOr(action, true));
            } else if (upgrade.kind() == UpgradeKind.ADVANCED_PUMP && action.equals("world")) {
                tag.putBoolean("world", !tag.getBooleanOr("world", false));
            }
        });
    }

    private static boolean handlers(BagInventory bag, ServerLevel level, BlockPos position,
                                    boolean output, Predicate<FluidVariant> filter) {
        Storage<FluidVariant> internal = ResourceRuntime.fluidStorage(bag);
        for (Direction side : SIDES) {
            LoadedEndpoint target = ResourceRuntime.connectionTarget(level, position, side);
            if (target == null) continue;
            Storage<FluidVariant> external = target.fluids(side.getOpposite());
            if (pump(internal, external, output, filter, () -> target.current() && ResourceRuntime.allowed(target))) return true;
        }
        return false;
    }

    private static boolean hands(BagInventory bag, ServerLevel level, BlockPos position, LivingEntity carrier,
                                 boolean output, PumpFilter filter, boolean includeBags) {
        List<? extends Player> players = carrier instanceof Player player ? List.of(player)
                : level.getEntitiesOfClass(ServerPlayer.class, new AABB(position).inflate(BackpackConfig.get().upgrades().pump().playerRange()),
                        player -> player.isAlive() && !player.isSpectator());
        Storage<FluidVariant> internal = ResourceRuntime.fluidStorage(bag);
        for (Player player : players) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack held = player.getItemInHand(hand);
                if (held.getCount() != 1 || (!includeBags && BackpackRegistry.isBackpack(held)) || sameBag(bag, held)) continue;
                Storage<FluidVariant> external = ContainerItemContext.ofPlayerHand(player, hand).find(FluidStorage.ITEM);
                if (pump(internal, external, output, filter.forHand(held), () -> true)) return true;
            }
        }
        return false;
    }

    private static boolean pump(Storage<FluidVariant> internal, Storage<FluidVariant> external,
                                boolean output, Predicate<FluidVariant> filter, BooleanSupplier current) {
        return ResourceContainers.moveFluid(output ? internal : external, output ? external : internal, filter, current) > 0;
    }

    /** Queue each connected cell once, in face order, and keep the state that led us there. */
    private static final class FluidSearch {
        private final ServerLevel level;
        private final BlockPos origin;
        private final int radiusSquared;
        private final ArrayDeque<LoadedEndpoint> pending = new ArrayDeque<>();
        private final Set<BlockPos> visited = new HashSet<>();

        FluidSearch(ServerLevel level, BlockPos origin, int range) {
            this.level = level;
            this.origin = origin;
            radiusSquared = range * range;
            enqueue(origin, null);
        }

        void enqueue(BlockPos center, Fluid required) {
            for (Direction side : SIDES) {
                BlockPos next = center.relative(side);
                if (origin.distSqr(next) >= radiusSquared || visited.contains(next)) continue;
                LoadedEndpoint cell = LoadedEndpoint.at(level, next);
                if (cell != null && !cell.state().getFluidState().isEmpty()) {
                    // Another adjacent fluid may still reach this cell from its own branch.
                    if (required != null && cell.state().getFluidState().getType() != required) continue;
                    pending.addLast(cell);
                }
                visited.add(next);
            }
        }
    }

    private static int worldInput(BagInventory bag, ServerLevel level, BlockPos origin,
                                  ServerPlayer actor, Predicate<FluidVariant> filter) {
        FluidSearch search = new FluidSearch(level, origin, BackpackConfig.get().upgrades().pump().worldRange());
        Storage<FluidVariant> tanks = ResourceRuntime.fluids(bag, false);
        while (!search.pending.isEmpty()) {
            LoadedEndpoint cell = search.pending.removeFirst();
            var state = cell.state().getFluidState();
            FluidVariant fluid = FluidVariant.of(state.getType());
            if (!filter.test(fluid) || !cell.current()) continue;
            if (cell.state().getBlock() instanceof LiquidBlock && state.isSource() && permitted(bag, actor, cell)) {
                try (Transaction transaction = Transaction.openOuter()) {
                    if (tanks.insert(fluid, FluidConstants.BUCKET, transaction) == FluidConstants.BUCKET && cell.current()
                            && new WorldFluidChange(level, cell.position()).set(Blocks.AIR.defaultBlockState(), transaction)) {
                        transaction.commit();
                        return (int) origin.distSqr(cell.position());
                    }
                }
            }
            search.enqueue(cell.position(), state.getType());
        }
        return -1;
    }

    private static int worldOutput(BagInventory bag, ServerLevel level, BlockPos origin,
                                   ServerPlayer actor, Predicate<FluidVariant> filter) {
        Storage<FluidVariant> tanks = ResourceRuntime.fluids(bag, false);
        FluidVariant fluid = StorageUtil.findStoredResource(tanks,
                candidate -> candidate.getFluid() instanceof FlowingFluid && filter.test(candidate)
                        && candidate.getComponentsPatch().isEmpty());
        if (fluid == null) return -1;
        for (Direction side : SIDES) {
            if (side == Direction.UP) continue;
            LoadedEndpoint cell = LoadedEndpoint.at(level, origin.relative(side));
            if (cell == null || !permitted(bag, actor, cell)) continue;
            BlockPos target = cell.position();
            BlockState state = cell.state();
            if (!state.isAir() && (!(state.getBlock() instanceof LiquidBlock) || state.getFluidState().isSource())) continue;
            boolean evaporates = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, target)
                    && BuiltInRegistries.FLUID.wrapAsHolder(fluid.getFluid()).is(FluidTags.WATER);
            try (Transaction transaction = Transaction.openOuter()) {
                if (tanks.extract(fluid, FluidConstants.BUCKET, transaction) != FluidConstants.BUCKET || !cell.current()) continue;
                if (!evaporates && !new WorldFluidChange(level, target)
                        .set(fluid.getFluid().defaultFluidState().createLegacyBlock(), transaction)) continue;
                transaction.commit();
            }
            if (evaporates) {
                level.playSound(null, target, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, target.getX() + 0.5, target.getY() + 0.5,
                        target.getZ() + 0.5, 8, 0.25, 0.25, 0.25, 0);
            }
            return 1;
        }
        return -1;
    }

    private static boolean permitted(BagInventory bag, ServerPlayer actor, LoadedEndpoint target) {
        return actor.isAlive() && !actor.isSpectator() && target.level().mayInteract(actor, target.position())
                && actor.mayUseItemAt(target.position(), Direction.UP, bag.stack())
                && WorldAccess.allowBreak(actor, target)
                && target.current();
    }

    static boolean sameBag(BagInventory bag, ItemStack item) {
        if (!BackpackRegistry.isBackpack(item)) return false;
        String identity = item.getOrDefault(BagComponents.IDENTITY, "");
        if (bag.stack() == item || !identity.isEmpty() && BackpackTraversal.inventoryBags(bag).stream()
                .anyMatch(node -> identity.equals(node.inventory().identity()))) return true;
        // A child pump must also reject a context containing its outer bag: exchanging
        // that context while mutating the child would create two copies of one resource.
        return item.getOrDefault(BagComponents.CONTENTS, InventorySnapshot.EMPTY).entries().stream()
                .map(entry -> entry.create()).filter(BackpackRegistry::isBackpack)
                .anyMatch(child -> bag.identity().equals(child.getOrDefault(BagComponents.IDENTITY, "")));
    }
}
