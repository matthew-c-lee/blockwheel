package dev.blockwheel;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import com.mojang.blaze3d.platform.SDLEventHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLVideo;

/** Reproduce SDL pre-input, then let Fabric dispatch the MouseHandler event its SDL guard suppresses. */
public final class NativeTestInput {
    private static int injectedButton = -1;
    private static boolean injectedDown;
    private NativeTestInput() {}
    public static net.minecraft.world.inventory.Slot containerSlot(net.minecraft.world.Container container, int slot, int x, int y) {
        return new net.minecraft.world.inventory.Slot(container, slot, x, y, net.minecraft.world.inventory.Slot.Section.CONTAINER);
    }
    public static void pressMouse(ClientGameTestContext context, int button) {
        try {
            mouse(context, button, true); context.getInput().holdMouse(button); context.waitTick();
            mouse(context, button, false); context.getInput().releaseMouse(button); context.waitTick();
        } finally { injectedButton = -1; injectedDown = false; }
    }
    public static boolean hasInjectedButton(int button) { return button == injectedButton; }
    public static boolean injectedButtonDown() { return injectedDown; }
    private static void mouse(ClientGameTestContext context, int button, boolean down) {
        context.runOnClient(client -> {
            injectedButton = button; injectedDown = down;
            try (var event = SDL_Event.calloc()) {
                event.button().type(down ? SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN : SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP)
                        .windowID(SDLVideo.SDL_GetWindowID(client.getWindow().handle()))
                        .button((byte) button).down(down).clicks((byte) 1)
                        .x((float) client.mouseHandler.getScaledXPos(client.getWindow()) * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth()).y((float) client.mouseHandler.getScaledYPos(client.getWindow()) * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight());
                var field = Minecraft.class.getDeclaredField("sdlEventHandler"); field.setAccessible(true);
                var callback = SDLEventHandler.class.getDeclaredMethod("handleMouseButtonEvent", SDL_Event.class); callback.setAccessible(true);
                callback.invoke(field.get(client), event);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError("Native SDL mouse callback unavailable", error);
            }
        });
    }
}
