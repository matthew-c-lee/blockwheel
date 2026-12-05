package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.InventoryTransaction;
import dev.blockwheel.server.MaterialSupply;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Merge loose matching shapes and complete supplied batches in one bounded refill transaction. */
public final class MixedRestockGameTests {
    private static ServerPlayer player(GameTestHelper test, int hand) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withFeature(Feature.EXPERIMENTAL_WOOD, true).withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false));
        if (hand == Inventory.SLOT_OFFHAND) {
            var tool = new ItemStack(Items.DIAMOND_PICKAXE); tool.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this tool"));
            tool.set(DataComponents.DAMAGE, 17); p.getInventory().setItem(0, tool);
        }
        p.getInventory().setItem(hand, new ItemStack(Items.DARK_OAK_SLAB, 5));
        p.getInventory().setItem(9, new ItemStack(Items.DARK_OAK_SLAB));
        p.getInventory().setItem(5, new ItemStack(Items.DARK_OAK_LOG, 64)); return p;
    }
    private static void used(ServerPlayer p, int hand) {
        Blockwheel.BUILDERS.afterUse(p, hand, new ItemStack(Items.DARK_OAK_SLAB, 6));
    }
    private static long units(ServerPlayer p) {
        var materials = Blockwheel.BUILDERS.materials(p);
        return MaterialSupply.totalUnits(new InventoryTransaction(p.getInventory(), p.getEnderChestInventory()), materials,
                materials.resolve(Items.DARK_OAK_SLAB).family(), false);
    }
    private static int inside(ItemStack box) { return ShulkerSupplyGameTests.contents(box).get(0).getCount(); }

    @GameTest public void looseSlabAndThreeLogsRefillEitherHandTogetherAcrossSupplyTiers(GameTestHelper test) {
        for (int hand : new int[]{0, Inventory.SLOT_OFFHAND}) for (boolean remote : new boolean[]{false, true}) for (boolean named : new boolean[]{false, true}) {
            var p = player(test, hand); var main = p.getMainHandItem().copy();
            var box = ShulkerSupplyGameTests.box(named, new ItemStack(Items.DARK_OAK_LOG, 5));
            if (remote) p.getEnderChestInventory().setItem(0, box.copy()); else p.getInventory().setItem(10, box.copy());
            long before = units(p); used(p, hand);
            var afterBox = remote ? p.getEnderChestInventory().getItem(0) : p.getInventory().getItem(10);
            test.assertTrue(p.getInventory().getItem(hand).is(Items.DARK_OAK_SLAB) && p.getInventory().getItem(hand).getCount() == 30
                    && p.getInventory().getItem(9).isEmpty() && inside(afterBox) == 2
                    && p.getInventory().getItem(5).getCount() == 64 && units(p) == before
                    && (hand == 0 || ItemStack.matches(main, p.getMainHandItem())),
                    "Refill did not consume the loose slab plus three logs atomically within the 32-item limit");
            var metadata = afterBox.copy(); metadata.set(DataComponents.CONTAINER, box.get(DataComponents.CONTAINER));
            test.assertTrue(ItemStack.matches(box, metadata), "Mixed refill changed outer box metadata");
        }
        test.succeed();
    }
    @GameTest public void looseCopiesCanFillTheRefillWithoutTouchingBoxedLogs(GameTestHelper test) {
        var p = player(test, Inventory.SLOT_OFFHAND); p.getInventory().setItem(9, new ItemStack(Items.DARK_OAK_SLAB, 40));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 5)); p.getEnderChestInventory().setItem(0, box.copy());
        used(p, Inventory.SLOT_OFFHAND);
        test.assertTrue(p.getOffhandItem().getCount() == 37 && p.getInventory().getItem(9).getCount() == 8
                && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "Exact loose refill spent boxed material or exceeded the configured quantity");
        p.getOffhandItem().setCount(63);
        var plan = Blockwheel.BUILDERS.planner(p).restock(p.getInventory(), p.getEnderChestInventory(), Blockwheel.BUILDERS.supplyPolicy(p, false, false),
                Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_SLAB), 32);
        test.assertTrue(plan != null && plan.count() == 1 && plan.transaction().commit() && p.getOffhandItem().getCount() == 64
                && p.getInventory().getItem(9).getCount() == 7 && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "Mixed refill exceeded native hand capacity");
        test.succeed();
    }
    @GameTest public void looseShapeMainPlanksAndMultipleBoxTiersShareOneRefill(GameTestHelper test) {
        var p = player(test, Inventory.SLOT_OFFHAND); p.getInventory().setItem(11, new ItemStack(Items.DARK_OAK_PLANKS, 2));
        p.getInventory().setItem(10, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 2)));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 3)));
        long before = units(p); used(p, Inventory.SLOT_OFFHAND);
        test.assertTrue(p.getOffhandItem().getCount() == 34 && p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(11).isEmpty()
                && inside(p.getInventory().getItem(10)) == 1 && inside(p.getEnderChestInventory().getItem(0)) == 1 && units(p) == before,
                "Mixed refill stopped after loose supply or failed to combine complete batches across tiers"); test.succeed();
    }
    @GameTest public void smallAdditionalLimitKeepsAnUnacceptedLogWhole(GameTestHelper test) {
        var p = player(test, Inventory.SLOT_OFFHAND);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withRestock(RestockSettings.DEFAULT.withAmount(4)));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 2)); p.getEnderChestInventory().setItem(0, box.copy());
        used(p, Inventory.SLOT_OFFHAND);
        test.assertTrue(p.getOffhandItem().getCount() == 6 && p.getInventory().getItem(9).isEmpty()
                && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "Mixed refill split an unaccepted batch or exceeded its quantity"); test.succeed();
    }
    @GameTest public void boxedOnlyRefillStillStoresPhysicalChange(GameTestHelper test) {
        var p = player(test, Inventory.SLOT_OFFHAND); p.getInventory().setItem(9, ItemStack.EMPTY);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withRestock(RestockSettings.DEFAULT.withAmount(7)));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 2)));
        long before = units(p); used(p, Inventory.SLOT_OFFHAND);
        test.assertTrue(p.getOffhandItem().getCount() == 12 && p.getInventory().getItem(9).is(Items.DARK_OAK_SLAB)
                && p.getInventory().getItem(9).getCount() == 1 && inside(p.getEnderChestInventory().getItem(0)) == 1 && units(p) == before,
                "Refill without loose exact copies lost its existing physical-change behavior"); test.succeed();
    }
    @GameTest public void staleMixedPlansDoNotCommitTheLoosePartSeparately(GameTestHelper test) {
        for (int mutation = 0; mutation < 3; mutation++) {
            var p = player(test, Inventory.SLOT_OFFHAND);
            var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 5)); p.getEnderChestInventory().setItem(0, box.copy());
            var plan = Blockwheel.BUILDERS.planner(p).restock(p.getInventory(), p.getEnderChestInventory(), Blockwheel.BUILDERS.supplyPolicy(p, false, false),
                    Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_SLAB), 32);
            test.assertTrue(plan != null && plan.count() == 25 && p.getOffhandItem().getCount() == 5
                    && p.getInventory().getItem(9).getCount() == 1 && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)),
                    "Mixed plan did not stage 25 additional slabs without changing live inventory");
            if (mutation == 0) p.getInventory().getItem(9).setCount(2);
            if (mutation == 1) p.getOffhandItem().setCount(4);
            if (mutation == 2) p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 4)));
            var loose = p.getInventory().getItem(9).copy(); var held = p.getOffhandItem().copy(); var changedBox = p.getEnderChestInventory().getItem(0).copy();
            test.assertTrue(!plan.transaction().commit() && ItemStack.matches(loose, p.getInventory().getItem(9))
                    && ItemStack.matches(held, p.getOffhandItem()) && ItemStack.matches(changedBox, p.getEnderChestInventory().getItem(0)),
                    "Stale mixed refill partially committed a donor or hand");
        }
        test.succeed();
    }
    @GameTest public void disabledShulkerAccessStillAllowsLooseRefillWithoutUsingOtherHands(GameTestHelper test) {
        for (boolean remoteDenied : new boolean[]{false, true}) {
            var p = player(test, Inventory.SLOT_OFFHAND);
            Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(remoteDenied ? Feature.ENDER_ACCESS : Feature.SHULKER_SUPPLY, false));
            var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 5)); p.getEnderChestInventory().setItem(0, box.copy());
            used(p, Inventory.SLOT_OFFHAND);
            test.assertTrue(p.getOffhandItem().getCount() == 6 && p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(5).getCount() == 64
                    && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "Mixed refill bypassed source gates or consumed loose hotbar material");
        }
        test.succeed();
    }
}
