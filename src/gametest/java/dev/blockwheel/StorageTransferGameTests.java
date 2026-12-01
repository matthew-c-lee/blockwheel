package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Completed inbound menu transfers normalize only material that has reached player main storage. */
public final class StorageTransferGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel(); player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent(); player.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(player, new BuilderSettings(true, Feature.NORMALIZE.bit()));
        player.containerMenu = ChestMenu.oneRow(7, player.getInventory());
        return player;
    }
    private static void click(ServerPlayer player, int slot, int button, ContainerInput input) {
        player.containerMenu.clicked(slot, button, input, player);
    }
    private static long units(ServerPlayer player) {
        long total = 0;
        var stacks = new java.util.ArrayList<ItemStack>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) stacks.add(player.getInventory().getItem(i));
        for (var slot : player.containerMenu.slots) if (slot.container != player.getInventory()) stacks.add(slot.getItem());
        stacks.add(player.containerMenu.getCarried());
        for (var stack : stacks) {
            var material = Blockwheel.BUILDERS.materials(player).resolve(stack);
            if (material != null) total += (long) stack.getCount() * material.form().units();
        }
        return total;
    }
    private static void finish(GameTestHelper test, ServerPlayer player) { player.containerMenu = player.inventoryMenu; test.succeed(); }

    @GameTest public void chestCursorPlacementNormalizesAtTheChosenMainSlot(GameTestHelper test) {
        var p = player(test); p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_STAIRS, 17));
        p.containerMenu.getSlot(1).set(new ItemStack(Items.STONE_BRICK_STAIRS, 5));
        p.getInventory().setItem(0, new ItemStack(Items.STONE_BRICK_STAIRS, 19));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_STAIRS, 7));
        p.getInventory().setItem(14, new ItemStack(Items.STONE_BRICKS, 10)); long before = units(p);
        click(p, 0, 0, ContainerInput.PICKUP);
        test.assertTrue(p.containerMenu.getCarried().is(Items.STONE_BRICK_STAIRS) && p.containerMenu.getCarried().getCount() == 17,
                "Picking up chest stairs converted the cursor");
        click(p, 23, 0, ContainerInput.PICKUP);
        test.assertTrue(p.getInventory().getItem(23).is(Items.STONE_BRICKS) && p.getInventory().getItem(23).getCount() == 17
                && p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(14).getCount() == 10 && p.containerMenu.getCarried().isEmpty(),
                "Chest stairs did not normalize in the clicked main-storage destination");
        test.assertTrue(p.containerMenu.getSlot(1).getItem().is(Items.STONE_BRICK_STAIRS) && p.containerMenu.getSlot(1).getItem().getCount() == 5
                && p.getMainHandItem().getCount() == 19 && p.getOffhandItem().getCount() == 7 && units(p) == before,
                "Inbound normalization crossed storage boundaries or lost material"); finish(test, p);
    }
    @GameTest public void chestShiftClickMergesBaseStacksBeforeEmptyStorage(GameTestHelper test) {
        var p = player(test); for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        p.getInventory().setItem(14, new ItemStack(Items.STONE_BRICKS, 10));
        p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_STAIRS, 17)); long before = units(p);
        click(p, 0, 0, ContainerInput.QUICK_MOVE);
        test.assertTrue(p.getInventory().getItem(14).is(Items.STONE_BRICKS) && p.getInventory().getItem(14).getCount() == 27
                && p.getInventory().getItem(35).isEmpty() && p.containerMenu.getSlot(0).getItem().isEmpty() && units(p) == before,
                "Chest shift-click did not merge converted blocks or conserve material"); finish(test, p);
    }
    @GameTest public void chestDragKeepsBothDestinationsAndTheOriginalCursorRemainder(GameTestHelper test) {
        var p = player(test); p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_STAIRS, 4)); long before = units(p);
        click(p, 0, 0, ContainerInput.PICKUP);
        click(p, -999, AbstractContainerMenu.getQuickcraftMask(0, 1), ContainerInput.QUICK_CRAFT);
        click(p, 20, AbstractContainerMenu.getQuickcraftMask(1, 1), ContainerInput.QUICK_CRAFT);
        click(p, 23, AbstractContainerMenu.getQuickcraftMask(1, 1), ContainerInput.QUICK_CRAFT);
        test.assertTrue(p.getInventory().countItem(Items.STONE_BRICKS) == 0 && p.containerMenu.getCarried().getCount() == 4,
                "An incomplete chest drag converted material");
        click(p, -999, AbstractContainerMenu.getQuickcraftMask(2, 1), ContainerInput.QUICK_CRAFT);
        test.assertTrue(p.getInventory().getItem(20).is(Items.STONE_BRICKS) && p.getInventory().getItem(20).getCount() == 1
                && p.getInventory().getItem(23).is(Items.STONE_BRICKS) && p.getInventory().getItem(23).getCount() == 1
                && p.containerMenu.getCarried().is(Items.STONE_BRICK_STAIRS) && p.containerMenu.getCarried().getCount() == 2
                && units(p) == before, "Chest drag converted the cursor or lost an explicit destination"); finish(test, p);
    }
    @GameTest public void chestOddSlabsKeepTheirPhysicalRemainder(GameTestHelper test) {
        var p = player(test); p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_SLAB, 3)); long before = units(p);
        click(p, 0, 0, ContainerInput.PICKUP); click(p, 23, 0, ContainerInput.PICKUP);
        test.assertTrue(p.getInventory().getItem(23).is(Items.STONE_BRICKS) && p.getInventory().getItem(23).getCount() == 1
                && p.getInventory().countItem(Items.STONE_BRICK_SLAB) == 1 && units(p) == before,
                "Chest slabs did not preserve their physical fractional change"); finish(test, p);
    }
    @GameTest public void chestOddSlabsStayIntactWhenPhysicalChangeCannotFit(GameTestHelper test) {
        var p = player(test); for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        p.getInventory().setItem(23, ItemStack.EMPTY); p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_SLAB, 3));
        long before = units(p); click(p, 0, 0, ContainerInput.PICKUP); click(p, 23, 0, ContainerInput.PICKUP);
        test.assertTrue(p.getInventory().getItem(23).is(Items.STONE_BRICK_SLAB) && p.getInventory().getItem(23).getCount() == 3
                && p.getInventory().countItem(Items.STONE_BRICKS) == 0 && p.getInventory().countItem(Items.DIRT) == 35 * 64
                && p.containerMenu.getCarried().isEmpty() && p.containerMenu.getSlot(0).getItem().isEmpty() && units(p) == before,
                "Capacity failure spent material or removed the physical remainder"); finish(test, p);
    }
    @GameTest public void chestToHotbarAndOutboundStorageTransfersKeepTheirShapes(GameTestHelper test) {
        var p = player(test); p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_STAIRS, 17));
        click(p, 0, 0, ContainerInput.PICKUP); click(p, 36, 0, ContainerInput.PICKUP);
        test.assertTrue(p.getMainHandItem().is(Items.STONE_BRICK_STAIRS) && p.getMainHandItem().getCount() == 17,
                "Chest-to-hotbar transfer converted the building shape");
        p.getInventory().setItem(23, new ItemStack(Items.STONE_BRICK_STAIRS, 5));
        click(p, 23, 0, ContainerInput.QUICK_MOVE);
        test.assertTrue(p.containerMenu.getSlot(0).getItem().is(Items.STONE_BRICK_STAIRS) && p.containerMenu.getSlot(0).getItem().getCount() == 5
                && p.getInventory().countItem(Items.STONE_BRICKS) == 0, "Outbound chest transfer normalized external contents"); finish(test, p);
    }
    @GameTest public void chestArrivalsRespectTheBuilderAndNormalizationSwitches(GameTestHelper test) {
        for (var settings : new BuilderSettings[]{new BuilderSettings(false, Feature.NORMALIZE.bit()), new BuilderSettings(true, 0)}) {
            var p = player(test); Blockwheel.BUILDERS.configure(p, settings);
            p.containerMenu.getSlot(0).set(new ItemStack(Items.STONE_BRICK_STAIRS, 17));
            click(p, 0, 0, ContainerInput.PICKUP); click(p, 23, 0, ContainerInput.PICKUP);
            test.assertTrue(p.getInventory().getItem(23).is(Items.STONE_BRICK_STAIRS) && p.getInventory().getItem(23).getCount() == 17,
                    "Disabled normalization converted a chest arrival"); p.containerMenu = p.inventoryMenu;
        }
        test.succeed();
    }
    @GameTest public void chestArrivalsPreserveCustomizedStacks(GameTestHelper test) {
        var p = player(test); var named = new ItemStack(Items.STONE_BRICK_STAIRS, 17);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep these stairs")); p.containerMenu.getSlot(0).set(named.copy());
        click(p, 0, 0, ContainerInput.PICKUP); click(p, 23, 0, ContainerInput.PICKUP);
        test.assertTrue(ItemStack.matches(p.getInventory().getItem(23), named) && p.getInventory().countItem(Items.STONE_BRICKS) == 0,
                "A chest arrival stripped item components or converted a customized stack"); finish(test, p);
    }
}
