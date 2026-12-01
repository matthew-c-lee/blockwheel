package dev.blockwheel;

import dev.blockwheel.client.BlockwheelClient;
import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.RadialScreen;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RadialLayout;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Native hold-R/release with a zero local preview and compatible boxed source material. */
public final class RadialSupplyClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
            for (int scenario = 0; scenario < 4; scenario++) {
                int index = scenario; boolean mainOnly = index == 3, logs = index == 1 || mainOnly, carried = index == 2;
                var settings = BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, !mainOnly)
                        .withFeature(Feature.WOOD_TRAPDOORS, true).withFeature(Feature.EXPERIMENTAL_WOOD, logs)
                        .withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false).withFeature(Feature.RESTOCK, !carried);
                context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
                server.runOnServer(value -> {
                    var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                    p.getInventory().setItem(0, new ItemStack(Items.DARK_OAK_SLAB));
                    p.getInventory().setItem(5, new ItemStack(Items.DARK_OAK_PLANKS, 64));
                    p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.DARK_OAK_PLANKS, 64));
                    var source = carried ? new ItemStack(Items.DARK_OAK_SLAB, 6)
                            : logs ? new ItemStack(Items.DARK_OAK_LOG, 2) : new ItemStack(Items.DARK_OAK_PLANKS, 4);
                    var box = ShulkerSupplyGameTests.box(true, source);
                    if (mainOnly) p.getInventory().setItem(9, new ItemStack(Items.DARK_OAK_LOG));
                    else if (carried) p.getInventory().setItem(10, box); else p.getEnderChestInventory().setItem(0, box);
                    BuilderController.sync(p);
                });
                connection.waitForClientboundPackets(); context.waitTicks(2);
                context.getInput().holdKey(BlockwheelClient.OPEN); context.waitForScreen(RadialScreen.class); context.waitTicks(2);
                var point = context.computeOnClient(client -> {
                    var window = client.getWindow(); var layout = RadialLayout.fit(window.getGuiScaledWidth(), window.getGuiScaledHeight(), 8);
                    var node = layout.node(3);
                    return new double[]{node.x() * window.getScreenWidth() / window.getGuiScaledWidth(),
                            node.y() * window.getScreenHeight() / window.getGuiScaledHeight()};
                });
                context.getInput().setCursorPos(point[0], point[1]); context.waitTicks(1);
                if (!context.computeOnClient(client -> client.gui.screen().getNarrationMessage().getString().equals("Trapdoor. 0 -> 0")))
                    throw new AssertionError("Supplied trapdoor scenario did not start with a zero local preview");
                context.takeScreenshot("blockwheel-radial-supply-dark-oak-" + index);
                context.getInput().releaseKey(BlockwheelClient.OPEN);
                context.waitFor(client -> client.gui.screen() == null && client.player.getMainHandItem().is(Items.DARK_OAK_TRAPDOOR)
                        && client.player.getMainHandItem().getCount() == 1);
                if (!server.computeOnServer(value -> {
                    var p = connection.getServerPlayer(); var box = carried ? p.getInventory().getItem(10) : p.getEnderChestInventory().getItem(0);
                    return (mainOnly ? mainCount(p, Items.DARK_OAK_LOG) == 0 : ShulkerSupplyGameTests.contents(box).get(0).getCount() == 1)
                            && mainCount(p, Items.DARK_OAK_SLAB) == (carried ? 0 : 1) && mainCount(p, Items.DARK_OAK_PLANKS) == (logs ? 1 : 0)
                            && p.getInventory().getItem(5).getCount() == 64 && p.getOffhandItem().getCount() == 64;
                })) throw new AssertionError("Native radial supply lost leftovers/reserves or spent another hand in scenario " + index);
            }
        } finally { context.getInput().releaseKey(BlockwheelClient.OPEN); }
        Blockwheel.LOGGER.info("Radial supply client tests passed: zero-preview R release, boxed planks/logs, held-plus-boxed slabs, main-only supply and physical leftovers");
    }
    private static int mainCount(ServerPlayer p, Item item) {
        int count = 0; for (int slot = 9; slot < 36; slot++) if (p.getInventory().getItem(slot).is(item)) count += p.getInventory().getItem(slot).getCount();
        return count;
    }
}
