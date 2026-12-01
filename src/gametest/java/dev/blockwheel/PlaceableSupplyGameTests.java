package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** User-facing supply categories: world placement stays available while ordinary consumables obey the switch. */
public final class PlaceableSupplyGameTests {
    private static ServerPlayer player(GameTestHelper test) {
        var p = test.makeMockServerPlayerInLevel(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent();
        p.getInventory().setSelectedSlot(0); p.getEnderChestInventory().clearContent();
        Blockwheel.BUILDERS.configure(p, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withRestock(new RestockSettings(1, 7, false))); return p;
    }
    @GameTest public void placeableCategoriesCanRestockWithNonBlockShulkersDisabled(GameTestHelper test) {
        var p = player(test);
        for (String id : new String[]{"item_frame", "glow_item_frame", "painting", "armor_stand", "oak_boat", "oak_chest_boat",
                "bamboo_raft", "bamboo_chest_raft", "minecart", "chest_minecart", "hopper_minecart", "furnace_minecart",
                "tnt_minecart", "command_block_minecart", "end_crystal", "pig_spawn_egg", "zombie_spawn_egg",
                "water_bucket", "lava_bucket", "cod_bucket", "powder_snow_bucket", "fire_charge", "oak_sign", "white_bed"}) {
            p.getInventory().clearContent();
            var item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
            test.assertTrue(item != Items.AIR, "Unknown placement fixture: " + id);
            int available = Math.min(8, new ItemStack(item).getMaxStackSize()), expected = Math.min(7, available);
            p.getInventory().setItem(9, ShulkerSupplyGameTests.box(false, new ItemStack(item, available)));
            Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(item));
            var left = ShulkerSupplyGameTests.contents(p.getInventory().getItem(9)).get(0);
            test.assertTrue(p.getMainHandItem().is(item) && p.getMainHandItem().getCount() == expected
                    && left.getCount() == available - expected, "Placeable supply category was blocked or lost items: " + id);
        }
        test.succeed();
    }
    @GameTest public void consumablesAndEmptyBucketsRemainBehindTheNonBlockSwitch(GameTestHelper test) {
        var p = player(test);
        for (var item : new net.minecraft.world.item.Item[]{Items.BREAD, Items.SNOWBALL, Items.ENDER_PEARL, Items.FIREWORK_ROCKET,
                Items.WIND_CHARGE, Items.POTION, Items.STICK, Items.BONE_MEAL, Items.BUCKET}) {
            p.getInventory().clearContent(); var original = ShulkerSupplyGameTests.box(false,
                    new ItemStack(item, Math.min(8, new ItemStack(item).getMaxStackSize())));
            p.getInventory().setItem(9, original.copy()); Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(item));
            test.assertTrue(p.getMainHandItem().isEmpty() && ItemStack.matches(original, p.getInventory().getItem(9)),
                    "A non-placeable item bypassed the disabled supply switch: " + BuiltInRegistries.ITEM.getKey(item));
        }
        test.succeed();
    }
    @GameTest public void dataPacksCanOptAdditionalPlacementItemsIntoBuildingSupply(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(9, ShulkerSupplyGameTests.box(false, new ItemStack(Items.DEBUG_STICK)));
        Blockwheel.BUILDERS.afterUse(p, 0, new ItemStack(Items.DEBUG_STICK));
        test.assertTrue(p.getMainHandItem().is(Items.DEBUG_STICK) && p.getMainHandItem().getCount() == 1
                && ShulkerSupplyGameTests.contents(p.getInventory().getItem(9)).get(0).isEmpty(),
                "Test-only placement tag was ignored or exceeded the item stack limit"); test.succeed();
    }
}
