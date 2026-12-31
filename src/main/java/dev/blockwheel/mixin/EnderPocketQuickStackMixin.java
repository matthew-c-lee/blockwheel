package dev.blockwheel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.blockwheel.Blockwheel;
import dev.blockwheel.server.EnderPocketQuickStack;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Extend the optional Ender Pocket action after it has accepted a live panel. */
@Pseudo
@Mixin(targets = "dev.astro.enderpocket.EnderPocketActions", remap = false)
abstract class EnderPocketQuickStackMixin {
    @ModifyExpressionValue(method = "quickStack", at = @At(value = "INVOKE",
            target = "Ldev/astro/enderpocket/EnderPocketRules;requireEnderChestItem(Lnet/minecraft/world/entity/player/Player;)Z"),
            require = 0, remap = false)
    private static boolean blockwheel$fillNamedShulkers(boolean keepEnderChests, ServerPlayer player) {
        Blockwheel.BUILDERS.quickStackTemplates(player, keepEnderChests, EnderPocketQuickStack.includesHands(player));
        return keepEnderChests;
    }
}
