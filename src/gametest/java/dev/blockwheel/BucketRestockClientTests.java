package dev.blockwheel;

import com.mojang.blaze3d.platform.InputConstants;

import dev.blockwheel.client.BuilderClient;
import dev.blockwheel.client.compat.TweakerooCompatibility;
import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.core.RestockSettings;
import dev.blockwheel.server.BuilderController;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/** Real bucket input, returned items and the actual optional Tweakeroo guard. */
public final class BucketRestockClientTests implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        Map<Object, Boolean> saved = new LinkedHashMap<>();
        try {
            if (FabricLoader.getInstance().isModLoaded("tweakeroo")) context.runOnClient(client -> {
                try {
                    var toggle = Class.forName("fi.dy.masa.tweakeroo.config.FeatureToggle").getField("TWEAK_HAND_RESTOCK").get(null);
                    var pre = Class.forName("fi.dy.masa.tweakeroo.config.Configs$Generic").getField("HAND_RESTOCK_PRE").get(null);
                    for (var option : new Object[]{toggle, pre}) {
                        saved.put(option, (boolean) option.getClass().getMethod("getBooleanValue").invoke(option));
                        option.getClass().getMethod("setBooleanValue", boolean.class).invoke(option, true);
                    }
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
            try (var world = context.worldBuilder().create()) {
                var server = world.getServer(); var connection = world.getConnection(); connection.waitForChunksRender();
                // Optional mods can reload their saved file on world join.
                context.runOnClient(client -> saved.keySet().forEach(option -> {
                    try { option.getClass().getMethod("setBooleanValue", boolean.class).invoke(option, true); }
                    catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                }));
                var settings = BuilderSettings.defaults().withEnabled(true).withRestock(new RestockSettings(1, 7, false));
                context.runOnClient(client -> BuilderClient.request(settings)); context.waitFor(client -> BuilderClient.settings().equals(settings));
                server.runOnServer(value -> {
                    var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET)); p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET)); BuilderController.sync(p);
                });
                connection.waitForClientboundPackets(); postRestock(context); connection.waitForServerboundPackets(); connection.waitForClientboundPackets();
                if (!server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().is(Items.BUCKET)
                        && connection.getServerPlayer().getInventory().getItem(9).is(Items.WATER_BUCKET))) throw new AssertionError("Tweakeroo competed with default bucket ownership");
                server.runOnServer(value -> {
                    var p = connection.getServerPlayer(); p.getInventory().setItem(9, new ItemStack(Items.DIAMOND_PICKAXE)); BuilderController.sync(p);
                });
                connection.waitForClientboundPackets(); postRestock(context, Items.DIAMOND_PICKAXE); connection.waitForServerboundPackets(); connection.waitForClientboundPackets();
                if (!server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().is(Items.BUCKET)
                        && connection.getServerPlayer().getInventory().getItem(9).is(Items.DIAMOND_PICKAXE))) throw new AssertionError("A stale Tweakeroo tool reference replaced a currently owned bucket");
                if (!server.computeOnServer(value -> TweakerooCompatibility.ownsRestock(connection.getServerPlayer(), InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET))))
                    throw new AssertionError("Integrated-server bucket callbacks were not owned");
                for (var hand : InteractionHand.values()) for (int scenario = 0; scenario < 4; scenario++) {
                    int index = scenario; Item source = switch (index) { case 0 -> Items.WATER_BUCKET; case 1 -> Items.LAVA_BUCKET;
                        case 2 -> Items.POWDER_SNOW_BUCKET; default -> Items.BUCKET; };
                    var floor = server.computeOnServer(value -> {
                        var p = connection.getServerPlayer(); p.setGameMode(GameType.SURVIVAL);
                        p.getInventory().clearContent(); p.getEnderChestInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                        if (hand == InteractionHand.OFF_HAND) p.getInventory().setItem(0, tool());
                        p.setItemInHand(hand, new ItemStack(source)); p.getInventory().setItem(9, new ItemStack(source, index == 3 ? 8 : 1));
                        var pos = p.blockPosition().offset(2, -1, 0);
                        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                            var base = pos.offset(x, 0, z); value.overworld().setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
                            value.overworld().setBlockAndUpdate(base.above(), Blocks.AIR.defaultBlockState());
                            value.overworld().setBlockAndUpdate(base.above(2), Blocks.AIR.defaultBlockState());
                        }
                        if (index == 3) value.overworld().setBlockAndUpdate(pos.above(), Blocks.WATER.defaultBlockState());
                        p.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(p); return pos;
                    });
                    connection.waitForClientboundPackets(); context.waitTicks(2);
                    context.runOnClient(client -> {
                        if (!TweakerooCompatibility.ownsRestock(client.player, hand, client.player.getItemInHand(hand)))
                            throw new AssertionError("Default bucket restock was not owned with Shulker Supply off");
                    });
                    aim(context, Vec3.atCenterOf(floor).add(0, .5, 0)); context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                    try {
                        context.waitFor(client -> {
                            var held = client.player.getItemInHand(hand);
                            return held.is(source) && held.getCount() == (index == 3 ? 7 : 1)
                                    && client.player.getInventory().getItem(9).is(Items.BUCKET)
                                    && client.player.getInventory().getItem(9).getCount() == 1;
                        });
                    } catch (AssertionError error) {
                        context.takeScreenshot("blockwheel-bucket-timeout-" + hand + "-" + index);
                        throw new AssertionError("Native bucket timeout " + hand + "/" + index + ": "
                                + server.computeOnServer(value -> "hand=" + connection.getServerPlayer().getItemInHand(hand)
                                + ", donor=" + connection.getServerPlayer().getInventory().getItem(9) + ", block=" + value.overworld().getBlockState(floor.above()))
                                + "; " + context.computeOnClient(client -> "client hand=" + client.player.getItemInHand(hand)
                                + ", donor=" + client.player.getInventory().getItem(9) + ", hit=" + client.hitResult), error);
                    }
                    context.waitTicks(3);
                    if (!server.computeOnServer(value -> {
                        var p = connection.getServerPlayer();
                        return p.getItemInHand(hand).is(source) && p.getItemInHand(hand).getCount() == (index == 3 ? 7 : 1)
                                && (index != 3 || p.getInventory().countItem(Items.WATER_BUCKET) == 1)
                                && (hand == InteractionHand.MAIN_HAND || ItemStack.matches(tool(), p.getMainHandItem()))
                                && (index == 3 ? value.overworld().getBlockState(floor.above()).isAir()
                                    : value.overworld().getBlockState(floor.above()).is(index == 0 ? Blocks.WATER : index == 1 ? Blocks.LAVA : Blocks.POWDER_SNOW));
                    })) throw new AssertionError("Native bucket placement/filling lost a returned bucket or changed the other hand: " + hand + "/" + index);
                }
                for (var hand : InteractionHand.values()) {
                    var cowPosition = server.computeOnServer(value -> {
                        var p = connection.getServerPlayer(); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                        if (hand == InteractionHand.OFF_HAND) p.getInventory().setItem(0, tool());
                        p.setItemInHand(hand, new ItemStack(Items.BUCKET)); p.getInventory().setItem(9, new ItemStack(Items.BUCKET, 7));
                        var pos = p.blockPosition().offset(-2, 0, 0); value.overworld().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                        var cow = EntityTypes.COW.create(value.overworld(), EntitySpawnReason.COMMAND);
                        cow.setPos(Vec3.atBottomCenterOf(pos)); cow.setNoAi(true); value.overworld().addFreshEntity(cow);
                        p.connection.send(new ClientboundSetHeldSlotPacket(0)); BuilderController.sync(p); return cow.position().add(0, .8, 0);
                    });
                    connection.waitForClientboundPackets(); context.waitTicks(3); aim(context, cowPosition);
                    if (!server.computeOnServer(value -> connection.getServerPlayer().getItemInHand(hand).is(Items.BUCKET)
                            && connection.getServerPlayer().getInventory().getItem(9).is(Items.BUCKET)
                            && connection.getServerPlayer().getInventory().getItem(9).getCount() == 7
                            && (hand == InteractionHand.MAIN_HAND || ItemStack.matches(tool(), connection.getServerPlayer().getMainHandItem()))))
                        throw new AssertionError("Cow fixture changed before clicking " + hand);
                    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                    try {
                        context.waitFor(client -> client.player.getItemInHand(hand).is(Items.BUCKET) && client.player.getItemInHand(hand).getCount() == 7
                                && client.player.getInventory().getItem(9).is(Items.MILK_BUCKET));
                    } catch (AssertionError error) {
                        context.takeScreenshot("blockwheel-bucket-cow-timeout-" + hand);
                        throw new AssertionError("Native cow timeout " + hand + ": "
                                + server.computeOnServer(value -> "server held=" + connection.getServerPlayer().getItemInHand(hand)
                                + ", donor=" + connection.getServerPlayer().getInventory().getItem(9))
                                + "; " + context.computeOnClient(client -> "client held=" + client.player.getItemInHand(hand)
                                + ", donor=" + client.player.getInventory().getItem(9) + ", hit=" + client.hitResult), error);
                    }
                    server.runOnServer(value -> value.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,
                            connection.getServerPlayer().getBoundingBox().inflate(5)).forEach(net.minecraft.world.entity.Entity::discard));

                    server.runOnServer(value -> {
                        var p = connection.getServerPlayer(); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                        if (hand == InteractionHand.OFF_HAND) p.getInventory().setItem(0, tool());
                        p.setItemInHand(hand, new ItemStack(Items.MILK_BUCKET)); p.getInventory().setItem(9, new ItemStack(Items.MILK_BUCKET));
                        p.addEffect(new MobEffectInstance(MobEffects.POISON, 200)); BuilderController.sync(p);
                    });
                    connection.waitForClientboundPackets(); context.waitFor(client -> client.player.hasEffect(MobEffects.POISON));
                    context.getInput().lookAt(0, -75); context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                    try {
                        context.waitFor(client -> !client.player.hasEffect(MobEffects.POISON) && client.player.getItemInHand(hand).is(Items.MILK_BUCKET)
                                && client.player.getInventory().getItem(9).is(Items.BUCKET));
                    } finally { context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT); }
                    context.waitFor(client -> !client.player.isUsingItem()); context.waitTicks(5);
                    if (!server.computeOnServer(value -> !connection.getServerPlayer().hasEffect(MobEffects.POISON)
                            && connection.getServerPlayer().getItemInHand(hand).is(Items.MILK_BUCKET)
                            && connection.getServerPlayer().getInventory().getItem(9).is(Items.BUCKET))) throw new AssertionError("Completed milk state " + hand + ": "
                            + server.computeOnServer(value -> "held=" + connection.getServerPlayer().getItemInHand(hand) + ", donor=" + connection.getServerPlayer().getInventory().getItem(9)
                            + ", main=" + connection.getServerPlayer().getMainHandItem() + ", off=" + connection.getServerPlayer().getOffhandItem())
                            + "; " + context.computeOnClient(client -> "held=" + client.player.getItemInHand(hand) + ", owner="
                            + TweakerooCompatibility.ownsRestock(client.player, hand, new ItemStack(Items.MILK_BUCKET)) + ", cursor=" + client.player.containerMenu.getCarried()));
                }
                var disabled = settings.withFeature(Feature.RESTOCK, false);
                context.runOnClient(client -> BuilderClient.request(disabled)); context.waitFor(client -> BuilderClient.settings().equals(disabled));
                context.runOnClient(client -> {
                    if (TweakerooCompatibility.ownsRestock(client.player, InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET)))
                        throw new AssertionError("Disabled restock still intercepted Tweakeroo buckets");
                });
                if (!saved.isEmpty()) {
                    server.runOnServer(value -> {
                        var p = connection.getServerPlayer(); p.getInventory().clearContent(); p.getInventory().setSelectedSlot(0);
                        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET)); p.getInventory().setItem(9, new ItemStack(Items.WATER_BUCKET)); BuilderController.sync(p);
                    });
                    connection.waitForClientboundPackets(); postRestock(context);
                    context.waitFor(client -> client.player.getMainHandItem().is(Items.WATER_BUCKET)); connection.waitForServerboundPackets();
                    if (!server.computeOnServer(value -> connection.getServerPlayer().getMainHandItem().is(Items.WATER_BUCKET)
                            && connection.getServerPlayer().getInventory().getItem(9).is(Items.BUCKET))) throw new AssertionError("Disabled Blockwheel did not return bucket restock to Tweakeroo");
                }
            }
        } finally {
            context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.runOnClient(client -> saved.forEach((option, value) -> {
                try { option.getClass().getMethod("setBooleanValue", boolean.class).invoke(option, value); }
                catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            }));
        }
        Blockwheel.LOGGER.info("Bucket client tests passed: main/offhand fluid and powder placement, last-empty filling, native cow interaction, completed milk drinking, returned buckets and Tweakeroo coordination");
    }
    private static ItemStack tool() {
        var tool = new ItemStack(Items.DIAMOND_PICKAXE); tool.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this tool")); tool.set(DataComponents.DAMAGE, 17); return tool;
    }
    private static void postRestock(ClientGameTestContext context) {
        postRestock(context, Items.WATER_BUCKET);
    }
    private static void postRestock(ClientGameTestContext context, Item reference) {
        if (!FabricLoader.getInstance().isModLoaded("tweakeroo")) return;
        context.runOnClient(client -> {
            try {
                Class.forName("fi.dy.masa.tweakeroo.util.InventoryUtils").getMethod("restockNewStackToHand", net.minecraft.world.entity.player.Player.class,
                        InteractionHand.class, ItemStack.class, boolean.class).invoke(null, client.player, InteractionHand.MAIN_HAND, new ItemStack(reference), true);
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }
    private static void aim(ClientGameTestContext context, Vec3 target) {
        var angles = context.computeOnClient(client -> {
            var delta = target.subtract(client.player.getEyePosition());
            return new float[]{(float) Math.toDegrees(Math.atan2(-delta.x, delta.z)),
                    (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))};
        });
        context.getInput().lookAt(angles[0], angles[1]); context.waitTicks(2);
    }
}
