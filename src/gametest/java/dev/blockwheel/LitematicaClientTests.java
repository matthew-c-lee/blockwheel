package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;

import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.compat.LitematicaCompatibility;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.LockCode;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/** Optional real-mod profile: original and rewritten Easy Place fetch material, then place and restock. */
public final class LitematicaClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        if (!FabricLoader.getInstance().isModLoaded("litematica")) return;
        Map<Object, Boolean> saved = new LinkedHashMap<>();
        Object slots = config("Generic", "PICK_BLOCKABLE_SLOTS"); String oldSlots = (String) call(slots, "getStringValue");
        try {
            context.runOnClient(client -> {
                for (String name : new String[]{"EASY_PLACE_MODE", "EASY_PLACE_FIRST"}) {
                    var option = config("Generic", name); saved.put(option, (boolean) call(option, "getBooleanValue")); set(option, true);
                }
                var adjacent = config("Generic", "EASY_PLACE_CLICK_ADJACENT");
                saved.put(adjacent, (boolean) call(adjacent, "getBooleanValue")); set(adjacent, false);
                var rewrite = config("Generic", "EASY_PLACE_POST_REWRITE"); saved.put(rewrite, (boolean) call(rewrite, "getBooleanValue"));
                var hold = config("Generic", "EASY_PLACE_HOLD_ENABLED"); saved.put(hold, (boolean) call(hold, "getBooleanValue"));
                for (String name : new String[]{"ENABLE_RENDERING", "ENABLE_SCHEMATIC_RENDERING"}) {
                    var option = config("Visuals", name); saved.put(option, (boolean) call(option, "getBooleanValue")); set(option, true);
                }
                pickSlots("2");
            });
            for (boolean rewritten : new boolean[]{false, true}) {
                context.runOnClient(client -> { set(config("Generic", "EASY_PLACE_POST_REWRITE"), rewritten); LitematicaCompatibility.reset(); });
                try (var world = context.worldBuilder().create()) {
                    var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
                    // Litematica reloads its file on world join, replacing the fixture's in-memory options.
                    context.runOnClient(client -> {
                        for (String name : new String[]{"EASY_PLACE_MODE", "EASY_PLACE_FIRST"}) set(config("Generic", name), true);
                        // Match the default direct-click policy; adjacent mode also needs a real ray-trace hit behind the ghost.
                        set(config("Generic", "EASY_PLACE_CLICK_ADJACENT"), false);
                        set(config("Generic", "EASY_PLACE_POST_REWRITE"), rewritten);
                        set(config("Generic", "EASY_PLACE_HOLD_ENABLED"), false);
                        for (String name : new String[]{"ENABLE_RENDERING", "ENABLE_SCHEMATIC_RENDERING"}) set(config("Visuals", name), true);
                        pickSlots("2");
                    });
                    var settings = BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                            .withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false).withFeature(Feature.PICK_BLOCK, false)
                            .withRestock(RestockSettings.DEFAULT.withBelow(8).withAmount(7));
                    context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
                    BlockPos first = server.computeOnServer(value -> {
                        var player = connection.getServerPlayer(); player.setGameMode(GameType.SURVIVAL);
                        player.getInventory().clearContent(); player.getEnderChestInventory().clearContent(); player.getInventory().setSelectedSlot(0);
                        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
                        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE_STAIRS, 20)));
                        var position = player.blockPosition().offset(rewritten ? -2 : 2, 0, 0);
                        for (var target : new BlockPos[]{position, position.offset(0, 0, 1)}) {
                            value.overworld().setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
                            value.overworld().setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                        }
                        BuilderController.sync(player); return position;
                    });
                    connection.waitForClientboundPackets();
                    BlockPos position = first;
                    context.waitFor(client -> client.level.getBlockState(position.below()).is(Blocks.STONE));
                    context.runOnClient(client -> {
                        var schematic = (Level) invoke("fi.dy.masa.litematica.world.SchematicWorldHandler", "getSchematicWorld", new Class<?>[0]);
                        try { schematic.getChunkSource().getClass().getMethod("loadChunk", int.class, int.class)
                                .invoke(schematic.getChunkSource(), position.getX() >> 4, position.getZ() >> 4); }
                        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                        schematic.setBlock(position, Blocks.COBBLESTONE.defaultBlockState(), 3);
                    });
                    var angles = context.computeOnClient(client -> {
                        var delta = Vec3.atCenterOf(position).subtract(client.player.getEyePosition());
                        return new float[]{(float) Math.toDegrees(Math.atan2(-delta.x, delta.z)),
                                (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))};
                    });
                    context.getInput().lookAt(angles[0], angles[1]); context.waitTicks(2);
                    // Fetch seven, place one, then restock seven below the configured threshold of eight.
                    int expected = 13;
                    try {
                        // One native click; polling must never retry Easy Place or hold the activation key.
                        NativeTestInput.pressMouse(context, InputConstants.MOUSE_BUTTON_RIGHT);
                        context.waitFor(client -> client.level.getBlockState(position).is(Blocks.COBBLESTONE)
                                && client.player.getMainHandItem().is(Items.COBBLESTONE) && client.player.getMainHandItem().getCount() == expected);
                    } catch (AssertionError error) {
                        context.takeScreenshot("blockwheel-easyplace-timeout-" + rewritten);
                        String diagnostic = context.computeOnClient(client -> {
                            var schematic = (Level) invoke("fi.dy.masa.litematica.world.SchematicWorldHandler", "getSchematicWorld", new Class<?>[0]);
                            return "rewritten=" + rewritten + ", target=" + position + ", real=" + client.level.getBlockState(position)
                                    + ", schematic=" + schematic.getBlockState(position) + ", selected=" + client.player.getInventory().getSelectedSlot()
                                    + ", held=" + client.player.getMainHandItem() + ", mode=" + call(config("Generic", "EASY_PLACE_MODE"), "getBooleanValue");
                        });
                        throw new AssertionError("Easy Place did not place/refill: " + diagnostic, error);
                    }
                    context.waitTicks(5);
                    int remaining = 6;
                    if (!server.computeOnServer(value -> connection.getServerPlayer().getInventory().getSelectedSlot() == 1
                            && connection.getServerPlayer().getInventory().getItem(0).is(Items.DIAMOND_PICKAXE)
                            && connection.getServerPlayer().getMainHandItem().getCount() == expected
                            && ShulkerSupplyGameTests.contents(connection.getServerPlayer().getEnderChestInventory().getItem(0)).get(0).getCount() == remaining)) {
                        throw new AssertionError("Easy Place state mismatch: rewritten=" + rewritten + ", expected=" + expected + ", "
                                + server.computeOnServer(value -> "selected=" + connection.getServerPlayer().getInventory().getSelectedSlot()
                                + ", tool=" + connection.getServerPlayer().getInventory().getItem(0) + ", held=" + connection.getServerPlayer().getMainHandItem()
                                + ", supply=" + ShulkerSupplyGameTests.contents(connection.getServerPlayer().getEnderChestInventory().getItem(0)).get(0)));
                    }
                    verifyCancelledContinuation(context, server, connection, first.offset(0, 0, 2), rewritten, false);
                    verifyCancelledContinuation(context, server, connection, first.offset(0, 0, 2), rewritten, true);
                    verifyBundles(context, server, connection, rewritten);
                    verifyCancelledContinuation(context, server, connection, first.offset(0, 0, 2), rewritten, false, true);
                    verifyCancelledContinuation(context, server, connection, first.offset(0, 0, 2), rewritten, true, true);
                    Blockwheel.LOGGER.info("Litematica {} Easy Place scenario passed: single native clicks, remote/bundle supply, loose priority, unusable-bundle conversion fallback, placement, restock and cancellation on target/slot changes",
                            rewritten ? "rewritten" : "default");
                }
            }
        } finally {
            context.runOnClient(client -> { saved.forEach(LitematicaClientTests::set); pickSlots(oldSlots); LitematicaCompatibility.reset(); });
        }
    }
    private static void verifyCancelledContinuation(ClientGameTestContext context, TestServerContext server,
                                                     TestServerConnection connection, BlockPos position, boolean rewritten, boolean switchSlot) {
        verifyCancelledContinuation(context, server, connection, position, rewritten, switchSlot, false);
    }
    private static void verifyCancelledContinuation(ClientGameTestContext context, TestServerContext server,
                                                     TestServerConnection connection, BlockPos position, boolean rewritten, boolean switchSlot, boolean bundleSource) {
        // Put the alternative across the player so the original ghost cannot occlude its ray trace.
        BlockPos other = position.offset(rewritten ? 4 : -4, 0, 0);
        server.runOnServer(value -> {
            var player = connection.getServerPlayer(); player.getInventory().clearContent(); player.getEnderChestInventory().clearContent();
            player.getInventory().setSelectedSlot(0); player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
            if (bundleSource) player.getInventory().setItem(9, BundleSupplyGameTests.bundle(0, new ItemStack(Items.NETHERRACK, 20)));
            else player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.NETHERRACK, 20)));
            for (var target : new BlockPos[]{position, other}) {
                value.overworld().setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
                value.overworld().setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
            }
            player.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(player);
        });
        connection.waitForClientboundPackets(); context.waitTicks(6);
        context.runOnClient(client -> {
            LitematicaCompatibility.reset();
            var schematic = (Level) invoke("fi.dy.masa.litematica.world.SchematicWorldHandler", "getSchematicWorld", new Class<?>[0]);
            schematic.setBlock(position, Blocks.NETHERRACK.defaultBlockState(), 3);
            schematic.setBlock(other, Blocks.NETHERRACK.defaultBlockState(), 3);
            aim(client, position);
            // Complete one real Easy Place attempt and change context before its hand update can be applied.
            if (rewritten) invoke("fi.dy.masa.litematica.util.EasyPlaceUtils", "handleEasyPlaceWithMessage", new Class<?>[0]);
            else invoke("fi.dy.masa.litematica.util.WorldUtils", "handleEasyPlace", new Class<?>[]{Minecraft.class}, client);
            if (switchSlot) client.player.getInventory().setSelectedSlot(0);
            else aim(client, other);
        });
        context.waitFor(client -> client.player.getInventory().getItem(1).is(Items.NETHERRACK)); context.waitTicks(5);
        if (!server.computeOnServer(value -> value.overworld().getBlockState(position).isAir() && value.overworld().getBlockState(other).isAir()
                && connection.getServerPlayer().getInventory().getItem(1).getCount() == 7
                && (bundleSource ? BundleSupplyGameTests.contents(connection.getServerPlayer().getInventory().getItem(9)).items().getFirst().count()
                    : ShulkerSupplyGameTests.contents(connection.getServerPlayer().getEnderChestInventory().getItem(0)).get(0).getCount()) == 13))
            throw new AssertionError("Delayed Easy Place continued after " + (switchSlot ? "slot" : "target") + " changed: "
                    + server.computeOnServer(value -> "original=" + value.overworld().getBlockState(position) + ", other=" + value.overworld().getBlockState(other)
                    + ", hand slot=" + connection.getServerPlayer().getInventory().getItem(1) + ", supply="
                    + (bundleSource ? BundleSupplyGameTests.contents(connection.getServerPlayer().getInventory().getItem(9))
                        : ShulkerSupplyGameTests.contents(connection.getServerPlayer().getEnderChestInventory().getItem(0)).get(0))));
    }
    private static void verifyBundles(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, boolean rewritten) {
        var previous = BuilderClient.settings();
        var settings = previous.withFeature(Feature.SHULKER_SUPPLY, false).withRestock(new RestockSettings(1, 7, false));
        context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
        int[][] offsets = {{2, 1}, {2, -1}, {1, -2}, {0, -3}, {-2, -1}};
        for (int scenario = 0; scenario < offsets.length; scenario++) {
            int index = scenario; var item = index == 3 ? Items.NETHERRACK : Items.STONE_BRICK_SLAB;
            var block = index == 3 ? Blocks.NETHERRACK : Blocks.STONE_BRICK_SLAB;
            var original = BundleSupplyGameTests.bundle(2, new ItemStack(Items.DIRT, 2), new ItemStack(item, 8), new ItemStack(Items.BREAD));
            if (index == 2) original.set(DataComponents.LOCK, LockCode.NO_LOCK);
            BlockPos position = server.computeOnServer(value -> {
                var p = connection.getServerPlayer(); p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                p.getInventory().setItem(0, index == 4 ? original.copy() : new ItemStack(Items.DIAMOND_PICKAXE));
                if (index != 4) p.getInventory().setItem(9, original.copy());
                if (index == 1) p.getInventory().setItem(10, new ItemStack(item, 7));
                if (index == 2) p.getInventory().setItem(10, new ItemStack(Items.STONE_BRICKS, 4));
                var pos = p.blockPosition().offset(offsets[index][0], 0, offsets[index][1]);
                value.overworld().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState()); value.overworld().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                p.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(p); return pos;
            });
            connection.waitForClientboundPackets(); context.waitTicks(6);
            context.runOnClient(client -> {
                LitematicaCompatibility.reset();
                var schematic = (Level) invoke("fi.dy.masa.litematica.world.SchematicWorldHandler", "getSchematicWorld", new Class<?>[0]);
                var center = client.player.blockPosition();
                for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                    var pos = center.offset(x, 0, z);
                    try { schematic.getChunkSource().getClass().getMethod("loadChunk", int.class, int.class).invoke(schematic.getChunkSource(), pos.getX() >> 4, pos.getZ() >> 4); }
                    catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                    schematic.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
                schematic.setBlock(position, block.defaultBlockState(), 3); aim(client, position);
            });
            context.waitTicks(2); NativeTestInput.pressMouse(context, InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitFor(client -> client.level.getBlockState(position).is(block) && client.player.getMainHandItem().is(item) && client.player.getMainHandItem().getCount() == 6);
            context.waitTicks(5);
            if (!server.computeOnServer(value -> {
                var p = connection.getServerPlayer(); var bundle = p.getInventory().getItem(index == 4 ? 0 : 9);
                boolean correctBundle = index == 1 || index == 2 ? ItemStack.matches(bundle, original)
                        : BundleSupplyGameTests.contents(bundle).items().get(1).count() == 1 && BundleSupplyGameTests.contents(bundle).getSelectedItemIndex() == 2;
                return p.getInventory().getSelectedSlot() == 1 && p.getMainHandItem().is(item) && p.getMainHandItem().getCount() == 6 && correctBundle
                        && (index == 4 || p.getInventory().getItem(0).is(Items.DIAMOND_PICKAXE))
                        && (index != 1 || p.getInventory().getItem(10).isEmpty())
                        && (index != 2 || p.getInventory().getItem(10).is(Items.STONE_BRICK_SLAB) && p.getInventory().getItem(10).getCount() == 1);
            })) throw new AssertionError("Native Easy Place bundle scenario failed: rewrite=" + rewritten + ", scenario=" + index
                    + ", " + server.computeOnServer(value -> "selected=" + connection.getServerPlayer().getInventory().getSelectedSlot()
                    + ", held=" + connection.getServerPlayer().getMainHandItem() + ", storage10=" + connection.getServerPlayer().getInventory().getItem(10)
                    + ", storage11=" + connection.getServerPlayer().getInventory().getItem(11)));
        }
        context.runOnClient(client -> BuilderClient.request(previous)); context.waitFor(client -> BuilderClient.settings().equals(previous));
    }
    private static void aim(Minecraft client, BlockPos position) {
        var delta = Vec3.atCenterOf(position).subtract(client.player.getEyePosition());
        client.player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        client.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
    }
    private static Object config(String group, String name) {
        try { return Class.forName("fi.dy.masa.litematica.config.Configs$" + group).getField(name).get(null); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static Object call(Object value, String method) {
        try { return value.getClass().getMethod(method).invoke(value); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void set(Object option, boolean value) {
        try { option.getClass().getMethod("setBooleanValue", boolean.class).invoke(option, value); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void pickSlots(String slots) {
        invoke("fi.dy.masa.litematica.util.InventoryUtils", "setPickBlockableSlots", new Class<?>[]{String.class}, slots);
    }
    private static Object invoke(String type, String method, Class<?>[] parameters, Object... args) {
        try { return Class.forName(type).getMethod(method, parameters).invoke(null, args); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
