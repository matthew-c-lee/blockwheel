package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.MaterialSupply;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Bucket replacement after native use, default loose supply, capacity and exact atomic returns. */
public final class BucketRestockGameTests {
    private static ServerPlayer player(GameTestHelper test, InteractionHand hand, Item bucket) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true));
        if (hand == InteractionHand.OFF_HAND) p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        p.setItemInHand(hand, new ItemStack(bucket)); return p;
    }
    private static BlockPos floor(GameTestHelper test, ServerPlayer p) {
        var floor = test.absolutePos(new BlockPos(3, 0, 1)); test.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        test.getLevel().setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(1, 1, 1))));
        var delta = Vec3.atCenterOf(floor).add(0, .5, 0).subtract(p.getEyePosition());
        p.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))); return floor;
    }
    @GameTest public void waterAndLavaPlacementRestockEitherHandByDefaultAndKeepTheEmptyBucket(GameTestHelper test) {
        for (var hand : InteractionHand.values()) for (var item : new Item[]{Items.WATER_BUCKET, Items.LAVA_BUCKET}) {
            var p = player(test, hand, item); var floor = floor(test, p); p.getInventory().setItem(9, new ItemStack(item));
            var result = p.gameMode.useItem(p, test.getLevel(), p.getItemInHand(hand), hand);
            test.assertTrue(result.consumesAction() && test.getLevel().getBlockState(floor.above()).is(item == Items.WATER_BUCKET ? Blocks.WATER : Blocks.LAVA), "Native bucket did not place fluid");
            test.assertTrue(p.getItemInHand(hand).is(item) && p.getItemInHand(hand).getCount() == 1 && p.getInventory().getItem(9).is(Items.BUCKET)
                    && (hand == InteractionHand.MAIN_HAND || p.getMainHandItem().is(Items.DIAMOND_PICKAXE)), "Bucket placement did not restock or preserve the returned bucket/tool by default");
        }
        test.succeed();
    }
    @GameTest public void powderSnowPlacementKeepsItsReturnedBucketAndRestocks(GameTestHelper test) {
        for (var hand : InteractionHand.values()) {
            var p = player(test, hand, Items.POWDER_SNOW_BUCKET); var floor = floor(test, p);
            p.getInventory().setItem(9, new ItemStack(Items.POWDER_SNOW_BUCKET));
            var result = p.gameMode.useItemOn(p, test.getLevel(), p.getItemInHand(hand), hand,
                    new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false));
            test.assertTrue(result.consumesAction() && test.getLevel().getBlockState(floor.above()).is(Blocks.POWDER_SNOW)
                    && p.getItemInHand(hand).is(Items.POWDER_SNOW_BUCKET) && p.getInventory().getItem(9).is(Items.BUCKET), "Powder snow did not restock through the block-use hook");
        }
        test.succeed();
    }
    @GameTest public void fillingTheLastEmptyBucketRestocksEmptiesAndStoresTheWater(GameTestHelper test) {
        for (var hand : InteractionHand.values()) {
            var p = player(test, hand, Items.BUCKET); var floor = floor(test, p);
            test.getLevel().setBlockAndUpdate(floor.above(), Blocks.WATER.defaultBlockState()); p.getInventory().setItem(9, new ItemStack(Items.BUCKET, 4));
            var result = p.gameMode.useItem(p, test.getLevel(), p.getItemInHand(hand), hand);
            test.assertTrue(result.consumesAction() && test.getLevel().getBlockState(floor.above()).isAir()
                    && p.getItemInHand(hand).is(Items.BUCKET) && p.getItemInHand(hand).getCount() == 4
                    && p.getInventory().getItem(9).is(Items.WATER_BUCKET), "Filling the last bucket did not refill empties and keep the collected water");
        }
        test.succeed();
    }
    @GameTest public void milkingAndFishCaptureUseTheSuccessfulEntityInteraction(GameTestHelper test) {
        for (var hand : InteractionHand.values()) {
            var p = player(test, hand, Items.BUCKET); var cow = test.spawn(EntityTypes.COW, new BlockPos(2, 1, 2)); cow.setNoAi(true);
            p.getInventory().setItem(9, new ItemStack(Items.BUCKET, 3));
            var result = p.interactOn(cow, hand, cow.position());
            test.assertTrue(result.consumesAction() && p.getItemInHand(hand).is(Items.BUCKET) && p.getItemInHand(hand).getCount() == 3
                    && p.getInventory().getItem(9).is(Items.MILK_BUCKET), "Milking did not restock empty buckets and preserve milk");
            var fishPlayer = player(test, hand, Items.WATER_BUCKET); var fish = test.spawn(EntityTypes.COD, new BlockPos(2, 1, 2)); fish.setNoAi(true);
            fishPlayer.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
            var caught = fishPlayer.interactOn(fish, hand, fish.position());
            test.assertTrue(caught.consumesAction() && fish.isRemoved() && fishPlayer.getItemInHand(hand).is(Items.WATER_BUCKET)
                    && fishPlayer.getInventory().getItem(9).is(Items.COD_BUCKET), "Fish capture lost its bucket or failed to replace the spent water bucket");
        }
        test.succeed();
    }
    @GameTest public void bucketRefillRespectsAdditionalAmountAndUsesTheExclusiveThreshold(GameTestHelper test) {
        var p = player(test, InteractionHand.OFF_HAND, Items.BUCKET); p.getOffhandItem().setCount(6); p.getInventory().setItem(9, new ItemStack(Items.BUCKET, 16));
        Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(Items.BUCKET, 7));
        test.assertTrue(p.getOffhandItem().getCount() == 6, "Bucket refilled at the exclusive threshold");
        p.getOffhandItem().setCount(5);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withRestock(new RestockSettings(6, 7, false)));
        Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(Items.BUCKET, 6));
        test.assertTrue(p.getOffhandItem().getCount() == 12 && p.getInventory().getItem(9).getCount() == 9, "Empty bucket refill ignored default eligibility or configured quantity"); test.succeed();
    }
    @GameTest public void milkAndMobBucketReturnsKeepTheActualVanillaResult(GameTestHelper test) {
        for (var item : new Item[]{Items.MILK_BUCKET, Items.COD_BUCKET, Items.SALMON_BUCKET, Items.AXOLOTL_BUCKET, Items.TADPOLE_BUCKET}) {
            var p = player(test, InteractionHand.OFF_HAND, Items.BUCKET); p.getInventory().setItem(9, new ItemStack(item));
            Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(item));
            test.assertTrue(p.getOffhandItem().is(item) && p.getInventory().getItem(9).is(Items.BUCKET), "A recognized bucket return could not restock exact main-storage copies");
        }
        test.succeed();
    }
    @GameTest public void bucketSwapCanUseAFreedDonorSlotButNeverDropsReturnedOverflow(GameTestHelper test) {
        var p = player(test, InteractionHand.MAIN_HAND, Items.BUCKET);
        for (int slot = 9; slot < 36; slot++) p.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
        Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(p.getMainHandItem().is(Items.WATER_BUCKET) && p.getInventory().getItem(9).is(Items.BUCKET), "A full inventory could not swap into the freed donor slot");
        p.getInventory().setItem(0, new ItemStack(Items.BUCKET)); p.getInventory().setItem(9, new ItemStack(Items.DIRT, 64));
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.SHULKER_SUPPLY, true));
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.WATER_BUCKET)); p.getEnderChestInventory().setItem(0, box.copy());
        Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(p.getMainHandItem().is(Items.BUCKET) && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "A blocked bucket return partially withdrew remote supplies"); test.succeed();
    }
    @GameTest public void bucketShulkerSupplyHonorsNamedReservesAndTheNonBlockPreference(GameTestHelper test) {
        var p = player(test, InteractionHand.OFF_HAND, Items.WATER_BUCKET);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.SHULKER_SUPPLY, true).withRestock(new RestockSettings(1, 7, false)));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.BUCKET, 4)));
        Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(Items.BUCKET));
        test.assertTrue(p.getOffhandItem().is(Items.BUCKET) && p.getOffhandItem().getCount() == 3
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 1
                && p.getInventory().getItem(9).is(Items.WATER_BUCKET), "Empty bucket supply did not preserve named reserve or honor building eligibility"); test.succeed();
    }
    @GameTest public void staleBucketSwapPlansAndDisabledFeaturesLeaveEveryStackUntouched(GameTestHelper test) {
        for (boolean changeHand : new boolean[]{false, true}) {
            var p = player(test, InteractionHand.MAIN_HAND, Items.BUCKET); p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
            var plan = Blockwheel.BUILDERS.planner(p).restock(p.getInventory(), null, MaterialSupply.Policy.mainOnly(), 0, new ItemStack(Items.WATER_BUCKET), 32);
            test.assertTrue(plan != null && p.getMainHandItem().is(Items.BUCKET) && p.getInventory().getItem(9).is(Items.WATER_BUCKET), "Bucket planning mutated live state or found no donor");
            if (changeHand) p.getInventory().setItem(0, new ItemStack(Items.LAVA_BUCKET)); else p.getInventory().setItem(9, new ItemStack(Items.LAVA_BUCKET));
            var held = p.getMainHandItem().copy(); var donor = p.getInventory().getItem(9).copy();
            test.assertTrue(!plan.transaction().commit() && ItemStack.matches(held, p.getMainHandItem()) && ItemStack.matches(donor, p.getInventory().getItem(9)), "Stale bucket swap partially committed");
        }
        for (boolean master : new boolean[]{false, true}) {
            var p = player(test, InteractionHand.MAIN_HAND, Items.BUCKET); p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET));
            Blockwheel.BUILDERS.configure(p, master ? Blockwheel.BUILDERS.settings(p).withEnabled(false) : Blockwheel.BUILDERS.settings(p).withFeature(Feature.RESTOCK, false));
            Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(p.getMainHandItem().is(Items.BUCKET) && p.getInventory().getItem(9).is(Items.WATER_BUCKET), "Disabled Builder/restock refilled buckets");
        }
        test.succeed();
    }
    @GameTest public void bucketRestockDoesNotUseOtherLooseHotbarOrHandDonorsOrUnrelatedReturns(GameTestHelper test) {
        var p = player(test, InteractionHand.OFF_HAND, Items.BUCKET); p.getInventory().setItem(0, new ItemStack(Items.WATER_BUCKET)); p.getInventory().setItem(5, new ItemStack(Items.WATER_BUCKET));
        Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(p.getOffhandItem().is(Items.BUCKET) && p.getMainHandItem().is(Items.WATER_BUCKET) && p.getInventory().getItem(5).is(Items.WATER_BUCKET), "Bucket refill spent another held/hotbar stack");
        p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET)); p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE));
        Blockwheel.BUILDERS.afterUse(p, Inventory.SLOT_OFFHAND, new ItemStack(Items.WATER_BUCKET));
        test.assertTrue(p.getOffhandItem().is(Items.GLASS_BOTTLE) && p.getInventory().getItem(9).is(Items.WATER_BUCKET), "Bucket exception overwrote an unrelated returned item"); test.succeed();
    }
}
