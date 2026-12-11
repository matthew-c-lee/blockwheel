package dev.blockwheel.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.blockwheel.Blockwheel;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.data.BucketRestock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Milking and fish capture finish through entity interaction rather than item/block use. */
@Mixin(Player.class)
public abstract class BucketInteractionRestockMixin {
    @WrapMethod(method = "interactOn")
    private InteractionResult restockAfterBucketInteraction(Entity entity, InteractionHand hand, Vec3 hit, Operation<InteractionResult> original) {
        if (!((Object) this instanceof ServerPlayer player) || !Blockwheel.BUILDERS.active(player, Feature.RESTOCK)
                || !BucketRestock.isBucket(player.getItemInHand(hand))) return original.call(entity, hand, hit);
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
        var before = player.getItemInHand(hand).copy();
        var result = original.call(entity, hand, hit);
        if (result.consumesAction()) Blockwheel.BUILDERS.afterUse(player, slot, before);
        return result;
    }
}
