package com.kadamitas.fabricatedbackpacks.resource;

import com.kadamitas.fabricatedbackpacks.automation.LoadedEndpoint;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.config.RuleMatchers;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.EmptyItemFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.FullItemFluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import team.reborn.energy.api.EnergyStorage;
import java.util.Arrays;
import java.util.List;

/** Server entry points for transactional item, fluid, energy, and experience operations. */
public final class ResourceRuntime {
    private static boolean registered;
    private ResourceRuntime() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ItemStorage.SIDED.registerForBlockEntity((entity, direction) -> {
            // Null invites Fabric's generic Container fallback, which would bypass this policy.
            if (!connectionAllowed(entity.getLevel(), entity.getBlockPos(), direction)) return Storage.empty();
            BagInventory bag = entity.inventory();
            return TraversalResources.items(bag, direction, () -> current(entity, bag, direction), entity::setChanged);
        }, BackpackRegistry.BLOCK_ENTITY);
        FluidStorage.SIDED.registerForBlockEntity((entity, direction) -> {
            if (!connectionAllowed(entity.getLevel(), entity.getBlockPos(), direction)) return null;
            BagInventory bag = entity.inventory();
            return TraversalResources.fluids(bag, true, () -> current(entity, bag, direction), entity::setChanged);
        }, BackpackRegistry.BLOCK_ENTITY);
        EnergyStorage.SIDED.registerForBlockEntity((entity, direction) -> {
            if (entity.getLevel() != null && entity.getLevel().isClientSide()) return entity.energyStorage(direction);
            if (!connectionAllowed(entity.getLevel(), entity.getBlockPos(), direction)) return null;
            return entity.energyStorage(direction);
        }, BackpackRegistry.BLOCK_ENTITY);
        var backpacks = Arrays.stream(BackpackTier.values()).map(BackpackRegistry::item)
                .toArray(net.minecraft.world.item.Item[]::new);
        ItemStorage.ITEM.registerForItems((stack, context) -> BackpackItemAccess.items(context), backpacks);
        FluidStorage.ITEM.registerForItems((stack, context) -> BackpackConfig.get().storage().itemFluidAccess()
                ? BackpackItemAccess.fluids(context) : null, backpacks);
        EnergyStorage.ITEM.registerForItems((stack, context) -> BackpackItemAccess.energy(context), backpacks);
        FluidStorage.combinedItemApiProvider(Items.EXPERIENCE_BOTTLE).register(context ->
                new FullItemFluidStorage(context, Items.GLASS_BOTTLE, ResourceComponents.experience(),
                        FluidAmount.dropletsForMb(160)));
        FluidStorage.combinedItemApiProvider(Items.GLASS_BOTTLE).register(context ->
                new EmptyItemFluidStorage(context, empty -> ItemVariant.of(Items.EXPERIENCE_BOTTLE),
                        ExperienceFluid.INSTANCE, FluidAmount.dropletsForMb(160)));
    }

    public static Storage<FluidVariant> fluidStorage(BagInventory bag) { return fluids(bag, true); }
    public static EnergyStorage energyStorage(BagInventory bag) { return TraversalResources.energy(bag); }
    public static Storage<ItemVariant> itemStorage(BagInventory bag, Direction direction) {
        return TraversalResources.items(bag, direction, () -> true, () -> {});
    }

    /** No entity lookup is invented: integrations explicitly select a server player's native equipped slot. */
    public static ContainerItemContext equippedContext(ServerPlayer player) { return new BackpackEquipmentContext(player); }

    /** An adapter retained by a machine must not address a replaced block or bypass later connection changes. */
    static boolean current(BackpackBlockEntity entity, BagInventory bag, Direction direction) {
        return LoadedEndpoint.attached(entity) && entity.stack() == bag.stack()
                && connectionAllowed(entity.getLevel(), entity.getBlockPos(), direction);
    }

    public static boolean connectionAllowed(Level level, BlockPos position, Direction direction) {
        var rules = BackpackConfig.get().storage();
        if (rules.disableConnections() || level == null) return false;
        if (direction == null) return true;
        if (level instanceof ServerLevel server) return connectionTarget(server, position, direction) != null;
        BlockPos neighbor = position.relative(direction);
        return level.isLoaded(neighbor) && !RuleMatchers.block(level.getBlockState(neighbor), rules.blockedConnections());
    }

    static LoadedEndpoint connectionTarget(ServerLevel level, BlockPos position, Direction direction) {
        LoadedEndpoint target = LoadedEndpoint.at(level, position.relative(direction));
        return target != null && allowed(target) ? target : null;
    }

    static boolean allowed(LoadedEndpoint target) {
        var rules = BackpackConfig.get().storage();
        return !rules.disableConnections() && !RuleMatchers.block(target.state(), rules.blockedConnections());
    }

    public static FluidVariant containedFluid(ItemStack item) {
        if (item.isEmpty()) return null;
        var contents = ContainerItemContext.withConstant(item.copyWithCount(1)).find(FluidStorage.ITEM);
        return contents == null ? null : StorageUtil.findStoredResource(contents);
    }

    /** Menu admission follows real APIs; result slots remain output-only. */
    public static boolean isValidAuxiliary(UpgradeKind kind, int slot, ItemStack item) {
        if (slot < 0 || slot >= 2 || item.isEmpty() || BackpackRegistry.isBackpack(item)) return false;
        ContainerItemContext context = ContainerItemContext.withConstant(item.copyWithCount(1));
        return switch (kind) {
            case TANK -> context.find(FluidStorage.ITEM) != null;
            case BATTERY -> context.find(EnergyStorage.ITEM) != null;
            default -> false;
        };
    }

    static Storage<FluidVariant> fluids(BagInventory bag, boolean rateLimited) {
        return TraversalResources.fluids(bag, rateLimited);
    }

    static BackpackTank tank(BagInventory bag, int slot, boolean rateLimited) {
        InstalledUpgrade upgrade = bag.upgradeAt(slot);
        return upgrade != null && upgrade.kind() == UpgradeKind.TANK ? new BackpackTank(bag, upgrade, rateLimited) : null;
    }

    /** Explicitly selected tank access stays local, while honoring this bag's intentional admission policy. */
    public static Storage<FluidVariant> tankStorage(BagInventory bag, int slot, boolean rateLimited) {
        BackpackTank tank = tank(bag, slot, rateLimited);
        return tank == null ? Storage.empty() : new VoidFluidStorage(bag, tank,
                () -> BackpackRegistry.isBackpack(bag.stack()) && bag.stack().getCount() == 1 && tank.getCapacity() > 0);
    }

    public static FluidVariant fluidFilter(BagInventory bag, int upgradeSlot, int row) {
        return FluidFilters.get(bag, upgradeSlot, row);
    }

    public static Component fluidFilterDescription(BagInventory bag, int upgradeSlot, int row) {
        FluidVariant fluid = fluidFilter(bag, upgradeSlot, row);
        Component name = fluid.isBlank() ? Component.translatable("tooltip.fabricated_backpacks.fluid_filter.empty")
                : fluid.getComponents().getOrDefault(DataComponents.CUSTOM_NAME, FluidVariantAttributes.getName(fluid));
        var description = Component.translatable("tooltip.fabricated_backpacks.fluid_filter", row + 1, name);
        if (!fluid.isBlank() && !fluid.getComponentsPatch().isEmpty())
            description.append(Component.translatable("tooltip.fabricated_backpacks.fluid_filter.components"));
        return description;
    }

    /** Network callers resolve the variant through the server registry or an authoritative container. */
    public static boolean setFluidFilter(BagInventory bag, int upgradeSlot, int row, FluidVariant fluid) {
        return FluidFilters.set(bag, upgradeSlot, row, fluid);
    }

    private static BackpackBattery battery(BagInventory bag, int slot) {
        InstalledUpgrade upgrade = bag.upgradeAt(slot);
        return upgrade != null && upgrade.kind() == UpgradeKind.BATTERY ? new BackpackBattery(bag, upgrade) : null;
    }

    public static long tankStoredMb(BagInventory bag, int slot) {
        BackpackTank tank = tank(bag, slot, false);
        return tank == null ? 0 : tank.getAmount() / FluidAmount.DROPLETS_PER_MB;
    }

    public static long tankCapacityMb(BagInventory bag, int slot) {
        BackpackTank tank = tank(bag, slot, false);
        return tank == null ? 0 : tank.getCapacity() / FluidAmount.DROPLETS_PER_MB;
    }

    public static FluidVariant tankFluid(BagInventory bag, int slot) {
        BackpackTank tank = tank(bag, slot, false);
        return tank == null ? FluidVariant.blank() : tank.getResource();
    }

    public static long batteryStored(BagInventory bag, int slot) {
        BackpackBattery battery = battery(bag, slot);
        return battery == null ? 0 : battery.getAmount();
    }

    public static long batteryCapacity(BagInventory bag, int slot) {
        BackpackBattery battery = battery(bag, slot);
        return battery == null ? 0 : battery.getCapacity();
    }

    public static long offerExperience(BagInventory bag, long points) {
        try (Transaction transaction = Transaction.openOuter()) {
            long accepted = ExperienceRuntime.transferPoints(bag, points, true, transaction);
            if (accepted > 0) transaction.commit();
            return accepted;
        }
    }

    public static void tick(BagInventory bag, ServerLevel level, BlockPos position, LivingEntity carrier) {
        var rules = BackpackConfig.get().upgrades();
        List<InstalledUpgrade> installed = bag.installedUpgrades();
        for (InstalledUpgrade upgrade : installed) {
            if (upgrade.kind() == UpgradeKind.TANK && level.getGameTime() % rules.tank().containerTicks() == 0) {
                ResourceContainers.tank(bag, upgrade);
            } else if (upgrade.kind() == UpgradeKind.BATTERY) {
                ResourceContainers.battery(bag, upgrade);
            } else if (upgrade.kind().family().equals("pump")) {
                PumpRuntime.tick(bag, upgrade, level, position, carrier);
            } else if (upgrade.kind() == UpgradeKind.XP_PUMP && level.getGameTime() % rules.experience().interval() == 0) {
                ExperienceRuntime.tick(bag, upgrade, level, position, carrier);
            }
        }
        ExperienceRuntime.collect(bag, level, position, carrier);
    }

    public static void action(BagInventory bag, int upgradeSlot, String action, ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) return;
        InstalledUpgrade upgrade = bag.upgradeAt(upgradeSlot);
        if (upgrade == null) return;
        if (upgrade.kind().family().equals("void") && action.matches("fluid_filter:[0-9]{1,2}")) {
            int row = Integer.parseInt(action.substring("fluid_filter:".length()));
            ItemStack cursor = player.containerMenu.getCarried();
            if (cursor.isEmpty()) setFluidFilter(bag, upgradeSlot, row, FluidVariant.blank());
            else {
                FluidVariant selected = containedFluid(cursor);
                if (selected != null) setFluidFilter(bag, upgradeSlot, row, selected);
            }
            return;
        }
        if (PumpRuntime.sameBag(bag, player.containerMenu.getCarried())) return;
        if (upgrade.kind() == UpgradeKind.TANK && action.equals("container")) {
            ResourceContainers.exchangeCursor(tankStorage(bag, upgradeSlot, false), ContainerItemContext.ofPlayerCursor(player, player.containerMenu));
        } else if (upgrade.kind() == UpgradeKind.BATTERY && action.equals("container")) {
            ResourceContainers.exchangeEnergy(new BackpackBattery(bag, upgrade),
                    ContainerItemContext.ofPlayerCursor(player, player.containerMenu));
        } else if (upgrade.kind() == UpgradeKind.XP_PUMP) {
            ExperienceRuntime.action(bag, upgrade, action, player);
        } else if (upgrade.kind().family().equals("pump")) {
            PumpRuntime.action(bag, upgrade, action);
        }
    }
}
