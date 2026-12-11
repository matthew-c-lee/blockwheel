package dev.blockwheel.client.compat;

import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.Blockwheel;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.data.BucketRestock;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Supported items in either hand are owned by the server restocker. */
public final class TweakerooCompatibility {
    private TweakerooCompatibility() {}
    public static boolean ownsRestock(Player player, InteractionHand hand, ItemStack reference) {
        if ((hand != InteractionHand.MAIN_HAND && hand != InteractionHand.OFF_HAND) || reference.isEmpty()
                || player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty()) return false;
        boolean bucket = BucketRestock.isBucket(reference) || BucketRestock.isBucket(player.getItemInHand(hand));
        // Tweakeroo's consumption mixin also calls its client restocker for integrated-server players.
        if (player instanceof ServerPlayer server) return bucket && Blockwheel.BUILDERS.active(server, Feature.RESTOCK);
        return player == Minecraft.getInstance().player && BuilderClient.settings().active(Feature.RESTOCK)
                && (BuilderClient.material(reference) != null || bucket
                    || BuilderClient.settings().shulkerSupply() && !reference.isDamageableItem());
    }
}
