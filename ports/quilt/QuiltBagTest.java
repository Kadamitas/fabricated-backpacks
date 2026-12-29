package com.kadamitas.fabricatedbackpacks.quilt;

import com.kadamitas.fabricatedbackpacks.block.BackpackBlock;
import com.kadamitas.fabricatedbackpacks.block.BackpackBlockEntity;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.class_2338;
import net.minecraft.class_4516;
import net.minecraft.class_6302;

/**
 * Separate test mod compiled against Minecraft 1.21.1 intermediary names.
 * The server loads the actual release JAR, never the development classes.
 */
public final class QuiltBagTest {
    @class_6302(method_35936 = "fabricated_backpacks_tests:platform")
    public void placedLids(class_4516 helper) {
        for (BackpackTier tier : BackpackTier.values()) {
            var pos = new class_2338(1 + tier.ordinal() % 3, 1, 1 + tier.ordinal() / 3);
            var block = BackpackRegistry.block(tier);
            helper.method_35984(pos, block); // setBlock
            helper.method_35972(block, pos); // assertBlockPresent
            var bag = (BackpackBlockEntity) helper.method_36014(pos);
            if (bag == null || BackpackRegistry.tier(bag.stack()).orElseThrow() != tier) {
                throw new AssertionError("Wrong placed backpack for " + tier);
            }
            checkLid(helper, pos, false);
            bag.open();
            checkLid(helper, pos, true);
            bag.close();
            checkLid(helper, pos, false);
            System.out.println("QUILT_LID_PASS " + tier.id());
        }
        helper.method_36036(); // succeed
    }

    private static void checkLid(class_4516 helper, class_2338 pos, boolean expected) {
        // getBlockState(pos).getValue(OPEN)
        boolean open = helper.method_35980(pos).method_11654(BackpackBlock.OPEN);
        if (open != expected) throw new AssertionError("Unexpected lid state at " + pos);
    }
}
