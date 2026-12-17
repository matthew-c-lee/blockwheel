package dev.blockwheel.server;

import dev.blockwheel.compat.MinecraftCompatibility;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import org.apache.commons.lang3.math.Fraction;

import java.util.ArrayList;

/** Exact, non-recursive carried-bundle access scoped to schematic hand acquisition. */
public final class BundleSupply {
    private BundleSupply() {}

    public static boolean supported(ItemStack stack) {
        if (stack.getCount() != 1 || !(stack.getItem() instanceof BundleItem) || stack.has(DataComponents.LOCK)
                || stack.has(DataComponents.CONTAINER_LOOT)) return false;
        var weight = stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).weight().result();
        return weight.isPresent() && weight.get().compareTo(Fraction.ZERO) >= 0 && weight.get().compareTo(Fraction.ONE) <= 0;
    }

    /** Detect even unusable bundles so their presence cannot suppress ordinary supply. */
    public static boolean containsExact(Inventory inventory, ItemStack target) {
        if (target.isEmpty()) return false;
        for (int slot = 0; slot < 36; slot++) {
            var stack = inventory.getItem(slot);
            if (stack.getItem() instanceof BundleItem && stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY)
                    .items().stream().anyMatch(item -> ItemStack.isSameItemSameComponents(item.create(), target))) return true;
        }
        return false;
    }

    /** Update only transaction shadows; preserve entry order, outer components and unrelated selection. */
    public static int withdrawExact(InventoryTransaction transaction, ItemStack target, int maximum) {
        int remaining = maximum;
        for (int slot = 0; slot < 36 && remaining > 0; slot++) {
            var outer = transaction.get(slot);
            if (!supported(outer)) continue;
            var contents = outer.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
            var items = new ArrayList<ItemStackTemplate>(); int taken = 0, selected = -1;
            for (int index = 0; index < contents.size(); index++) {
                var item = contents.items().get(index);
                int take = ItemStack.isSameItemSameComponents(item.create(), target) ? Math.min(remaining - taken, item.count()) : 0;
                taken += take;
                if (item.count() > take) {
                    if (contents.getSelectedItemIndex() == index) selected = items.size();
                    items.add(item.withCount(item.count() - take));
                }
            }
            if (taken == 0) continue;
            var updated = new BundleContents(items);
            if (selected >= 0) {
                var mutable = MinecraftCompatibility.mutableBundle(updated); mutable.toggleSelectedItem(selected); updated = mutable.toImmutable();
            }
            var replacement = outer.copy(); replacement.set(DataComponents.BUNDLE_CONTENTS, updated);
            transaction.set(slot, replacement); remaining -= taken;
        }
        return maximum - remaining;
    }
}
