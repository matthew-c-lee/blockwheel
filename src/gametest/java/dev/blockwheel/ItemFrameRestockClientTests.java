package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;

import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Real right-click frame placement with carried/remote supply and the non-block option. */
public final class ItemFrameRestockClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
            for (int scenario = 0; scenario < 3; scenario++) {
                int index = scenario; boolean offhand = index == 1; boolean remote = index != 0;
                var item = offhand ? Items.GLOW_ITEM_FRAME : Items.ITEM_FRAME;
                var settings = BuilderSettings.defaults().withEnabled(true).withFeature(Feature.NORMALIZE, false).withFeature(Feature.PICKUP, false)
                        .withFeature(Feature.SHULKER_SUPPLY, true).withRestock(new RestockSettings(1, 7, false));
                context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
                BlockPos wall = server.computeOnServer(value -> {
                    var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                    if (offhand) p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
                    p.getInventory().setItem(offhand ? Inventory.SLOT_OFFHAND : 0, new ItemStack(item));
                    var box = ShulkerSupplyGameTests.box(true, new ItemStack(item, 8));
                    if (remote) p.getEnderChestInventory().setItem(0, box); else p.getInventory().setItem(9, box);
                    var pos = p.blockPosition().offset(index == 0 ? 0 : index == 1 ? 2 : -2, 1, 3);
                    value.overworld().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                    p.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(p); return pos;
                });
                connection.waitForClientboundPackets(); context.waitFor(client -> client.level.getBlockState(wall).is(Blocks.STONE));
                var angles = context.computeOnClient(client -> {
                    var delta = Vec3.atCenterOf(wall).add(0, 0, -.5).subtract(client.player.getEyePosition());
                    return new float[]{(float) Math.toDegrees(Math.atan2(-delta.x, delta.z)),
                            (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))};
                });
                context.getInput().lookAt(angles[0], angles[1]); context.waitTicks(2);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitFor(client -> {
                    var held = offhand ? client.player.getOffhandItem() : client.player.getMainHandItem();
                    return held.is(item) && held.getCount() == 7;
                });
                context.waitTicks(3);
                if (!server.computeOnServer(value -> {
                    var p = connection.getServerPlayer(); var held = offhand ? p.getOffhandItem() : p.getMainHandItem();
                    var box = remote ? p.getEnderChestInventory().getItem(0) : p.getInventory().getItem(9);
                    return held.is(item) && held.getCount() == 7
                            && ShulkerSupplyGameTests.contents(box).get(0).getCount() == 1
                            && (!offhand || p.getMainHandItem().is(Items.DIAMOND_PICKAXE))
                            && value.overworld().getEntitiesOfClass(ItemFrame.class, p.getBoundingBox().inflate(6)).size() == index + 1;
                })) throw new AssertionError("Native frame placement did not preserve its hand, reserve or non-block supply setting in scenario " + index);
            }
        }
        Blockwheel.LOGGER.info("Item-frame client tests passed: native main/offhand placement, carried/ender shulkers and non-block supply gate");
    }
}
