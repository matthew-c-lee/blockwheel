package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;

import dev.blockwheel.client.BlockwheelClient;
import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.RadialScreen;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RadialLayout;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Native wheel hand dispatch/cancellation and honeycomb use through real right-click input. */
public final class OffhandWheelClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
            var radialOnly = BuilderSettings.defaults().withEnabled(false).withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false);
            settings(context, radialOnly);
            seed(context, server, connection, p -> p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 17)));
            open(context); point(context, 4, 1);
            context.takeScreenshot("blockwheel-offhand-stone-brick-stairs"); release(context);
            context.waitFor(client -> client.player.getOffhandItem().is(Items.STONE_BRICK_STAIRS) && client.player.getOffhandItem().getCount() == 17);
            check(server.computeOnServer(value -> ItemStack.matches(tool(), connection.getServerPlayer().getMainHandItem())), "Offhand wheel replaced or changed the main tool");

            seed(context, server, connection, p -> {
                p.getInventory().setItem(0, ItemStack.EMPTY);
                p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_SLAB, 3));
            });
            open(context); point(context, 4, 0); release(context);
            context.waitFor(client -> client.player.getOffhandItem().is(Items.STONE_BRICKS) && client.player.getOffhandItem().getCount() == 1);
            check(server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().isEmpty()
                    && connection.getServerPlayer().getInventory().getItem(9).is(Items.STONE_BRICK_SLAB)), "Empty-main offhand conversion lost its physical remainder");

            seed(context, server, connection, p -> {
                p.getInventory().setItem(0, new ItemStack(Items.STONE_BRICKS, 5));
                p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 17));
            });
            open(context); point(context, 4, 1); release(context);
            context.waitFor(client -> client.player.getMainHandItem().is(Items.STONE_BRICK_STAIRS));
            check(server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().getCount() == 5
                    && connection.getServerPlayer().getOffhandItem().is(Items.STONE_BRICKS)
                    && connection.getServerPlayer().getOffhandItem().getCount() == 17), "Native wheel did not prefer the main-hand block");

            for (int mutation = 0; mutation < 3; mutation++) {
                int change = mutation;
                seed(context, server, connection, p -> p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICKS, 17)));
                open(context); point(context, 4, 1);
                server.runOnServer(value -> {
                    var p = connection.getServerPlayer();
                    if (change == 0) p.getMainHandItem().set(DataComponents.DAMAGE, 18);
                    if (change == 1) p.getOffhandItem().setCount(16);
                    if (change == 2) { p.getInventory().setSelectedSlot(1); p.connection.send(new ClientboundSetHeldSlotPacket(1)); }
                    BuilderController.sync(p);
                });
                connection.waitForClientboundPackets(); context.waitFor(client -> client.gui.screen() == null); release(context); context.waitTicks(2);
                check(server.computeOnServer(value -> connection.getServerPlayer().getInventory().countItem(Items.STONE_BRICK_STAIRS) == 0), "A changed offhand wheel converted on release");
            }

            settings(context, radialOnly.withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true).withFeature(Feature.WOOD_TRAPDOORS, true));
            seed(context, server, connection, p -> {
                p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_SLAB));
                p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.DARK_OAK_SLAB, 6)));
            });
            open(context); point(context, 8, 3);
            check(context.computeOnClient(client -> client.gui.screen().getNarrationMessage().getString().equals("Trapdoor. 0 -> 0")), "Offhand supply fixture did not start at a zero local batch");
            release(context); context.waitFor(client -> client.player.getOffhandItem().is(Items.DARK_OAK_TRAPDOOR));
            check(server.computeOnServer(value -> ItemStack.matches(tool(), connection.getServerPlayer().getMainHandItem())
                    && connection.getServerPlayer().getOffhandItem().getCount() == 1
                    && ShulkerSupplyGameTests.contents(connection.getServerPlayer().getEnderChestInventory().getItem(0)).get(0).getCount() == 1), "Native offhand supply lost its tool or named reserve");

            settings(context, radialOnly.withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true).withRestock(new RestockSettings(1, 7, false)));
            for (boolean offhand : new boolean[]{false, true}) {
                seed(context, server, connection, p -> {
                    p.getInventory().setItem(offhand ? Inventory.SLOT_OFFHAND : 0, new ItemStack(Items.HONEYCOMB));
                    var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.HONEYCOMB, 8));
                    if (offhand) p.getEnderChestInventory().setItem(0, box); else p.getInventory().setItem(9, box);
                });
                var copper = server.computeOnServer(value -> {
                    var pos = connection.getServerPlayer().blockPosition().offset(offhand ? -2 : 2, 1, 3);
                    value.overworld().setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState()); return pos;
                });
                context.waitFor(client -> client.level.getBlockState(copper).is(Blocks.COPPER_BLOCK.weathering().unaffected()));
                var angles = context.computeOnClient(client -> {
                    var delta = Vec3.atCenterOf(copper).add(0, 0, -.5).subtract(client.player.getEyePosition());
                    return new float[]{(float) Math.toDegrees(Math.atan2(-delta.x, delta.z)),
                            (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))};
                });
                context.getInput().lookAt(angles[0], angles[1]); context.waitTicks(2); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitFor(client -> client.level.getBlockState(copper).is(Blocks.COPPER_BLOCK.waxed().unaffected())
                        && (offhand ? client.player.getOffhandItem() : client.player.getMainHandItem()).is(Items.HONEYCOMB)
                        && (offhand ? client.player.getOffhandItem() : client.player.getMainHandItem()).getCount() == 7);
                check(server.computeOnServer(value -> {
                    var p = connection.getServerPlayer(); var box = offhand ? p.getEnderChestInventory().getItem(0) : p.getInventory().getItem(9);
                    return ShulkerSupplyGameTests.contents(box).get(0).getCount() == 1 && (!offhand || ItemStack.matches(tool(), p.getMainHandItem()));
                }), "Native honeycomb refill ignored its source policy, reserve or held tool");
            }
        } finally { context.getInput().releaseKey(BlockwheelClient.OPEN); }
        Blockwheel.LOGGER.info("Offhand wheel client tests passed: native R fallback/priority, leftovers, stale-hand/slot cancellation, zero-batch supply and main/offhand honeycomb waxing with non-block supply off");
    }
    private static ItemStack tool() {
        var stack = new ItemStack(Items.DIAMOND_PICKAXE); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this tool"));
        stack.set(DataComponents.DAMAGE, 17); return stack;
    }
    private static void settings(ClientGameTestContext context, BuilderSettings settings) {
        context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
    }
    private static void seed(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, Consumer<ServerPlayer> setup) {
        server.runOnServer(value -> {
            var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.getEnderChestInventory().clearContent();
            p.getInventory().setSelectedSlot(0); p.getInventory().setItem(0, tool()); setup.accept(p);
            p.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(p);
        });
        connection.waitForClientboundPackets(); context.waitTicks(2);
    }
    private static void open(ClientGameTestContext context) { context.getInput().holdKey(BlockwheelClient.OPEN); context.waitForScreen(RadialScreen.class); }
    private static void release(ClientGameTestContext context) { context.getInput().releaseKey(BlockwheelClient.OPEN); context.waitFor(client -> client.gui.screen() == null); }
    private static void point(ClientGameTestContext context, int size, int index) {
        double[] position = context.computeOnClient(client -> {
            var window = client.getWindow(); var node = RadialLayout.fit(window.getGuiScaledWidth(), window.getGuiScaledHeight(), size).node(index);
            return new double[]{node.x() * window.getScreenWidth() / window.getGuiScaledWidth(), node.y() * window.getScreenHeight() / window.getGuiScaledHeight()};
        });
        context.getInput().setCursorPos(position[0], position[1]); context.waitTicks(1);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
