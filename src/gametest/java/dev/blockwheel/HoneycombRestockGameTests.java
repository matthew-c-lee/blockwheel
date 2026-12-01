package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Honeycomb is a building supply even with non-block shulker restock disabled. */
public final class HoneycombRestockGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withRestock(new RestockSettings(1, 7, false))); return p;
    }
    @GameTest public void waxingCopperRestocksHoneycombFromACarriedNamedShulker(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.HONEYCOMB));
        p.getInventory().setItem(9, ShulkerSupplyGameTests.box(true, new ItemStack(Items.HONEYCOMB, 8)));
        var pos = test.absolutePos(new BlockPos(2, 1, 2)); test.getLevel().setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState());
        var result = p.gameMode.useItemOn(p, test.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        test.assertTrue(result.consumesAction() && test.getLevel().getBlockState(pos).is(Blocks.COPPER_BLOCK.waxed().unaffected())
                && p.getMainHandItem().is(Items.HONEYCOMB) && p.getMainHandItem().getCount() == 7
                && ShulkerSupplyGameTests.contents(p.getInventory().getItem(9)).get(0).getCount() == 1,
                "Waxing copper did not refill building honeycomb or spent the named reserve"); test.succeed();
    }
    @GameTest public void waxingASignRestocksOffhandHoneycombFromEnderSupply(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.HONEYCOMB));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.HONEYCOMB, 8)));
        var pos = test.absolutePos(new BlockPos(2, 1, 2)); test.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        test.getLevel().setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState());
        var result = p.gameMode.useItemOn(p, test.getLevel(), p.getOffhandItem(), InteractionHand.OFF_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        test.assertTrue(result.consumesAction() && ((SignBlockEntity) test.getLevel().getBlockEntity(pos)).isWaxed()
                && p.getOffhandItem().is(Items.HONEYCOMB) && p.getOffhandItem().getCount() == 7 && p.getMainHandItem().is(Items.DIAMOND_PICKAXE)
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 1,
                "Waxing an offhand sign did not refill honeycomb or changed the main hand"); test.succeed();
    }
    @GameTest public void unsuccessfulWaxingDoesNotTriggerAPassiveRefill(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.HONEYCOMB));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.HONEYCOMB, 8)); p.getInventory().setItem(9, box.copy());
        var pos = test.absolutePos(new BlockPos(2, 1, 2)); test.getLevel().setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
        p.gameMode.useItemOn(p, test.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        test.assertTrue(p.getMainHandItem().is(Items.HONEYCOMB) && p.getMainHandItem().getCount() == 1 && ItemStack.matches(box, p.getInventory().getItem(9)),
                "An interaction without honeycomb consumption withdrew supply"); test.succeed();
    }
}
