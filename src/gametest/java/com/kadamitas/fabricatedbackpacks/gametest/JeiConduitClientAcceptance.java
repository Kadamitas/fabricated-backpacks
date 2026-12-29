package com.kadamitas.fabricatedbackpacks.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitFilterMode;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.client.automation.ConduitScreen;
import com.kadamitas.fabricatedbackpacks.client.screen.BackpackScreen;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.domain.UpgradeKind;
import com.kadamitas.fabricatedbackpacks.menu.BackpackMenu;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import static com.kadamitas.fabricatedbackpacks.gametest.BackpackClientGameTests.*;

/** Optional test plugin observes JEI's public API; acceptance actions use native keys and mouse drags. */
public final class JeiConduitClientAcceptance implements IModPlugin {
    private static volatile IJeiRuntime runtime;
    @Override public Identifier getPluginUid() { return Identifier.fromNamespaceAndPath("fabricated_backpacks_tests", "jei_acceptance"); }
    @Override public void onRuntimeAvailable(IJeiRuntime available) { runtime = available; }
    @Override public void onRuntimeUnavailable() { runtime = null; }

    static void run(ClientGameTestContext context) {
        Path receipt = ClientAcceptanceFiles.ROOT.resolve("automation-jei-pass.json");
        try {
            Files.deleteIfExists(receipt);
            var jei = FabricLoader.getInstance().getModContainer("jei").orElseThrow(() ->
                    new AssertionError("JEI acceptance requires the actual optional runtime: use -PwithJei=true"));
            try (var world = context.worldBuilder().create()) {
                world.getServer().runCommand("time set day");
                world.getServer().runCommand("weather clear");
                world.getServer().runOnServer(server -> player(world).setGameMode(GameType.SURVIVAL));
                ConduitFilterClientAcceptance.prepare(context, world);
                var inventory = world.getServer().computeOnServer(server -> ConduitFilterClientAcceptance.inventory(world));
                ConduitFilterClientAcceptance.open(context, world);
                context.waitFor(client -> runtime != null && runtime.getGuiRuntime().getIngredientListOverlay().isListDisplayed());
                ConduitFilterClientAcceptance.selectPanel(context, ConduitKind.ITEM);
                ConduitFilterClientAcceptance.setMode(context, ConduitKind.ITEM, ConduitFilterMode.ALLOW);
                assertExclusion(context);
                search(context, "@minecraft cobblestone -mossy -infested");
                drag(context, ingredient -> ingredient.getIngredient() instanceof ItemStack stack && stack.is(Items.COBBLESTONE), 0);
                await(context, ConduitKind.ITEM, 0, "cobblestone");
                context.takeScreenshot("automation-jei-item-search-and-ghost");
                ConduitFilterClientAcceptance.selectPanel(context, ConduitKind.FLUID);
                ConduitFilterClientAcceptance.setMode(context, ConduitKind.FLUID, ConduitFilterMode.BLOCK);
                search(context, "water");
                drag(context, ingredient -> ingredient.getIngredient() instanceof IJeiFluidIngredient fluid
                        && fluid.getFluidVariant().getFluid() == Fluids.WATER, 0);
                await(context, ConduitKind.FLUID, 0, "water");
                context.takeScreenshot("automation-jei-fluid-search-and-ghost");
                search(context, "@minecraft lava bucket");
                drag(context, ingredient -> ingredient.getIngredient() instanceof ItemStack stack && stack.is(Items.LAVA_BUCKET), 1);
                await(context, ConduitKind.FLUID, 1, "lava");
                context.takeScreenshot("automation-jei-bucket-as-fluid-ghost");
                world.getServer().runOnServer(server -> {
                    var pipe = ConduitFilterClientAcceptance.pipe(server.overworld());
                    check(pipe.filter(ConduitKind.ITEM, Direction.NORTH).entry(0).orElseThrow().equals(BuiltInRegistries.ITEM.getKey(Items.COBBLESTONE)),
                            "Actual JEI item drag reaches the server-authoritative physical face filter");
                    check(pipe.filter(ConduitKind.FLUID, Direction.NORTH).entry(0).orElseThrow().equals(BuiltInRegistries.FLUID.getKey(Fluids.WATER))
                                    && pipe.filter(ConduitKind.FLUID, Direction.NORTH).entry(1).orElseThrow().equals(BuiltInRegistries.FLUID.getKey(Fluids.LAVA)),
                            "Actual JEI fluid and filled-bucket drags both reach canonical fluid filters");
                    check(IntStream.range(0, inventory.size()).allMatch(slot -> ItemStack.matches(inventory.get(slot), player(world).getInventory().getItem(slot)))
                                    && player(world).containerMenu.getCarried().isEmpty(),
                            "Survival JEI ghost dragging creates no item, consumes no bucket and changes no inventory stack");
                });
                ConduitFilterClientAcceptance.close(context);
                world.getServer().runOnServer(server -> {
                    var bag = BackpackTestSupport.bag(BackpackTier.GOLD, UpgradeKind.ADVANCED_PUMP, UpgradeKind.ADVANCED_FILTER);
                    player(world).getInventory().setItem(4, bag.stack());
                    player(world).inventoryMenu.broadcastChanges();
                });
                world.getConnection().waitForClientboundPackets();
                BrowserClientAcceptance.openHovered(context, 4);
                selectUpgrade(context, 0);
                assertExclusion(context);
                search(context, "water");
                drag(context, ingredient -> ingredient.getIngredient() instanceof IJeiFluidIngredient fluid
                        && fluid.getFluidVariant().getFluid() == Fluids.WATER, 0);
                world.getServer().waitFor(server -> player(world).containerMenu instanceof BackpackMenu menu
                        && com.kadamitas.fabricatedbackpacks.resource.ResourceRuntime.fluidFilter(menu.bag(), menu.selectedSlot(), 0).getFluid() == Fluids.WATER);
                context.takeScreenshot("automation-jei-pump-water");
                selectUpgrade(context, 1);
                search(context, "@minecraft cobblestone -mossy -infested");
                drag(context, ingredient -> ingredient.getIngredient() instanceof ItemStack stack && stack.is(Items.COBBLESTONE), 1);
                world.getServer().waitFor(server -> player(world).containerMenu instanceof BackpackMenu menu
                        && menu.bag().ghost(menu.selected().orElseThrow(), 1).is(Items.COBBLESTONE));
                world.getServer().runOnServer(server -> {
                    var menu = (BackpackMenu) player(world).containerMenu;
                    check(menu.bag().isEmpty() && menu.getCarried().isEmpty()
                                    && IntStream.range(0, inventory.size()).filter(index -> index != 4).allMatch(index ->
                                    ItemStack.matches(inventory.get(index), player(world).getInventory().getItem(index))),
                            "Backpack filter drags cannot give the player an item or a filled bucket");
                });
                context.takeScreenshot("automation-jei-backpack-cobblestone");
                context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null);
            }
            ClientAcceptanceFiles.copyTree(Path.of("screenshots"), ClientAcceptanceFiles.ROOT.resolve("automation-jei-screenshots"));
            var proof = new com.google.gson.JsonObject();
            proof.addProperty("scope", "automation_jei"); proof.addProperty("passed", true);
            proof.addProperty("pid", ProcessHandle.current().pid()); proof.addProperty("recorded_at", System.currentTimeMillis());
            proof.addProperty("jei_version", jei.getMetadata().getVersion().getFriendlyString());
            proof.add("checks", new com.google.gson.Gson().toJsonTree(List.of(
                    "Real optional JEI runtime, native search-field click/text input and mouse drag of cobblestone into an allow ghost.",
                    "Native JEI fluid and lava-bucket drags reach water/lava block ghosts without consuming or granting inventory.",
                    "JEI leaves room for the conduit panel and backpack, including the upgrade list.",
                    "Dragging water onto the pump and cobblestone onto the item filter sets examples without granting items.")));
            Files.writeString(receipt, proof.toString());
            System.out.println("FABRICATED_BACKPACKS_JEI_ACCEPTANCE_PASS " + receipt);
        } catch (Exception failure) { throw new AssertionError("Optional JEI conduit acceptance failed", failure); }
    }

    private static void assertExclusion(ClientGameTestContext context) {
        check(context.computeOnClient(client -> {
            var screen = client.gui.screen();
            var panel = screen instanceof BackpackScreen bag ? bag.contentBounds() : ((ConduitScreen) screen).filterPanelBounds().orElseThrow();
            return runtime.getScreenHelper().getGuiExclusionAreas(screen).anyMatch(area ->
                    area.getX() <= panel.left() && area.getY() <= panel.top()
                            && area.getX() + area.getWidth() >= panel.right() && area.getY() + area.getHeight() >= panel.bottom());
        }), "JEI observes an exclusion area covering the complete attached filter panel");
    }
    private static void search(ClientGameTestContext context, String query) {
        // The search field is next to JEI's configuration button. The bag can change width after a tab switch.
        context.waitFor(client -> runtime.getGuiRuntime().getIngredientListOverlay().isListDisplayed());
        var field = context.computeOnClient(client -> {
            var gui = runtime.getGuiRuntime();
            var button = gui.getConfigButton().orElseThrow().bounds();
            var list = gui.getIngredientListOverlay().getBounds();
            return new net.minecraft.client.gui.navigation.ScreenRectangle(list.left(), button.top(),
                    button.left() - list.left(), button.height());
        });
        cursor(context, field.left() + field.width() / 2, field.top() + field.height() / 2);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        try { context.waitFor(client -> runtime.getGuiRuntime().getIngredientListOverlay().hasKeyboardFocus()); }
        catch (AssertionError failure) {
            context.takeScreenshot("automation-jei-search-focus-failure");
            throw new AssertionError("Native click must focus the visible JEI search field " + field, failure);
        }
        context.getInput().holdKey(InputConstants.KEY_LCONTROL);
        try { context.getInput().pressKey(InputConstants.KEY_A); }
        finally { context.getInput().releaseKey(InputConstants.KEY_LCONTROL); }
        context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
        context.getInput().typeChars(query);
        try { context.waitFor(client -> runtime.getGuiRuntime().getIngredientFilter().getFilterText().equals(query)); }
        catch (AssertionError failure) {
            context.takeScreenshot("automation-jei-input");
            throw new AssertionError("JEI query should read " + query + " but read "
                    + context.computeOnClient(client -> runtime.getGuiRuntime().getIngredientFilter().getFilterText()
                    + " on " + client.gui.screen() + " focused " + runtime.getGuiRuntime().getIngredientListOverlay().hasKeyboardFocus()
                    + " field " + field), failure);
        }
        context.waitTicks(4);
    }
    private static void drag(ClientGameTestContext context, Predicate<ITypedIngredient<?>> matches, int ghost) {
        int[] screen = context.computeOnClient(client -> {
            var properties = runtime.getScreenHelper().getGuiProperties(client.gui.screen()).orElseThrow();
            return new int[]{properties.guiRight() + 4, properties.screenWidth(), properties.screenHeight()};
        });
        boolean found = false;
        outer: for (int y = 8; y < screen[2] - 36; y += 9) for (int x = screen[0]; x < screen[1] - 8; x += 9) {
            cursor(context, x, y);
            if (context.computeOnClient(client -> runtime.getGuiRuntime().getIngredientListOverlay().getIngredientUnderMouse().filter(matches).isPresent())) {
                found = true; break outer;
            }
        }
        check(found, "The searched JEI ingredient is visible and can be targeted with the native cursor");
        var target = context.computeOnClient(client -> client.gui.screen() instanceof BackpackScreen bag
                ? bag.ghostBounds(ghost).orElseThrow() : ((ConduitScreen) client.gui.screen()).filterTargets().get(ghost).bounds());
        context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
        try {
            context.waitTicks(2);
            cursor(context, target.left() + 8, target.top() + 8);
            context.waitTicks(2);
        } finally { context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT); }
        context.waitTicks(3);
    }
    private static void cursor(ClientGameTestContext context, int x, int y) {
        double[] point = context.computeOnClient(client -> new double[]{x * client.getWindow().getScreenWidth() / (double) client.getWindow().getGuiScaledWidth(),
                y * client.getWindow().getScreenHeight() / (double) client.getWindow().getGuiScaledHeight()});
        context.getInput().setCursorPos(point[0], point[1]);
    }
    private static void await(ClientGameTestContext context, ConduitKind kind, int slot, String id) {
        context.waitFor(client -> client.gui.screen() instanceof ConduitScreen screen
                && screen.getMenu().filter(kind).entry(slot).filter(Identifier.withDefaultNamespace(id)::equals).isPresent());
    }
}
