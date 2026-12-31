package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.mixin.ContainerScreenAccessor;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.network.BuilderPayloads.BulkQuickStack;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Vector2f;

/** Exercises the real side-panel click and both server-side Quick-stack destinations. */
public final class EnderPocketClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        if (!FabricLoader.getInstance().isModLoaded("enderpocket")) return;
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer();
            var connection = world.getConnection();
            connection.waitForChunksRender();
            context.waitFor(client -> ClientPlayNetworking.canSend(BulkQuickStack.TYPE));
            context.runOnClient(client -> BuilderClient.request(BuilderSettings.defaults().withFeature(Feature.ENDER_ACCESS, true)));
            context.waitFor(client -> BuilderClient.settings().feature(Feature.ENDER_ACCESS) && BuilderClient.enderAllowed());
            var chest = server.computeOnServer(value -> {
                var player = connection.getServerPlayer();
                player.getInventory().clearContent();
                player.getEnderChestInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 5));
                player.getInventory().setItem(8, new ItemStack(Items.COBBLESTONE, 2));
                player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 3));
                player.getInventory().setItem(10, new ItemStack(Items.REDSTONE, 4));
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 7));
                player.getEnderChestInventory().setItem(1, new ItemStack(Items.REDSTONE, 1));
                player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
                var position = player.blockPosition().offset(2, 0, 0);
                player.level().setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
                player.level().setBlockAndUpdate(position.above(), Blocks.AIR.defaultBlockState());
                player.level().setBlockAndUpdate(position, Blocks.ENDER_CHEST.defaultBlockState());
                BuilderController.sync(player);
                return position;
            });
            context.waitFor(client -> client.level.getBlockState(chest).is(Blocks.ENDER_CHEST));
            context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false)));
            context.waitForScreen(ContainerScreen.class);
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
            context.getInput().pressKey(InputConstants.KEY_E);
            context.waitForScreen(InventoryScreen.class);
            context.waitTicks(3);
            click(context, context.computeOnClient(client -> {
                var button = client.gui.screen().children().stream().filter(child -> child.getClass().getSimpleName().equals("EnderTabButton"))
                        .map(AbstractWidget.class::cast).findFirst().orElseThrow();
                return new Vector2f(button.getX() + button.getWidth() / 2f, button.getY() + button.getHeight() / 2f);
            }));
            context.waitFor(client -> client.player.inventoryMenu.slots.stream()
                    .anyMatch(slot -> slot.container == client.player.getEnderChestInventory() && slot.isActive()));
            context.waitTicks(20);
            click(context, context.computeOnClient(client -> quickStackPoint((ContainerScreenAccessor) client.gui.screen())));
            context.waitFor(client -> client.player.getInventory().getItem(10).isEmpty());
            if (!server.computeOnServer(value -> {
                var player = connection.getServerPlayer();
                var ender = player.getEnderChestInventory();
                return player.getInventory().getItem(9).isEmpty()
                        && player.getMainHandItem().getCount() == 5 && player.getInventory().getItem(8).getCount() == 2
                        && player.getOffhandItem().getCount() == 7
                        && ShulkerSupplyGameTests.contents(ender.getItem(0)).get(0).getCount() == 4 && ender.getItem(1).getCount() == 5;
            })) throw new AssertionError("Native Quick-stack did not fill the named shulker and the loose stack from main inventory only");

            server.runOnServer(value -> {
                var player = connection.getServerPlayer();
                player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 3));
                player.getInventory().setItem(10, new ItemStack(Items.REDSTONE, 2));
                BuilderController.sync(player);
            });
            connection.waitForClientboundPackets();
            point(context, context.computeOnClient(client -> quickStackPoint((ContainerScreenAccessor) client.gui.screen())));
            context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitFor(client -> client.player.getMainHandItem().isEmpty() && client.player.getOffhandItem().isEmpty());
            if (!server.computeOnServer(value -> {
                var player = connection.getServerPlayer();
                var ender = player.getEnderChestInventory();
                return player.getInventory().getItem(8).isEmpty() && player.getInventory().getItem(9).isEmpty()
                        && player.getInventory().getItem(10).isEmpty() && ender.getItem(1).getCount() == 7
                        && ShulkerSupplyGameTests.contents(ender.getItem(0)).get(0).getCount() == 21;
            })) throw new AssertionError("Holding the real Quick-stack button did not deposit both hands, the hotbar and main storage exactly once");

            server.runOnServer(value -> {
                var player = connection.getServerPlayer();
                player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 2));
                BuilderController.sync(player);
            });
            connection.waitForClientboundPackets();
            context.waitTicks(15);
            context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTicks(2);
            connection.waitForServerboundPackets();
            if (!server.computeOnServer(value -> connection.getServerPlayer().getInventory().getItem(9).getCount() == 2)) {
                throw new AssertionError("Quick-stack dispatched a second action while held or on release");
            }

            context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTick();
            point(context, new Vector2f(1, 1));
            context.waitTicks(15);
            context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitTicks(2);
            connection.waitForServerboundPackets();
            if (!server.computeOnServer(value -> connection.getServerPlayer().getInventory().getItem(9).getCount() == 2)) {
                throw new AssertionError("Moving off Quick-stack did not cancel the unfinished hold");
            }
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            Blockwheel.LOGGER.info("Explorer's Ender Chest Quick-stack client test passed: tap, hotbar/offhand hold, no repeat and pointer cancellation");
        }
    }

    private static Vector2f quickStackPoint(ContainerScreenAccessor screen) {
        try {
            // Use the optional mod's own button bounds and render transforms, with no compile-time dependency.
            var layout = Class.forName("dev.astro.enderpocket.EnderPocketLayout");
            var panel = Class.forName("dev.astro.enderpocket.client.EnderPanelClient");
            var painter = Class.forName("dev.astro.enderpocket.client.EnderPanelPainter");
            var pose = new Matrix3x2fStack(3);
            int left = screen.blockwheel$getLeft();
            int top = screen.blockwheel$getTop();
            panel.getMethod("pushPanelAbs", Matrix3x2fStack.class, int.class, int.class).invoke(null, pose, left, top);
            float center = painter.getField("BUTTON_SIZE").getInt(null) / 2f;
            var point = pose.transformPosition(new Vector2f(left + layout.getField("PANEL_REL_X").getInt(null) + painter.getField("QUICK_STACK_X").getInt(null) + center,
                    top + layout.getField("PANEL_REL_Y").getInt(null) + painter.getField("BUTTON_Y").getInt(null) + center));
            // Map the resulting point without touching the renderer's shared push depth.
            float x = (float) panel.getMethod("mapX", float.class).invoke(null, point.x);
            float y = (float) panel.getMethod("mapY", float.class).invoke(null, point.y);
            return new Vector2f(x, y);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Could not locate the Ender Pocket Quick-stack button", error);
        }
    }

    private static void click(ClientGameTestContext context, Vector2f point) {
        point(context, point);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static void point(ClientGameTestContext context, Vector2f point) {
        var raw = context.computeOnClient(client -> {
            var window = client.getWindow();
            return new Vector2f(point.x * window.getScreenWidth() / window.getGuiScaledWidth(),
                    point.y * window.getScreenHeight() / window.getGuiScaledHeight());
        });
        context.getInput().setCursorPos(raw.x, raw.y);
    }
}
