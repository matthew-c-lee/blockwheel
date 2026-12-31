package dev.blockwheel.client.compat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockwheel.Blockwheel;
import dev.blockwheel.client.ClientGui;
import dev.blockwheel.client.mixin.ContainerScreenAccessor;
import dev.blockwheel.core.PressHoldAction;
import dev.blockwheel.network.BuilderPayloads.BulkQuickStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

/** Bind the shared tap/hold gesture to Ender Pocket's actual Quick-stack hitbox. */
public final class EnderPocketQuickStackClient {
    private record Panel(Method interactive, Method localX, Method localY, Method buttonAt, Method click, int quickStack) {}
    private record Hit(double x, double y) {}

    private static Panel panel = findPanel();

    private final InventoryScreen screen;
    private final BooleanSupplier currentGeneration;
    private final PressHoldAction gesture = new PressHoldAction();
    private boolean ownsPress;

    private EnderPocketQuickStackClient(InventoryScreen screen, BooleanSupplier currentGeneration) {
        this.screen = screen;
        this.currentGeneration = currentGeneration;
    }

    public static void install(InventoryScreen screen, BooleanSupplier currentGeneration) {
        if (panel == null) return;
        var binding = new EnderPocketQuickStackClient(screen, currentGeneration);
        ScreenMouseEvents.allowMouseClick(screen).register((current, event) -> binding.allowPress(event));
        ScreenMouseEvents.allowMouseRelease(screen).register((current, event) -> binding.allowRelease(event));
        ScreenMouseEvents.allowMouseDrag(screen).register((current, event, dx, dy) -> binding.allowDrag(event));
        ScreenEvents.afterTick(screen).register(current -> binding.tick());
        ScreenEvents.remove(screen).register(current -> binding.gesture.cancel());
    }

    private boolean allowPress(MouseButtonEvent event) {
        Hit tested = hit(event.x(), event.y());
        var client = Minecraft.getInstance();
        Blockwheel.LOGGER.info("quick-stack diagnostic press: button={} x={} y={} active={} current={} canSend={} hit={}",
                event.button(), event.x(), event.y(), client.isWindowActive(), currentGeneration.getAsBoolean(),
                ClientPlayNetworking.canSend(BulkQuickStack.TYPE), tested);
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || tested == null) return true;
        ownsPress = true;
        gesture.begin(Util.getMillis());
        return false;
    }

    private boolean allowRelease(MouseButtonEvent event) {
        Blockwheel.LOGGER.info("quick-stack diagnostic release: ownsPress={} pending={} progress={} x={} y={}",
                ownsPress, gesture.pending(), gesture.progress(Util.getMillis()), event.x(), event.y());
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !ownsPress || !currentGeneration.getAsBoolean()) return true;
        ownsPress = false;
        update(hit(event.x(), event.y()), false);
        return false;
    }

    private boolean allowDrag(MouseButtonEvent event) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !ownsPress || !currentGeneration.getAsBoolean()) return true;
        if (gesture.pending() && hit(event.x(), event.y()) == null) gesture.cancel();
        return false;
    }

    private void tick() {
        if (!gesture.pending()) return;
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        update(hit(client.mouseHandler.getScaledXPos(window), client.mouseHandler.getScaledYPos(window)), true);
    }

    private Hit hit(double x, double y) {
        var client = Minecraft.getInstance();
        if (panel == null || !currentGeneration.getAsBoolean() || client.gui.screen() != screen || !client.isWindowActive()
                || client.player == null || client.player.containerMenu != screen.getMenu()
                || !ClientPlayNetworking.canSend(BulkQuickStack.TYPE)) return null;

        try {
            if (!(boolean) panel.interactive().invoke(null)) return null;
            var position = (ContainerScreenAccessor) screen;
            double localX = (double) panel.localX().invoke(null, x, position.blockwheel$getLeft());
            double localY = (double) panel.localY().invoke(null, y, position.blockwheel$getTop());
            return (int) panel.buttonAt().invoke(null, localX, localY) == panel.quickStack() ? new Hit(localX, localY) : null;
        } catch (ReflectiveOperationException error) {
            Blockwheel.LOGGER.warn("Ender Pocket Quick-stack hit testing is unavailable", error);
            panel = null;
            return null;
        }
    }

    private void update(Hit hit, boolean down) {
        Blockwheel.LOGGER.info("quick-stack diagnostic update: pending={} progress={} down={} hit={} active={}",
                gesture.pending(), gesture.progress(Util.getMillis()), down, hit, Minecraft.getInstance().isWindowActive());
        if (hit == null) { gesture.cancel(); return; }

        switch (gesture.update(Util.getMillis(), down)) {
            case MAIN_INVENTORY -> {
                try {
                    panel.click().invoke(null, hit.x(), hit.y());
                } catch (ReflectiveOperationException error) {
                    Blockwheel.LOGGER.warn("Ender Pocket could not handle Quick-stack", error);
                    panel = null;
                }
            }
            case INCLUDING_HOTBAR -> {
                if (!screen.getMenu().getCarried().isEmpty()) return;
                ClientPlayNetworking.send(new BulkQuickStack(screen.getMenu().containerId));
                Minecraft.getInstance().getSoundManager().play(ClientGui.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1f, .25f));
            }
            case NONE -> { }
        }
    }

    private static Panel findPanel() {
        if (!FabricLoader.getInstance().isModLoaded("enderpocket")) return null;
        try {
            var loader = EnderPocketQuickStackClient.class.getClassLoader();
            var client = Class.forName("dev.astro.enderpocket.client.EnderPanelClient", false, loader);
            var painter = Class.forName("dev.astro.enderpocket.client.EnderPanelPainter", false, loader);
            var payload = Class.forName("dev.astro.enderpocket.PanelActionPayload");
            return new Panel(client.getMethod("slotsInteractive"), client.getMethod("localX", double.class, int.class),
                    client.getMethod("localY", double.class, int.class), painter.getMethod("buttonAt", double.class, double.class),
                    painter.getMethod("click", double.class, double.class), payload.getField("QUICK_STACK").getInt(null));
        } catch (ReflectiveOperationException | LinkageError error) {
            Blockwheel.LOGGER.warn("Ender Pocket Quick-stack gestures are unavailable", error);
            return null;
        }
    }
}
