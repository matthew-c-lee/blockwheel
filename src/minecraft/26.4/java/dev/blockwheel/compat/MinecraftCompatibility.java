package dev.blockwheel.compat;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.Set;

/** Native API differences; inventory policy and arithmetic remain shared. */
public final class MinecraftCompatibility {
    private static volatile Set<Block> stripped = Set.of();
    private MinecraftCompatibility() {}
    public static void reload(MinecraftServer server) {
        var result = new HashSet<Block>();
        var visited = Collections.newSetFromMap(new IdentityHashMap<BlockStateProvider, Boolean>());
        var axe = server.reloadableRegistries().lookup().lookupOrThrow(Registries.BLOCK_TRANSFORMER)
                .getOrThrow(BlockTransformers.AXE).value();
        for (var transform : axe.transforms()) {
            if (transform.sound().filter(SoundEvents.AXE_STRIP::equals).isPresent()) collect(transform.blockStateProvider().value(), result, visited);
        }
        stripped = Set.copyOf(result);
    }
    private static void collect(BlockStateProvider provider, Set<Block> result, Set<BlockStateProvider> visited) {
        if (!visited.add(provider)) return;
        if (provider instanceof SimpleStateProvider simple) result.add(simple.state().getBlock());
        else if (provider instanceof CopyPropertiesProvider copy) collect(copy.source().value(), result, visited);
        else if (provider instanceof RuleBasedStateProvider rules) {
            if (rules.fallback() != null) collect(rules.fallback().value(), result, visited);
            for (var rule : rules.rules()) collect(rule.then().value(), result, visited);
        }
    }
    public static Collection<Block> strippedBlocks() { return stripped; }
    public static long containerSize(ItemContainerContents contents) { return contents.size(); }
    public static BundleContents.Mutable mutableBundle(BundleContents contents) { return contents.asMutable(); }
    public static void drop(ServerPlayer player, ItemStack stack) { player.drop(stack, true, Prediction.SERVER_ONLY); }
}
