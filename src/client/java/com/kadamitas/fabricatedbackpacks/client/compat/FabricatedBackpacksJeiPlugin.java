package com.kadamitas.fabricatedbackpacks.client.compat;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.client.browser.RecipeBrowserClient;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Loaded by the Fabric entrypoint or NeoForge annotation only when JEI is present. */
@JeiPlugin
public final class FabricatedBackpacksJeiPlugin implements IModPlugin {
    @Override public Identifier getPluginUid() { return BackpackRegistry.id("conduit_filters"); }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(BackpackScreen.class, new IGuiContainerHandler<BackpackScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(BackpackScreen screen) {
                return List.of(rectangle(screen.contentBounds()));
            }
        });
        registration.addGuiContainerHandler(ConduitScreen.class, new IGuiContainerHandler<ConduitScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(ConduitScreen screen) {
                return screen.filterPanelBounds().map(FabricatedBackpacksJeiPlugin::rectangle).stream().toList();
            }
        });
        var fluids = registration.getJeiHelpers().getPlatformFluidHelper().getFluidIngredientType();
        registration.addGhostIngredientHandler(ConduitScreen.class, new FilterGhosts<>(fluids));
        registration.addGhostIngredientHandler(BackpackScreen.class, new BackpackGhosts<>(fluids));
    }

    private static Rect2i rectangle(ScreenRectangle bounds) {
        return new Rect2i(bounds.left(), bounds.top(), bounds.width(), bounds.height());
    }

    private record FilterGhosts<F>(IIngredientTypeWithSubtypes<Fluid, F> fluids) implements IGhostIngredientHandler<ConduitScreen> {
        @Override public <I> List<Target<I>> getTargetsTyped(ConduitScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            var kind = screen.selectedFilterKind();
            if (kind.isEmpty() || identity(fluids, kind.get(), ingredient.getIngredient()).isEmpty()) return List.of();
            return screen.filterTargets().stream().filter(target -> target.kind() == kind.get())
                    .<Target<I>>map(target -> new GhostTarget<>(rectangle(target.bounds()), value -> {
                        if (Minecraft.getInstance().gui.screen() != screen || screen.selectedFilterKind().orElse(null) != target.kind()) return;
                        identity(fluids, target.kind(), value).ifPresent(id -> {
                            if (target.kind() == ConduitKind.ITEM) screen.acceptItem(target.slot(), id);
                            else screen.acceptFluid(target.slot(), id);
                        });
                    })).toList();
        }

        @Override public void onComplete() {}
    }

    private record BackpackGhosts<F>(IIngredientTypeWithSubtypes<Fluid, F> fluids) implements IGhostIngredientHandler<BackpackScreen> {
        @Override public <I> List<Target<I>> getTargetsTyped(BackpackScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            var menu = screen.getMenu();
            var upgrade = menu.selected().orElse(null);
            if (upgrade == null || !menu.getCarried().isEmpty()) return List.of();
            boolean pump = upgrade.kind() == UpgradeKind.ADVANCED_PUMP;
            if (example(ingredient.getIngredient(), pump).isEmpty()) return List.of();
            List<Target<I>> result = new ArrayList<>();
            int count = menu.bag().filterSlots(upgrade);
            for (int slot = 0; slot < count; slot++) {
                var area = screen.ghostBounds(slot);
                if (area.isEmpty()) continue;
                int index = slot;
                result.add(new GhostTarget<>(rectangle(area.get()), value -> {
                    if (Minecraft.getInstance().gui.screen() != screen || menu.selectedSlot() != upgrade.slot()
                            || !menu.getCarried().isEmpty() || !area.equals(screen.ghostBounds(index))) return;
                    example(value, pump).ifPresent(id -> RecipeBrowserClient.selectExample(id, menu.containerId, index, pump));
                }));
            }
            return result;
        }

        // Use the same registry-only request as the built-in picker. The server owns the stored example.
        private Optional<Identifier> example(Object ingredient, boolean pump) {
            return identity(fluids, pump ? ConduitKind.FLUID : ConduitKind.ITEM, ingredient);
        }
        @Override public void onComplete() {}
    }

    private record GhostTarget<I>(Rect2i area, Consumer<I> selection) implements IGhostIngredientHandler.Target<I> {
        @Override public Rect2i getArea() { return area; }
        @Override public void accept(I ingredient) { selection.accept(ingredient); }
    }

    private static <F> Optional<Identifier> identity(IIngredientTypeWithSubtypes<Fluid, F> fluids,
                                                     ConduitKind kind, Object ingredient) {
        if (kind == ConduitKind.ITEM) return ingredient instanceof ItemStack stack && !stack.isEmpty()
                ? Optional.of(BuiltInRegistries.ITEM.getKey(stack.getItem())) : Optional.empty();
        if (kind != ConduitKind.FLUID) return Optional.empty();
        var selectedFluid = fluids.castIngredient(ingredient);
        if (selectedFluid.isPresent()) return fluidId(FluidVariant.of(fluids.getBase(selectedFluid.get())));
        if (!(ingredient instanceof ItemStack stack) || stack.isEmpty()) return Optional.empty();
        // Read a constant copy: a bucket is a convenient fluid selector, never a transferred item.
        var storage = ContainerItemContext.withConstant(stack.copyWithCount(1)).find(FluidStorage.ITEM);
        if (storage == null) return Optional.empty();
        Identifier selected = null;
        int inspected = 0;
        for (var view : storage) {
            if (++inspected > 64) return Optional.empty();
            if (view.isResourceBlank() || view.getAmount() <= 0) continue;
            var id = fluidId(view.getResource());
            if (id.isEmpty()) continue;
            if (selected != null && !selected.equals(id.get())) return Optional.empty();
            selected = id.get();
        }
        return Optional.ofNullable(selected);
    }

    private static Optional<Identifier> fluidId(FluidVariant fluid) {
        return fluid.isBlank() ? Optional.empty() : Optional.of(BuiltInRegistries.FLUID.getKey(fluid.getFluid()));
    }
}
