package dev.blockwheel.compat;

import dev.blockwheel.mixin.AxeItemAccessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import java.util.Collection;

/** Native API differences; inventory policy and arithmetic remain shared. */
public final class MinecraftCompatibility {
    private MinecraftCompatibility() {}
    public static void reload(MinecraftServer server) {}
    public static Collection<Block> strippedBlocks() { return AxeItemAccessor.blockwheel$strippables().values(); }
    public static long containerSize(ItemContainerContents contents) { return contents.allItemsCopyStream().limit(28).count(); }
    public static BundleContents.Mutable mutableBundle(BundleContents contents) { return new BundleContents.Mutable(contents); }
    public static void drop(ServerPlayer player, ItemStack stack) { player.drop(stack, false, true); }
}
