package dev.blockwheel.data;

import dev.blockwheel.Blockwheel;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;

/** Building supply includes items that place world objects, beyond Minecraft's BlockItem hierarchy. */
public final class PlaceableItems {
    public static final TagKey<Item> PLACEABLE = TagKey.create(Registries.ITEM, Blockwheel.id("placeable_items"));
    public static final TagKey<Item> BUILDING_SUPPLIES = TagKey.create(Registries.ITEM, Blockwheel.id("building_supplies"));
    private PlaceableItems() {}

    public static boolean isBuildingSupply(ItemStack stack) {
        return isPlaceable(stack) || BucketRestock.isBucket(stack) || (!stack.isEmpty() && stack.is(BUILDING_SUPPLIES));
    }

    public static boolean isPlaceable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = stack.getItem();
        return stack.is(PLACEABLE) || item instanceof BlockItem || item instanceof HangingEntityItem
                || item instanceof ArmorStandItem || item instanceof BoatItem || item instanceof MinecartItem
                || item instanceof EndCrystalItem || item instanceof SpawnEggItem || item instanceof FireChargeItem
                || item instanceof BucketItem && !stack.is(Items.BUCKET);
    }
}
