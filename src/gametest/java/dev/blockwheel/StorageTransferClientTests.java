package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;
import dev.blockwheel.client.ClientInput;

import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.mixin.ContainerScreenAccessor;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Native chest mouse input: direct destination, shift merge and hotbar preservation. */
public final class StorageTransferClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
            var settings = new BuilderSettings(true, Feature.NORMALIZE.bit());
            context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
            var position = server.computeOnServer(value -> {
                var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent();
                p.getInventory().setSelectedSlot(0); p.getInventory().setItem(0, new ItemStack(Items.STONE_BRICK_STAIRS, 19));
                p.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.STONE_BRICK_STAIRS, 7));
                p.getInventory().setItem(14, new ItemStack(Items.STONE_BRICKS, 10));
                var pos = p.blockPosition().offset(2, 0, 0); value.overworld().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
                value.overworld().setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                var chest = (ChestBlockEntity) value.overworld().getBlockEntity(pos);
                chest.setItem(0, new ItemStack(Items.STONE_BRICK_STAIRS, 17)); chest.setItem(1, new ItemStack(Items.STONE_BRICK_STAIRS, 5));
                BuilderController.sync(p); return pos;
            });
            connection.waitForClientboundPackets(); context.waitFor(client -> client.level.getBlockState(position).is(Blocks.CHEST));
            context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(position), Direction.UP, position, false)));
            context.waitForScreen(ContainerScreen.class); context.waitTicks(2);
            click(context, 0); context.waitFor(client -> client.player.containerMenu.getCarried().is(Items.STONE_BRICK_STAIRS)
                    && client.player.containerMenu.getCarried().getCount() == 17);
            click(context, 27 + 23 - 9);
            context.waitFor(client -> client.player.getInventory().getItem(23).is(Items.STONE_BRICKS)
                    && client.player.getInventory().getItem(23).getCount() == 17 && client.player.containerMenu.getCarried().isEmpty());
            if (!server.computeOnServer(value -> connection.getServerPlayer().getInventory().getItem(23).is(Items.STONE_BRICKS)
                    && connection.getServerPlayer().getInventory().getItem(14).getCount() == 10
                    && connection.getServerPlayer().getInventory().getItem(9).isEmpty()
                    && connection.getServerPlayer().getMainHandItem().getCount() == 19
                    && connection.getServerPlayer().getOffhandItem().getCount() == 7
                    && ((ChestBlockEntity) value.overworld().getBlockEntity(position)).getItem(1).getCount() == 5))
                throw new AssertionError("Native chest placement ignored the chosen slot or changed another storage domain");
            context.takeScreenshot("blockwheel-chest-normalization-destination");

            server.runOnServer(value -> {
                var p = connection.getServerPlayer(); p.getInventory().clearContent();
                for (int slot = 0; slot < 9; slot++) p.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                p.getInventory().setItem(14, new ItemStack(Items.STONE_BRICKS, 10));
                ((ChestBlockEntity) value.overworld().getBlockEntity(position)).setItem(0, new ItemStack(Items.STONE_BRICK_STAIRS, 17));
                BuilderController.sync(p);
            });
            connection.waitForClientboundPackets(); context.waitTicks(2);
            context.getInput().holdShift();
            try { click(context, 0, true); } finally { context.getInput().releaseShift(); }
            try {
                context.waitFor(client -> client.player.getInventory().getItem(14).is(Items.STONE_BRICKS)
                        && client.player.getInventory().getItem(14).getCount() == 27 && client.player.getInventory().getItem(35).isEmpty());
            } catch (AssertionError error) {
                throw new AssertionError("Native chest shift-click state: " + context.computeOnClient(client -> "client base="
                        + client.player.getInventory().getItem(14) + ", last=" + client.player.getInventory().getItem(35)
                        + ", cursor=" + client.player.containerMenu.getCarried() + ", chest=" + client.player.containerMenu.getSlot(0).getItem())
                        + "; " + server.computeOnServer(value -> "server base=" + connection.getServerPlayer().getInventory().getItem(14)
                        + ", last=" + connection.getServerPlayer().getInventory().getItem(35)
                        + ", cursor=" + connection.getServerPlayer().containerMenu.getCarried()
                        + ", chest=" + connection.getServerPlayer().containerMenu.getSlot(0).getItem()), error);
            }
            if (!server.computeOnServer(value -> connection.getServerPlayer().getInventory().getItem(14).getCount() == 27
                    && connection.getServerPlayer().getInventory().countItem(Items.STONE_BRICK_STAIRS) == 0))
                throw new AssertionError("Native chest shift-click did not merge authoritative base blocks");
            context.takeScreenshot("blockwheel-chest-normalization-shift-merge");

            server.runOnServer(value -> {
                var p = connection.getServerPlayer(); p.getInventory().clearContent();
                ((ChestBlockEntity) value.overworld().getBlockEntity(position)).setItem(0, new ItemStack(Items.STONE_BRICK_STAIRS, 17));
                BuilderController.sync(p);
            });
            connection.waitForClientboundPackets(); context.waitTicks(2);
            click(context, 0); click(context, 54);
            context.waitFor(client -> client.player.getMainHandItem().is(Items.STONE_BRICK_STAIRS) && client.player.getMainHandItem().getCount() == 17);
            // This unchanged stack is predicted locally; wait for both clicks before checking authoritative storage.
            connection.waitForServerboundPackets();
            if (!server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().is(Items.STONE_BRICK_STAIRS)
                    && connection.getServerPlayer().getInventory().countItem(Items.STONE_BRICKS) == 0))
                throw new AssertionError("Native chest-to-hotbar state: " + server.computeOnServer(value -> "hand="
                        + connection.getServerPlayer().getMainHandItem() + ", base=" + connection.getServerPlayer().getInventory().countItem(Items.STONE_BRICKS)
                        + ", cursor=" + connection.getServerPlayer().containerMenu.getCarried()
                        + ", chest=" + connection.getServerPlayer().containerMenu.getSlot(0).getItem()));
            context.getInput().pressKey(InputConstants.KEY_ESCAPE); context.waitFor(client -> client.gui.screen() == null);
        }
        Blockwheel.LOGGER.info("Chest transfer client tests passed: native cursor placement, shift-click merging and unchanged hotbar shapes");
    }
    private static void click(ClientGameTestContext context, int slot) {
        click(context, slot, false);
    }
    private static void click(ClientGameTestContext context, int slot, boolean shift) {
        var point = context.computeOnClient(client -> {
            var screen = (ContainerScreenAccessor) client.gui.screen(); var destination = client.player.containerMenu.getSlot(slot);
            var window = client.getWindow();
            return new double[]{(screen.blockwheel$getLeft() + destination.x + 8.0) * window.getScreenWidth() / window.getGuiScaledWidth(),
                    (screen.blockwheel$getTop() + destination.y + 8.0) * window.getScreenHeight() / window.getGuiScaledHeight()};
        });
        context.getInput().setCursorPos(point[0], point[1]);
        if (!shift) { context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT); return; }
        // Fabric's generic mouse helper sends zero modifiers; Minecraft reads Shift from this native event.
        context.runOnClient(client -> {
            var mouse = (MouseHandlerAccessor) client.mouseHandler; var button = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOD_SHIFT);
            mouse.invokeOnButton(client.getWindow().handle(), button, ClientInput.PRESS);
            mouse.invokeOnButton(client.getWindow().handle(), button, ClientInput.RELEASE);
        });
        context.waitTicks(1);
    }
}
