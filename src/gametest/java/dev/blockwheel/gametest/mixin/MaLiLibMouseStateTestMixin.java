package dev.blockwheel.gametest.mixin;

import dev.blockwheel.NativeTestInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SDL callback injection does not change hardware polling state; expose only the fixture's current click. */
@Pseudo
@Mixin(targets = "fi.dy.masa.malilib.util.input.InputUtils", remap = false)
public abstract class MaLiLibMouseStateTestMixin {
    @Inject(method = "isMouseHeld", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void fixtureMouseState(int button, CallbackInfoReturnable<Boolean> result) {
        if (NativeTestInput.hasInjectedButton(button)) result.setReturnValue(NativeTestInput.injectedButtonDown());
    }
}
