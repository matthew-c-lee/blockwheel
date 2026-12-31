package dev.blockwheel.server;

import dev.blockwheel.Blockwheel;
import dev.blockwheel.network.BuilderPayloads.BulkQuickStack;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;

/** A bulk request reuses Ender Pocket's live-panel check and native loose-stack action. */
public final class EnderPocketQuickStack {
    private record NativeAction(Method handle, int action) {}

    private static final ScopedValue<ServerPlayer> BULK_PLAYER = ScopedValue.newInstance();
    private static NativeAction nativeAction;

    private EnderPocketQuickStack() {}

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(BulkQuickStack.TYPE, BulkQuickStack.CODEC);
        if (!FabricLoader.getInstance().isModLoaded("enderpocket")) return;

        try {
            var actions = Class.forName("dev.astro.enderpocket.EnderPocketActions", false, EnderPocketQuickStack.class.getClassLoader());
            var payload = Class.forName("dev.astro.enderpocket.PanelActionPayload");
            var handle = actions.getMethod("handle", ServerPlayer.class, int.class);
            int quickStack = payload.getField("QUICK_STACK").getInt(null);
            nativeAction = new NativeAction(handle, quickStack);
            ServerPlayNetworking.registerGlobalReceiver(BulkQuickStack.TYPE,
                    (request, context) -> handleBulk(context.player(), request.containerId()));
        } catch (ReflectiveOperationException | LinkageError error) {
            Blockwheel.LOGGER.warn("Ender Pocket bulk Quick-stack is unavailable", error);
        }
    }

    public static boolean includesHands(ServerPlayer player) {
        return BULK_PLAYER.isBound() && BULK_PLAYER.get() == player;
    }

    public static void handleBulk(ServerPlayer player, int menuId) {
        Blockwheel.LOGGER.info("quick-stack diagnostic bulk request: menu={} cursorEmpty={}", menuId, player.containerMenu.getCarried().isEmpty());
        var menu = player.containerMenu;
        if (nativeAction == null || menu != player.inventoryMenu || menu.containerId != menuId || !menu.getCarried().isEmpty()
                || !player.isAlive() || player.isSpectator()) return;
        ScopedValue.where(BULK_PLAYER, player).run(() -> {
            try {
                nativeAction.handle().invoke(null, player, nativeAction.action());
            } catch (ReflectiveOperationException error) {
                Blockwheel.LOGGER.error("Ender Pocket could not process bulk Quick-stack", error);
            }
        });
    }
}
