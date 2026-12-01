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
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Native item-frame placement in both hands preserves exact supplies and their access gates. */
public final class ItemFrameRestockGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent();
        p.getInventory().setSelectedSlot(0); p.getEnderChestInventory().clearContent();
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withRestock(new RestockSettings(1, 7, true)));
        var wall = wall(test); p.setPos(wall.getX() + .5, wall.getY(), wall.getZ() + 2.5); return p;
    }
    private static BlockPos wall(GameTestHelper test) {
        var pos = test.absolutePos(new BlockPos(2, 1, 2)); test.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()); return pos;
    }
    private static void supply(ServerPlayer p, Item item, boolean remote) {
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(item, 8));
        if (remote) p.getEnderChestInventory().setItem(0, box); else p.getInventory().setItem(9, box);
    }
    private static int source(ServerPlayer p, boolean remote) {
        return ShulkerSupplyGameTests.contents(remote ? p.getEnderChestInventory().getItem(0) : p.getInventory().getItem(9)).get(0).getCount();
    }
    @GameTest public void placingAnItemFrameRestocksFromACarriedShulker(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.ITEM_FRAME)); supply(p, Items.ITEM_FRAME, false);
        var wall = wall(test); var result = p.gameMode.useItemOn(p, test.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, .5), Direction.SOUTH, wall, false));
        test.assertTrue(result.consumesAction() && p.getMainHandItem().is(Items.ITEM_FRAME) && p.getMainHandItem().getCount() == 7
                && source(p, false) == 1 && test.getLevel().getEntitiesOfClass(ItemFrame.class, p.getBoundingBox().inflate(4)).size() == 1,
                "Native item-frame placement did not restock from a protected carried shulker"); test.succeed();
    }
    @GameTest public void placingAGlowFrameInTheOffhandRestocksFromEnderSupply(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.GLOW_ITEM_FRAME)); supply(p, Items.GLOW_ITEM_FRAME, true);
        var wall = wall(test); var result = p.gameMode.useItemOn(p, test.getLevel(), p.getOffhandItem(), InteractionHand.OFF_HAND,
                new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, .5), Direction.SOUTH, wall, false));
        test.assertTrue(result.consumesAction() && p.getOffhandItem().is(Items.GLOW_ITEM_FRAME) && p.getOffhandItem().getCount() == 7
                && p.getMainHandItem().is(Items.DIAMOND_PICKAXE) && source(p, true) == 1,
                "Offhand glow-frame placement missed remote supply, spent the reserve or changed the main hand"); test.succeed();
    }
    @GameTest public void itemFramesRemainPlaceableWhenNonBlockShulkerAccessIsDisabled(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.ITEM_FRAME)); supply(p, Items.ITEM_FRAME, true);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withRestock(new RestockSettings(1, 7, false)));
        var wall = wall(test); var result = p.gameMode.useItemOn(p, test.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, .5), Direction.SOUTH, wall, false));
        test.assertTrue(result.consumesAction() && p.getMainHandItem().is(Items.ITEM_FRAME) && p.getMainHandItem().getCount() == 7 && source(p, true) == 1,
                "The non-block switch incorrectly excluded placeable item frames"); test.succeed();
    }
}
