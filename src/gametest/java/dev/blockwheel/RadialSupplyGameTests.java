package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.network.Payloads;
import dev.blockwheel.server.BuilderServerConfig;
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

/** Zero-output radial operations reuse permitted restock material while keeping every physical remainder. */
public final class RadialSupplyGameTests {
    private static ServerPlayer player(GameTestHelper test, boolean logs) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withFeature(Feature.WOOD_TRAPDOORS, true).withFeature(Feature.EXPERIMENTAL_WOOD, logs)
                .withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false));
        p.getInventory().setItem(0, new ItemStack(Items.DARK_OAK_SLAB)); return p;
    }
    private static void convert(ServerPlayer p) {
        convert(p, "blockwheel:trapdoor");
    }
    private static void convert(ServerPlayer p, String shape) {
        var wheel = Blockwheel.CONVERSIONS.prepare(p, 0); if (wheel == null) throw new AssertionError("No slab wheel");
        Blockwheel.CONVERSIONS.convert(p, new Payloads.Convert(wheel.token(), shape));
    }
    private static long units(ServerPlayer p) {
        var materials = Blockwheel.BUILDERS.materials(p);
        return MaterialSupply.totalUnits(new InventoryTransaction(p.getInventory(), p.getEnderChestInventory()), materials,
                materials.resolve(Items.DARK_OAK_SLAB).family(), false);
    }
    private static int inside(ItemStack box) { return ShulkerSupplyGameTests.contents(box).get(0).getCount(); }
    @GameTest public void insufficientSlabUsesBoxedPlanksToMakeTheSelectedTrapdoor(GameTestHelper test) {
        var p = player(test, false); var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_PLANKS, 4));
        p.getEnderChestInventory().setItem(0, box.copy()); long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && p.getInventory().getItem(9).is(Items.DARK_OAK_SLAB) && p.getInventory().getItem(9).getCount() == 1
                && inside(p.getEnderChestInventory().getItem(0)) == 1 && units(p) == before,
                "A zero-output slab conversion did not acquire its target from protected boxed planks");
        var metadata = p.getEnderChestInventory().getItem(0).copy(); metadata.set(DataComponents.CONTAINER, box.get(DataComponents.CONTAINER));
        test.assertTrue(ItemStack.matches(metadata, box), "Radial supply changed shulker metadata"); test.succeed();
    }
    @GameTest public void heldSlabCompletesFiveBoxedSlabsWithoutInventingAFraction(GameTestHelper test) {
        var p = player(test, false); p.getInventory().setItem(10, ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_SLAB, 5)));
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 0 && inside(p.getInventory().getItem(10)) == 0 && units(p) == before,
                "The held slab could not complete a batch from five supplied slabs"); test.succeed();
    }
    @GameTest public void boxedLogsReturnPhysicalPlankChangeAndKeepTheDisplacedSlab(GameTestHelper test) {
        var p = player(test, true); p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 2)));
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && p.getInventory().countItem(Items.DARK_OAK_PLANKS) == 1 && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1
                && inside(p.getEnderChestInventory().getItem(0)) == 1 && units(p) == before,
                "Log supply lost change, the original slab or a protected log"); test.succeed();
    }
    @GameTest public void zeroOutputSupplyRespectsBuilderSupplyEnderAndServerGates(GameTestHelper test) {
        var p = player(test, false); var enabled = Blockwheel.BUILDERS.settings(p);
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_PLANKS, 4)); p.getEnderChestInventory().setItem(0, box.copy());
        for (var settings : new BuilderSettings[]{enabled.withEnabled(false), enabled.withFeature(Feature.SHULKER_SUPPLY, false),
                enabled.withFeature(Feature.ENDER_ACCESS, false)}) {
            Blockwheel.BUILDERS.configure(p, settings); convert(p);
            test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_SLAB) && p.getMainHandItem().getCount() == 1
                    && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "Manual supply bypassed a saved gate");
        }
        boolean allowed = Blockwheel.BUILDERS.enderAllowed();
        try {
            Blockwheel.BUILDERS.configure(p, enabled); Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(false)); convert(p);
            test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_SLAB) && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)),
                    "Manual supply bypassed server ender policy");
        } finally { Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(allowed)); }
        test.succeed();
    }
    @GameTest public void radialSupplyNeverSpendsOtherHandsLooseEnderOrIneligibleBoxContents(GameTestHelper test) {
        var p = player(test, true); p.getInventory().setItem(5, new ItemStack(Items.DARK_OAK_LOG, 64));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_LOG, 64));
        p.getEnderChestInventory().setItem(1, new ItemStack(Items.DARK_OAK_LOG, 64));
        var custom = new ItemStack(Items.DARK_OAK_LOG, 12); custom.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_PLANKS), new ItemStack(Items.SPRUCE_LOG, 12),
                new ItemStack(Items.STRIPPED_DARK_OAK_LOG, 12), custom); p.getEnderChestInventory().setItem(0, box.copy());
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_SLAB) && p.getInventory().getItem(5).getCount() == 64
                && p.getOffhandItem().getCount() == 64 && p.getEnderChestInventory().getItem(1).getCount() == 64
                && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)) && units(p) == before,
                "Radial supply crossed source boundaries or spent protected/customized/wrong-family material"); test.succeed();
    }
    @GameTest public void supplyChangeAndDisplacementMustFitBeforeAnythingIsSpent(GameTestHelper test) {
        var p = player(test, true); for (int slot = 9; slot < 36; slot++) p.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_LOG)); p.getEnderChestInventory().setItem(0, box.copy());
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_SLAB) && ItemStack.matches(box, p.getEnderChestInventory().getItem(0))
                && p.getInventory().countItem(Items.DIRT) == 27 * 64 && units(p) == before, "Full storage caused a partial supply withdrawal");
        p.getInventory().setItem(9, ItemStack.EMPTY); p.getInventory().setItem(10, ItemStack.EMPTY); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && p.getInventory().countItem(Items.DARK_OAK_PLANKS) == 1 && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1
                && inside(p.getEnderChestInventory().getItem(0)) == 0 && units(p) == before, "Supply did not commit after change and slab could fit"); test.succeed();
    }
    @GameTest public void successfulLocalConversionDoesNotWithdrawExtraSupply(GameTestHelper test) {
        var p = player(test, false); p.getInventory().setItem(0, new ItemStack(Items.DARK_OAK_SLAB, 6));
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_PLANKS, 64)); p.getEnderChestInventory().setItem(0, box.copy());
        convert(p); test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)), "A successful local conversion unexpectedly topped up from a box"); test.succeed();
    }
    @GameTest public void existingExactTargetsKeepPriorityAndManualSupplyDoesNotNeedAutomaticRestock(GameTestHelper test) {
        var p = player(test, true); Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.RESTOCK, false));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_TRAPDOOR, 3), new ItemStack(Items.DARK_OAK_LOG, 8));
        p.getEnderChestInventory().setItem(0, box.copy()); convert(p); var contents = ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0));
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 2
                && contents.get(0).getCount() == 1 && contents.get(1).getCount() == 8 && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1,
                "Manual supply changed exact-target priority, named reserves or feature independence"); test.succeed();
    }
    @GameTest public void suppliedConversionStillFitsOnlyOneActualTargetStack(GameTestHelper test) {
        var p = player(test, true); p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_LOG, 64)));
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 64
                && p.getInventory().countItem(Items.DARK_OAK_TRAPDOOR) == 64 && inside(p.getEnderChestInventory().getItem(0)) == 16
                && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1 && units(p) == before, "Radial supply exceeded its target cap or lost material"); test.succeed();
    }
    @GameTest public void fallbackSharesMainCarriedAndEnderMaterialAcrossOneTransaction(GameTestHelper test) {
        var p = player(test, false); p.getInventory().setItem(9, new ItemStack(Items.DARK_OAK_PLANKS));
        p.getInventory().setItem(10, ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_PLANKS)));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_PLANKS)));
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && inside(p.getInventory().getItem(10)) == 0 && inside(p.getEnderChestInventory().getItem(0)) == 0
                && p.getInventory().countItem(Items.DARK_OAK_PLANKS) == 0 && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1
                && units(p) == before, "Restock supply tiers did not combine atomically for the requested shape"); test.succeed();
    }
    @GameTest public void staleSuppliedConversionRejectsBothHandAndBoxWrites(GameTestHelper test) {
        for (boolean changeBox : new boolean[]{false, true}) {
            var p = player(test, false); var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_PLANKS, 4));
            p.getEnderChestInventory().setItem(0, original.copy());
            var plan = Blockwheel.BUILDERS.planner(p).supplyConversion(p.getInventory(), p.getEnderChestInventory(),
                    Blockwheel.BUILDERS.supplyPolicy(p, false, false), 0, new ItemStack(Items.DARK_OAK_TRAPDOOR), 64);
            test.assertTrue(plan != null, "Missing supplied-conversion plan");
            var changed = ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_PLANKS, 5));
            if (changeBox) p.getEnderChestInventory().setItem(0, changed.copy());
            else p.getInventory().setItem(0, new ItemStack(Items.DARK_OAK_SLAB, 2));
            test.assertTrue(!plan.transaction().commit() && p.getMainHandItem().is(Items.DARK_OAK_SLAB)
                    && p.getMainHandItem().getCount() == (changeBox ? 1 : 2) && p.getInventory().getItem(9).isEmpty()
                    && ItemStack.matches(p.getEnderChestInventory().getItem(0), changeBox ? changed : original),
                    "Stale radial supply partially changed the source, destination or displacement");
        }
        test.succeed();
    }
    @GameTest public void schematicSupplyStillCannotSpendItsDisplacedHeldStack(GameTestHelper test) {
        var p = player(test, false); var original = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_SLAB, 5));
        p.getEnderChestInventory().setItem(0, original.copy());
        var plan = Blockwheel.BUILDERS.planner(p).supplyHand(p.getInventory(), p.getEnderChestInventory(),
                Blockwheel.BUILDERS.supplyPolicy(p, false, false), 0, new ItemStack(Items.DARK_OAK_TRAPDOOR), 64);
        test.assertTrue(plan == null && p.getMainHandItem().is(Items.DARK_OAK_SLAB) && p.getMainHandItem().getCount() == 1
                && ItemStack.matches(p.getEnderChestInventory().getItem(0), original),
                "The radial's held-source exception leaked into automatic schematic supply"); test.succeed();
    }
    @GameTest public void suppliedSignsRespectTheirActualSixteenItemStackLimit(GameTestHelper test) {
        var p = player(test, false); p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_PLANKS, 64)));
        long before = units(p); convert(p, "blockwheel:sign");
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_SIGN) && p.getMainHandItem().getCount() == 16
                && p.getInventory().countItem(Items.DARK_OAK_SIGN) == 16 && inside(p.getEnderChestInventory().getItem(0)) == 32
                && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1 && units(p) == before,
                "Radial resupply used a fixed 64-item cap or produced extra target stacks"); test.succeed();
    }
    @GameTest public void mainOnlyFallbackUsesRestockCompositionWithoutGrantingBoxAccess(GameTestHelper test) {
        var p = player(test, true); Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.SHULKER_SUPPLY, false));
        p.getInventory().setItem(9, new ItemStack(Items.DARK_OAK_LOG));
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_LOG, 64)); p.getEnderChestInventory().setItem(0, box.copy());
        long before = units(p); convert(p);
        test.assertTrue(p.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getMainHandItem().getCount() == 1
                && p.getInventory().countItem(Items.DARK_OAK_PLANKS) == 1 && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 1
                && ItemStack.matches(box, p.getEnderChestInventory().getItem(0)) && units(p) == before,
                "Main-storage fallback required shulker access or spent an unavailable remote source"); test.succeed();
    }
}
