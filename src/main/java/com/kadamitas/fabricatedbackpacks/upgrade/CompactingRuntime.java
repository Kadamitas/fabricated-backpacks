package com.kadamitas.fabricatedbackpacks.upgrade;

import com.kadamitas.fabricatedbackpacks.storage.BagInventory;
import com.kadamitas.fabricatedbackpacks.config.BackpackConfig;
import com.kadamitas.fabricatedbackpacks.config.UpgradeConfig.Shape;
import com.kadamitas.fabricatedbackpacks.storage.InstalledUpgrade;
import com.kadamitas.fabricatedbackpacks.gameplay.BackpackTraversal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/** Real-recipe compaction, planned against a copy before any live ingredient is removed. */
public final class CompactingRuntime {
    private static final Shape TWO = new Shape(2, 2, "1111");
    private static final Shape THREE = new Shape(3, 3, "111111111");
    private CompactingRuntime() { }

    public static int compact(BagInventory bag, InstalledUpgrade upgrade, ServerLevel level, int operationLimit) {
        var rules = BackpackConfig.get().upgrades().compacting();
        int safeLimit = Math.clamp(operationLimit, 0, rules.maximumOperations());
        if (safeLimit == 0) return 0;
        Container storage = BackpackTraversal.processingInventory(bag);
        boolean advanced = upgrade.kind().advanced();
        List<Shape> defaults = shapes(advanced, List.of(), rules.extraShapes());
        var filter = UpgradeFilters.matcher(bag, upgrade);
        int performed = 0;
        while (performed < safeLimit) {
            boolean changed = false;
            for (int slot = 0; slot < storage.getContainerSize(); slot++) {
                ItemStack candidate = storage.getItem(slot);
                if (candidate.isEmpty() || !storage.canTakeItem(null, slot, candidate) || !filter.test(candidate)) continue;
                var custom = rules.itemOverrides().isEmpty() ? null
                        : rules.itemOverrides().get(BuiltInRegistries.ITEM.getKey(candidate.getItem()).toString());
                int available = -1;
                for (Shape shape : custom == null ? defaults : shapes(advanced, custom, rules.extraShapes())) {
                    int required = shape.ingredients();
                    if (candidate.getCount() < required) {
                        if (available < 0) available = InventoryMoves.count(storage, candidate);
                        if (available < required) continue;
                    }
                    if (tryCompact(storage, level, candidate, shape, required)) {
                        changed = true;
                        performed++;
                        break;
                    }
                }
                if (changed) break;
            }
            if (!changed) break;
        }
        return performed;
    }

    private static List<Shape> shapes(boolean advanced, List<Shape> custom, List<Shape> extraShapes) {
        var result = new LinkedHashSet<>(custom);
        if (advanced) result.add(THREE);
        result.add(TWO);
        result.addAll(extraShapes);
        if (!advanced) result.removeIf(shape -> shape.width() > 2 || shape.height() > 2);
        return List.copyOf(result);
    }

    private static boolean tryCompact(Container storage, ServerLevel level, ItemStack candidate, Shape shape, int required) {
        List<ItemStack> cells = new ArrayList<>(shape.pattern().length());
        for (int cell = 0; cell < shape.pattern().length(); cell++) {
            cells.add(shape.pattern().charAt(cell) == '1' ? candidate.copyWithCount(1) : ItemStack.EMPTY);
        }
        CraftingInput input = CraftingInput.of(shape.width(), shape.height(), cells);
        Optional<RecipeHolder<CraftingRecipe>> selected = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        if (selected.isEmpty()) return false;
        CraftingRecipe recipe = selected.get().value();
        ItemStack result = recipe.assemble(input);
        if (result.isEmpty() || ItemStack.isSameItem(result, candidate)) return false;
        List<ItemStack> remainders = recipe.getRemainingItems(input);
        if (remainders.stream().anyMatch(stack -> !stack.isEmpty())) return false;
        if (!reversible(level, candidate, result, required)) return false;
        List<ItemStack> plan = InventoryMoves.snapshot(storage);
        if (!InventoryMoves.removeExact(storage, plan, candidate, required)) return false;
        if (!InventoryMoves.insertIntoPlan(storage, plan, result, false).isEmpty()) return false;
        InventoryMoves.commit(storage, plan);
        return true;
    }

    private static boolean reversible(ServerLevel level, ItemStack ingredient, ItemStack compressed, int inputCount) {
        CraftingInput reverseInput = CraftingInput.of(1, 1, List.of(compressed.copyWithCount(1)));
        Optional<RecipeHolder<CraftingRecipe>> reverse = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, reverseInput, level);
        if (reverse.isEmpty()) return false;
        ItemStack restored = reverse.get().value().assemble(reverseInput);
        if (!ItemStack.isSameItemSameComponents(restored, ingredient) || (long) restored.getCount() * compressed.getCount() != inputCount) return false;
        return reverse.get().value().getRemainingItems(reverseInput).stream().allMatch(ItemStack::isEmpty);
    }
}
