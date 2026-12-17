package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.network.BuilderPayloads;
import dev.blockwheel.server.InventoryTransaction;
import dev.blockwheel.server.MaterialSupply;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;

import java.util.Arrays;

/** Exact carried-bundle acquisition for Easy Place, using the existing atomic hand-supply request. */
public final class BundleSupplyGameTests {
    public static ItemStack bundle(int selected, ItemStack... stacks) {
        var contents = new BundleContents(Arrays.stream(stacks).map(ItemStackTemplate::fromNonEmptyStack).toList());
        if (selected >= 0) { var mutable = dev.blockwheel.compat.MinecraftCompatibility.mutableBundle(contents); mutable.toggleSelectedItem(selected); contents = mutable.toImmutable(); }
        var bundle = new ItemStack(Items.BUNDLE); bundle.set(DataComponents.BUNDLE_CONTENTS, contents);
        bundle.set(DataComponents.CUSTOM_NAME, Component.literal("Building bundle")); return bundle;
    }
    public static BundleContents contents(ItemStack bundle) { return bundle.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY); }
    private static ServerPlayer player(GameTestHelper test) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, false)
                .withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false).withRestock(new RestockSettings(1, 7, false))); return p;
    }
    private static BuilderPayloads.SupplyHand request(ServerPlayer p, net.minecraft.world.item.Item target) {
        var held = p.getMainHandItem();
        return new BuilderPayloads.SupplyHand(p.getInventory().getSelectedSlot(), BuiltInRegistries.ITEM.getKey(target).toString(),
                BuiltInRegistries.ITEM.getKey(held.getItem()).toString(), held.getCount());
    }
    private static long units(ServerPlayer p) {
        var materials = Blockwheel.BUILDERS.materials(p);
        return MaterialSupply.totalUnits(new InventoryTransaction(p.getInventory(), p.getEnderChestInventory()), materials,
                materials.resolve(Items.STONE_BRICK_SLAB).family(), false);
    }
    @GameTest public void schematicSupplyExtractsExactBundleItemsWithoutShulkerSupply(GameTestHelper test) {
        var p = player(test); var original = bundle(2, new ItemStack(Items.DIRT, 3), new ItemStack(Items.STONE_BRICK_SLAB, 8), new ItemStack(Items.BREAD, 2));
        p.getInventory().setItem(9, original.copy()); long before = units(p);
        test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().is(Items.STONE_BRICK_SLAB)
                && p.getMainHandItem().getCount() == 7, "Easy Place did not extract exact copies from a carried bundle");
        var remaining = contents(p.getInventory().getItem(9));
        test.assertTrue(remaining.size() == 3 && remaining.items().get(1).count() == 1 && remaining.getSelectedItemIndex() == 2
                && remaining.items().get(0).equals(contents(original).items().get(0)) && remaining.items().get(2).equals(contents(original).items().get(2))
                && p.getInventory().getItem(9).get(DataComponents.CUSTOM_NAME).equals(original.get(DataComponents.CUSTOM_NAME)) && units(p) == before,
                "Bundle extraction lost physical material, metadata, order or selection"); test.succeed();
    }
    @GameTest public void looseCopiesPrecedeBundlesAndBothPrecedeFamilyConversion(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(9, new ItemStack(Items.STONE_BRICK_SLAB, 2));
        p.getInventory().setItem(10, bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8))); p.getInventory().setItem(11, new ItemStack(Items.STONE_BRICKS, 32));
        test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().getCount() == 7
                && p.getInventory().getItem(9).isEmpty() && contents(p.getInventory().getItem(10)).items().getFirst().count() == 3
                && p.getInventory().getItem(11).getCount() == 32, "Bundle supply ignored loose exact copies or converted material before available exact copies"); test.succeed();
    }
    @GameTest public void partialBundleAndMainFamilyMaterialFillTheSameBoundedRequest(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(9, bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 2)));
        p.getInventory().setItem(11, new ItemStack(Items.STONE_BRICKS, 4)); long before = units(p);
        test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().getCount() == 7
                && contents(p.getInventory().getItem(9)).isEmpty() && p.getInventory().getItem(11).getCount() == 1
                && p.getInventory().getItem(10).is(Items.STONE_BRICK_SLAB) && p.getInventory().getItem(10).getCount() == 1 && units(p) == before,
                "Partial bundle supply stopped early or lost the conversion's physical change"); test.succeed();
    }
    @GameTest public void extractionPreservesSelectionWhenAnEarlierEntryDisappears(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(5, bundle(1, new ItemStack(Items.NETHERRACK, 4), new ItemStack(Items.BREAD, 2)));
        test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.NETHERRACK)) && p.getMainHandItem().getCount() == 4
                && contents(p.getInventory().getItem(5)).size() == 1 && contents(p.getInventory().getItem(5)).getSelectedItemIndex() == 0
                && contents(p.getInventory().getItem(5)).getSelectedItem().item().value() == Items.BREAD,
                "Removing a bundle entry lost an unrelated selected stack"); test.succeed();
    }
    @GameTest public void aSelectedBundleMovesWithItsUpdatedContentsAndAbortsWhenStorageIsFull(GameTestHelper test) {
        var p = player(test); var original = bundle(1, new ItemStack(Items.STONE_BRICK_SLAB, 8), new ItemStack(Items.DIRT, 2)); p.getInventory().setItem(0, original.copy());
        for (int slot = 9; slot < 36; slot++) p.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        var policy = MaterialSupply.Policy.mainOnly();
        var blocked = Blockwheel.BUILDERS.planner(p).supplyHand(p.getInventory(), null, policy, 0, new ItemStack(Items.STONE_BRICK_SLAB), 7);
        test.assertTrue(blocked == null && ItemStack.matches(original, p.getMainHandItem()), "Full storage partially emptied or discarded a held bundle");
        p.getInventory().setItem(9, ItemStack.EMPTY);
        test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().getCount() == 7
                && p.getInventory().getItem(9).is(Items.BUNDLE) && contents(p.getInventory().getItem(9)).items().getFirst().count() == 1
                && contents(p.getInventory().getItem(9)).getSelectedItemIndex() == 1,
                "Displacing a held bundle restored its spent contents or lost metadata"); test.succeed();
    }
    @GameTest public void componentMismatchesNestedAndUnusableBundlesDoNotBlockOrdinarySupply(GameTestHelper test) {
        var namedSlab = new ItemStack(Items.STONE_BRICK_SLAB, 8); namedSlab.set(DataComponents.CUSTOM_NAME, Component.literal("Keep slabs"));
        var locked = bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8)); locked.set(DataComponents.LOCK, LockCode.NO_LOCK);
        var stacked = bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8)); stacked.setCount(2);
        for (var original : new ItemStack[]{bundle(0, namedSlab), bundle(0, bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8))), locked, stacked,
                bundle(-1, new ItemStack(Items.STONE_BRICK_SLAB, 65)), bundle(0, new ItemStack(Items.STONE_BRICKS, 4))}) {
            var p = player(test); p.getInventory().setItem(9, original.copy()); p.getInventory().setItem(10, new ItemStack(Items.STONE_BRICKS, 4));
            test.assertTrue(Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().getCount() == 7
                    && ItemStack.matches(original, p.getInventory().getItem(9)), "An unusable, nested or non-exact bundle blocked or supplied family material");
        }
        test.succeed();
    }
    @GameTest public void staleBundleAndHandSnapshotsAbortTheEntireWithdrawal(GameTestHelper test) {
        for (boolean changeHand : new boolean[]{false, true}) {
            var p = player(test); var original = bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8)); p.getInventory().setItem(9, original.copy());
            var plan = Blockwheel.BUILDERS.planner(p).supplyHand(p.getInventory(), null, MaterialSupply.Policy.mainOnly(), 0, new ItemStack(Items.STONE_BRICK_SLAB), 7);
            test.assertTrue(plan != null && ItemStack.matches(original, p.getInventory().getItem(9)) && p.getMainHandItem().isEmpty(), "Bundle planning wrote live inventory or found no supply");
            if (changeHand) p.getInventory().setItem(0, new ItemStack(Items.DIRT)); else p.getInventory().setItem(9, bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 6)));
            var bundle = p.getInventory().getItem(9).copy(); var held = p.getMainHandItem().copy();
            test.assertTrue(!plan.transaction().commit() && ItemStack.matches(bundle, p.getInventory().getItem(9)) && ItemStack.matches(held, p.getMainHandItem()),
                    "Stale bundle supply partially committed");
        }
        test.succeed();
    }
    @GameTest public void bundleSupplyHonorsBuilderAndRestockGatesAndExcludesRemoteAndOffhandBundles(GameTestHelper test) {
        for (int gate = 0; gate < 4; gate++) {
            var p = player(test); var original = bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8));
            if (gate < 2) {
                p.getInventory().setItem(9, original.copy());
                Blockwheel.BUILDERS.configure(p, gate == 0 ? Blockwheel.BUILDERS.settings(p).withEnabled(false)
                        : Blockwheel.BUILDERS.settings(p).withFeature(Feature.RESTOCK, false));
            } else if (gate == 2) p.getInventory().setItem(Inventory.SLOT_OFFHAND, original.copy()); else p.getEnderChestInventory().setItem(0, original.copy());
            test.assertTrue(!Blockwheel.BUILDERS.supplyHand(p, request(p, Items.STONE_BRICK_SLAB)) && p.getMainHandItem().isEmpty(), "Bundle supply bypassed a gate or source scope");
        }
        test.succeed();
    }
    @GameTest public void bundleExtractionKeepsNativeStackLimitsAndDoesNotAddAutomaticRestockDonors(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(9, bundle(0, new ItemStack(Items.OAK_SIGN, 16)));
        var plan = Blockwheel.BUILDERS.planner(p).supplyHand(p.getInventory(), null, MaterialSupply.Policy.mainOnly(), 0, new ItemStack(Items.OAK_SIGN), 99);
        test.assertTrue(plan != null && plan.count() == 16 && plan.transaction().commit() && p.getMainHandItem().getCount() == 16
                && contents(p.getInventory().getItem(9)).isEmpty(), "Bundle supply exceeded native sign capacity or protected a named bundle as a shulker template");
        var automatic = player(test); var original = bundle(0, new ItemStack(Items.STONE_BRICK_SLAB, 8)); automatic.getInventory().setItem(9, original.copy());
        Blockwheel.BUILDERS.afterUse(automatic, 0, new ItemStack(Items.STONE_BRICK_SLAB));
        test.assertTrue(automatic.getMainHandItem().isEmpty() && ItemStack.matches(original, automatic.getInventory().getItem(9)), "Easy Place bundle access leaked into ordinary hand restock"); test.succeed();
    }
}
