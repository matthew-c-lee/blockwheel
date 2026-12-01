package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.network.Payloads;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Server-selected radial hand, immutable snapshots, ordinary planning and supply into the offhand. */
public final class OffhandWheelGameTests {
    private static ServerPlayer player(GameTestHelper test, boolean builder) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(builder)
                .withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false));
        var tool = new ItemStack(Items.DIAMOND_PICKAXE); tool.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this tool"));
        tool.set(DataComponents.DAMAGE, 17); p.getInventory().setItem(0, tool);
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 17)); return p;
    }
    private static Payloads.Wheel wheel(ServerPlayer p) {
        var wheel = Blockwheel.CONVERSIONS.prepare(p, p.getInventory().getSelectedSlot());
        if (wheel == null) throw new AssertionError("Non-block main hand did not open an offhand wheel"); return wheel;
    }
    private static void convert(ServerPlayer p, String shape) {
        var wheel = wheel(p); Blockwheel.CONVERSIONS.convert(p, new Payloads.Convert(wheel.token(), shape));
    }
    @GameTest public void offhandSnapshotsRoundTripAndRejectInvalidHandBindings(GameTestHelper test) {
        var p = player(test, false); var wheel = wheel(p);
        for (int selected : new int[]{0, 8}) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), test.getLevel().registryAccess());
            try {
                var message = new Payloads.OffhandWheel(selected, wheel); Payloads.OffhandWheel.CODEC.encode(buffer, message);
                test.assertTrue(Payloads.OffhandWheel.CODEC.decode(buffer).equals(message), "Offhand wheel lost its selected slot or source snapshot");
            } finally { buffer.release(); }
        }
        for (int invalid : new int[]{-1, 9, 40}) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), test.getLevel().registryAccess()); boolean rejected = false;
            try {
                buffer.writeVarInt(invalid); Payloads.Wheel.CODEC.encode(buffer, wheel);
                try { Payloads.OffhandWheel.CODEC.decode(buffer); } catch (IllegalArgumentException expected) { rejected = true; }
            } finally { buffer.release(); }
            test.assertTrue(rejected, "Offhand payload accepted invalid hotbar binding " + invalid);
        }
        for (boolean legacy : new boolean[]{false, true}) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), test.getLevel().registryAccess()); boolean rejected = false;
            try {
                if (!legacy) buffer.writeVarInt(0);
                var wrongHand = legacy ? wheel : new Payloads.Wheel(wheel.token(), 0, wheel.sourceItem(), wheel.count(), wheel.sourceUnits(), wheel.familyItem(), wheel.options());
                Payloads.Wheel.CODEC.encode(buffer, wrongHand);
                try { if (legacy) Payloads.Wheel.CODEC.decode(buffer); else Payloads.OffhandWheel.CODEC.decode(buffer); }
                catch (IllegalArgumentException expected) { rejected = true; }
            } finally { buffer.release(); }
            test.assertTrue(rejected, "Wheel payload accepted the other hand's source slot");
        }
        test.succeed();
    }
    @GameTest public void toolInMainConvertsStoneBricksInOffhandWithBuilderDisabled(GameTestHelper test) {
        var p = player(test, false); var tool = p.getMainHandItem().copy(); var wheel = wheel(p);
        test.assertTrue(wheel.slot() == Inventory.SLOT_OFFHAND && wheel.sourceItem().equals("minecraft:stone_bricks"), "Wrong radial source hand");
        var request = new Payloads.Convert(wheel.token(), "blockwheel:stairs"); Blockwheel.CONVERSIONS.convert(p, request);
        test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICK_STAIRS) && p.getOffhandItem().getCount() == 17
                && ItemStack.matches(p.getMainHandItem(), tool), "Offhand conversion changed the tool or used the main hand");
        Blockwheel.CONVERSIONS.convert(p, request);
        test.assertTrue(p.getOffhandItem().getCount() == 17 && p.getInventory().countItem(Items.STONE_BRICK_STAIRS) == 17,
                "An offhand wheel token could be replayed"); test.succeed();
    }
    @GameTest public void emptyAndOtherNonBlockMainHandsUseTheOffhand(GameTestHelper test) {
        var p = player(test, false);
        for (var main : new ItemStack[]{ItemStack.EMPTY, new ItemStack(Items.HONEYCOMB), new ItemStack(Items.BREAD), new ItemStack(Items.SNOWBALL)}) {
            p.getInventory().setItem(0, main.copy()); p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 3));
            convert(p, "blockwheel:slab");
            test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICK_SLAB) && p.getOffhandItem().getCount() == 6
                    && ItemStack.matches(p.getMainHandItem(), main), "Non-block hand selection lost or replaced a main-hand item");
        }
        test.succeed();
    }
    @GameTest public void mainHandBlocksHavePriorityEvenWhenTheyAreUnsupportedOrCustomized(GameTestHelper test) {
        var p = player(test, false); p.getInventory().setItem(0, new ItemStack(Items.STONE_BRICKS, 5));
        var wheel = wheel(p); test.assertTrue(wheel.slot() == 0, "Offhand took priority over a main-hand block");
        Blockwheel.CONVERSIONS.convert(p, new Payloads.Convert(wheel.token(), "blockwheel:stairs"));
        test.assertTrue(p.getMainHandItem().is(Items.STONE_BRICK_STAIRS) && p.getMainHandItem().getCount() == 5
                && p.getOffhandItem().is(Items.STONE_BRICKS) && p.getOffhandItem().getCount() == 17, "Main-hand conversion spent the offhand");
        p.getInventory().setItem(0, new ItemStack(Items.DIRT)); test.assertTrue(Blockwheel.CONVERSIONS.prepare(p, 0) == null, "Unsupported main block fell through to the offhand");
        var custom = new ItemStack(Items.STONE_BRICKS); custom.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
        p.getInventory().setItem(0, custom); test.assertTrue(Blockwheel.CONVERSIONS.prepare(p, 0) == null, "Customized main block fell through to the offhand");
        test.succeed();
    }
    @GameTest public void openingRequestsCannotChooseOffhandOrAnInactiveHotbarSlot(GameTestHelper test) {
        var p = player(test, false);
        for (int slot : new int[]{-1, 1, 9, 39, Inventory.SLOT_OFFHAND, 41})
            test.assertTrue(Blockwheel.CONVERSIONS.prepare(p, slot) == null, "Untrusted opening slot was accepted: " + slot);
        test.assertTrue(p.getMainHandItem().is(Items.DIAMOND_PICKAXE) && p.getOffhandItem().getCount() == 17, "Invalid opening request changed inventory"); test.succeed();
    }
    @GameTest public void offhandWheelRejectsChangesToSelectionMainHandOrOffhand(GameTestHelper test) {
        for (int change = 0; change < 5; change++) {
            var p = player(test, true); var wheel = wheel(p);
            if (change == 0) p.getInventory().setSelectedSlot(1);
            if (change == 1) p.getInventory().setItem(0, new ItemStack(Items.STONE));
            if (change == 2) p.getMainHandItem().set(DataComponents.DAMAGE, 18);
            if (change == 3) p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 16));
            if (change == 4) p.getOffhandItem().set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
            var main = p.getMainHandItem().copy(); var offhand = p.getOffhandItem().copy();
            Blockwheel.CONVERSIONS.convert(p, new Payloads.Convert(wheel.token(), "blockwheel:stairs"));
            test.assertTrue(ItemStack.matches(main, p.getMainHandItem()) && ItemStack.matches(offhand, p.getOffhandItem())
                    && p.getInventory().countItem(Items.STONE_BRICK_STAIRS) == 0, "A stale offhand wheel committed after change " + change);
        }
        test.succeed();
    }
    @GameTest public void offhandConversionKeepsFractionsAndCappedOutputInTheirProperSlots(GameTestHelper test) {
        var p = player(test, false); var tool = p.getMainHandItem().copy();
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_SLAB, 3)); convert(p, "blockwheel:block");
        test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICKS) && p.getOffhandItem().getCount() == 1
                && p.getInventory().getItem(9).is(Items.STONE_BRICK_SLAB) && p.getInventory().getItem(9).getCount() == 1,
                "Offhand fractional conversion lost its physical remainder");
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_SLAB)); convert(p, "blockwheel:block");
        test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICKS) && p.getOffhandItem().getCount() == 1 && p.getInventory().getItem(9).isEmpty(),
                "Builder-off offhand conversion could not borrow its minimal matching slab");
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 64)); convert(p, "blockwheel:slab");
        test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICK_SLAB) && p.getOffhandItem().getCount() == 64
                && p.getInventory().getItem(9).is(Items.STONE_BRICKS) && p.getInventory().getItem(9).getCount() == 32
                && ItemStack.matches(p.getMainHandItem(), tool), "Capped offhand output lost raw change or changed the main tool"); test.succeed();
    }
    @GameTest public void builderOffhandConversionCanConsolidateMainStorage(GameTestHelper test) {
        var p = player(test, true); var tool = p.getMainHandItem().copy();
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_STAIRS));
        p.getInventory().setItem(9, new ItemStack(Items.STONE_BRICKS, 3)); convert(p, "blockwheel:slab");
        test.assertTrue(p.getOffhandItem().is(Items.STONE_BRICK_SLAB) && p.getOffhandItem().getCount() == 8
                && p.getInventory().getItem(9).isEmpty() && ItemStack.matches(tool, p.getMainHandItem()), "Offhand Builder consolidation used the wrong destination"); test.succeed();
    }
    @GameTest public void offhandSupplyCanCompleteAHeldSlabWithProtectedBoxedSlabs(GameTestHelper test) {
        var p = player(test, true); var tool = p.getMainHandItem().copy();
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.SHULKER_SUPPLY, true).withFeature(Feature.WOOD_TRAPDOORS, true));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_SLAB));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_SLAB, 6)));
        convert(p, "blockwheel:trapdoor");
        test.assertTrue(p.getOffhandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getOffhandItem().getCount() == 1
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 1
                && p.getInventory().countItem(Items.DARK_OAK_SLAB) == 0 && ItemStack.matches(tool, p.getMainHandItem()),
                "Offhand fallback could not complete a held batch or spent a protected reserve/main tool"); test.succeed();
    }
    @GameTest public void offhandSupplyStoresPhysicalChangeAndAbortsWhenStorageIsFull(GameTestHelper test) {
        var p = player(test, true); var tool = p.getMainHandItem().copy();
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.SHULKER_SUPPLY, true)
                .withFeature(Feature.WOOD_TRAPDOORS, true).withFeature(Feature.EXPERIMENTAL_WOOD, true));
        p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_SLAB));
        var box = ShulkerSupplyGameTests.box(false, new ItemStack(Items.DARK_OAK_LOG)); p.getEnderChestInventory().setItem(0, box.copy());
        for (int slot = 9; slot < 36; slot++) p.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        convert(p, "blockwheel:trapdoor");
        test.assertTrue(p.getOffhandItem().is(Items.DARK_OAK_SLAB) && ItemStack.matches(box, p.getEnderChestInventory().getItem(0))
                && ItemStack.matches(tool, p.getMainHandItem()), "Full storage caused a partial offhand supply conversion");
        p.getInventory().setItem(9, ItemStack.EMPTY); p.getInventory().setItem(10, ItemStack.EMPTY); convert(p, "blockwheel:trapdoor");
        test.assertTrue(p.getOffhandItem().is(Items.DARK_OAK_TRAPDOOR) && p.getOffhandItem().getCount() == 1
                && p.getInventory().getItem(9).is(Items.DARK_OAK_PLANKS) && p.getInventory().getItem(10).is(Items.DARK_OAK_SLAB)
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).isEmpty() && ItemStack.matches(tool, p.getMainHandItem()),
                "Offhand supplied output or physical leftovers used the main hand"); test.succeed();
    }
}
