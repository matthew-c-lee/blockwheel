package dev.blockwheel.gametest.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLMouse;
import org.spongepowered.asm.mixin.Mixin;

/** Restore native cursor capture, suppressed by Fabric's test driver. */
@Mixin(InputConstants.class)
public abstract class CursorCaptureTestMixin {
    @WrapMethod(method = "grabMouse")
    private static void grabForTest(Window window, double x, double y, Operation<Void> original) { cursor(window, x, y, true); }
    @WrapMethod(method = "releaseMouse")
    private static void releaseForTest(Window window, double x, double y, Operation<Void> original) { cursor(window, x, y, false); }
    private static void cursor(Window window, double x, double y, boolean relative) {
        SDLMouse.SDL_WarpMouseInWindow(window.handle(), (float) x, (float) y);
        SDLMouse.SDL_SetWindowRelativeMouseMode(window.handle(), relative);
    }
}
