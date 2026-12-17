package dev.blockwheel.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;

/** Native keyboard and cursor operations for this Minecraft target. */
public final class ClientInput {
    public static final int PRESS = 1, RELEASE = 0;
    private ClientInput() {}
    public static InputConstants.Type keyboardType() { return InputConstants.Type.KEYSYM; }
    public static boolean keyDown(Window window, int key) { return InputConstants.isKeyDown(window, key); }
    public static boolean mouseDown(Window window, int button) { return GLFW.glfwGetMouseButton(window.handle(), button) == GLFW.GLFW_PRESS; }
    public static int cursorState(Window window) { return GLFW.glfwGetInputMode(window.handle(), GLFW.GLFW_CURSOR); }
    public static boolean isCursorVisible(Window window) { return cursorState(window) == GLFW.GLFW_CURSOR_NORMAL; }
    public static boolean isCursorCaptured(Window window) { return cursorState(window) == GLFW.GLFW_CURSOR_DISABLED; }
    public static void showCursor(Window window) { cursor(window, GLFW.GLFW_CURSOR_NORMAL); }
    public static void restoreCursor(Window window, int state) { cursor(window, state); }
    private static void cursor(Window window, int state) {
        InputConstants.grabOrReleaseMouse(window, state, window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0);
    }
}
