package dev.blockwheel.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.blockwheel.network.BuilderPayloads.BulkQuickStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.astro.enderpocket.client.EnderPanelPainter", remap = false)
abstract class EnderPocketQuickStackTooltipMixin {
    @ModifyExpressionValue(method = "drawWindow", at = @At(value = "FIELD",
            target = "Ldev/astro/enderpocket/client/EnderPanelPainter;QUICK_STACK_TOOLTIP:Lnet/minecraft/network/chat/Component;"),
            require = 0, remap = false)
    private static Component blockwheel$describeQuickStackHold(Component original) {
        if (Minecraft.getInstance().gui.screen() instanceof InventoryScreen && ClientPlayNetworking.canSend(BulkQuickStack.TYPE)) {
            return original.copy().append("\n").append(Component.translatable("ui.blockwheel.quick_stack_hold_hint"));
        }
        return original;
    }
}
