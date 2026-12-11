package dev.blockwheel.data;

import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SolidBucketItem;

/** Bucket use replaces the held item rather than leaving an empty hand. */
public final class BucketRestock {
    private BucketRestock() {}

    public static boolean isBucket(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof BucketItem || stack.getItem() instanceof SolidBucketItem || stack.is(Items.MILK_BUCKET));
    }

    public static boolean isReplacement(ItemStack previous, ItemStack current) {
        return previous.getCount() == 1 && current.getCount() == 1 && previous.getItem() != current.getItem()
                && isBucket(previous) && isBucket(current);
    }
}
