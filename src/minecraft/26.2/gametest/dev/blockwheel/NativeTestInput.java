package dev.blockwheel;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Send one click through the target's native optional-mod input boundary. */
public final class NativeTestInput {
    private NativeTestInput() {}
    public static net.minecraft.world.inventory.Slot containerSlot(net.minecraft.world.Container container, int slot, int x, int y) {
        return new net.minecraft.world.inventory.Slot(container, slot, x, y);
    }
    public static void pressMouse(ClientGameTestContext context, int button) { context.getInput().pressMouse(button); }
    public static boolean hasInjectedButton(int button) { return false; }
    public static boolean injectedButtonDown() { return false; }
}
