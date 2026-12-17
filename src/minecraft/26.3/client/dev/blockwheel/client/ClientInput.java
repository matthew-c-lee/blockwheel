package dev.blockwheel.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLMouse;
import java.nio.FloatBuffer;

/** Native keyboard and cursor operations for this Minecraft target. */
public final class ClientInput {
    public static final int PRESS = InputConstants.PRESS, RELEASE = InputConstants.RELEASE;
    private ClientInput() {}
    public static InputConstants.Type keyboardType() { return InputConstants.Type.KEYBOARD; }
    public static boolean keyDown(Window window, int key) { return InputConstants.isKeyDown(key); }
    public static boolean mouseDown(Window window, int button) {
        return (SDLMouse.SDL_GetMouseState((FloatBuffer) null, (FloatBuffer) null) & (1 << (button - 1))) != 0;
    }
    public static int cursorState(Window window) { return SDLMouse.SDL_GetWindowRelativeMouseMode(window.handle()) ? 1 : 0; }
    public static boolean isCursorVisible(Window window) { return cursorState(window) == 0; }
    public static boolean isCursorCaptured(Window window) { return cursorState(window) == 1; }
    public static void showCursor(Window window) { InputConstants.releaseMouse(window, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0); }
    public static void restoreCursor(Window window, int state) {
        if (state == 1) InputConstants.grabMouse(window, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0);
        else showCursor(window);
    }
}
