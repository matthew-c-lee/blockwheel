package dev.blockwheel;

import dev.blockwheel.core.BuilderSettings;
import dev.blockwheel.core.BuilderSettings.Feature;
import dev.blockwheel.server.BuilderServerConfig;
import dev.blockwheel.server.EnderPocketQuickStack;
import dev.blockwheel.server.TemplateDeposit;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Exact template filling, metadata, capacity and server authorization with real container components. */
public final class TemplateDepositGameTests {
    private ServerPlayer player(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel(); player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent(); player.getEnderChestInventory().clearContent(); player.getInventory().setSelectedSlot(0);
        Blockwheel.BUILDERS.configure(player, BuilderSettings.defaults().withEnabled(true).withFeature(Feature.SHULKER_SUPPLY, true)
                .withFeature(Feature.PICKUP, false).withFeature(Feature.NORMALIZE, false)); return player;
    }
    private boolean fill(ServerPlayer player) { return Blockwheel.BUILDERS.fillTemplates(player, player.containerMenu.containerId, true); }

    @GameTest public void offhandExactItemsDepositOnlyOnCompletedHoldAndKeepCapacityLeftovers(GameTestHelper test) {
        var p = player(test); Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withEnabled(false));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 10));
        var box = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 60), ItemStack.EMPTY);
        p.getEnderChestInventory().setItem(0, box.copy());
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId) && p.getOffhandItem().getCount() == 10,
                "Short dump consumed offhand items");
        test.assertTrue(fill(p) && p.getOffhandItem().getCount() == 6
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 64
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(1).isEmpty(),
                "Bulk dump missed the offhand, overfilled a template or created an empty-slot template");
        metadata(test, box, p.getEnderChestInventory().getItem(0)); test.succeed();
    }
    @GameTest public void bulkDumpConvertsOffhandFamilyMaterialButShortDumpCannot(GameTestHelper test) {
        var p = player(test); p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE_STAIRS, 10));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 60)));
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId) && p.getOffhandItem().getCount() == 10,
                "Short conversion borrowed from the offhand");
        test.assertTrue(fill(p) && p.getOffhandItem().is(Items.COBBLESTONE_STAIRS) && p.getOffhandItem().getCount() == 6
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 64,
                "Offhand conversion lost unaccepted material or failed to fill the template"); test.succeed();
    }
    @GameTest public void bulkLogPackingCanCombineMainHotbarAndOffhandInOneExactBatch(GameTestHelper test) {
        var p = player(test); Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.EXPERIMENTAL_WOOD, true));
        p.getInventory().setItem(9, new ItemStack(Items.OAK_STAIRS, 1)); p.getInventory().setItem(0, new ItemStack(Items.OAK_STAIRS, 1));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.OAK_STAIRS, 3));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.OAK_LOG, 63)));
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId), "Short log packing borrowed held sources");
        test.assertTrue(fill(p) && p.getInventory().getItem(9).isEmpty() && p.getMainHandItem().isEmpty()
                && p.getOffhandItem().is(Items.OAK_STAIRS) && p.getOffhandItem().getCount() == 1
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 64,
                "Bulk log packing failed to conserve mixed sources and the offhand remainder"); test.succeed();
    }

    @GameTest public void shortDepositDefaultsToMainInventoryAndLeavesEveryHotbarSlot(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 10));
        p.getInventory().setItem(8, new ItemStack(Items.COBBLESTONE, 12)); p.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 20));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
        test.assertTrue(Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId)
                && p.getInventory().getItem(9).isEmpty() && p.getMainHandItem().getCount() == 10 && p.getInventory().getItem(8).getCount() == 12
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 21, "Default dump consumed hotbar items");
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId), "Default dump fell through to a hotbar-only source");
        test.succeed();
    }
    @GameTest public void sidePanelBulkRequestUsesTheNativeLivePanelGate(GameTestHelper test) throws ReflectiveOperationException {
        if (!FabricLoader.getInstance().isModLoaded("enderpocket")) { test.succeed(); return; }
        var p = player(test);
        Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.ENDER_ACCESS, true));
        var inventory = p.getInventory();
        var ender = p.getEnderChestInventory();
        inventory.setItem(8, new ItemStack(Items.COBBLESTONE, 4));
        inventory.setItem(9, new ItemStack(Items.REDSTONE, 3));
        inventory.setItem(10, new ItemStack(Items.ENDER_CHEST));
        ender.setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
        ender.setItem(1, new ItemStack(Items.REDSTONE, 1));
        int menuId = p.inventoryMenu.containerId;
        EnderPocketQuickStack.handleBulk(p, menuId);
        test.assertTrue(inventory.getItem(8).getCount() == 4 && inventory.getItem(9).getCount() == 3,
                "Bulk Quick-stack without a live panel moved inventory");

        var attachments = Class.forName("dev.astro.enderpocket.EnderPocketAttachments");
        setPanelAttachment(p, attachments, "UNLOCKED");
        setPanelAttachment(p, attachments, "PANEL_OPEN");
        EnderPocketQuickStack.handleBulk(p, menuId + 1);
        test.assertTrue(inventory.getItem(8).getCount() == 4 && inventory.getItem(9).getCount() == 3,
                "Bulk Quick-stack accepted a stale menu ID");
        EnderPocketQuickStack.handleBulk(p, menuId);
        test.assertTrue(inventory.getItem(8).isEmpty() && inventory.getItem(9).isEmpty()
                && ShulkerSupplyGameTests.contents(ender.getItem(0)).get(0).getCount() == 5 && ender.getItem(1).getCount() == 4,
                "The native live panel did not run a bulk shulker deposit and normal loose Quick-stack");
        test.assertTrue(!EnderPocketQuickStack.includesHands(p), "Bulk Quick-stack scope leaked beyond the request");
        test.succeed();
    }

    @SuppressWarnings("unchecked")
    private static void setPanelAttachment(ServerPlayer player, Class<?> attachments, String field) throws ReflectiveOperationException {
        ((AttachmentTarget) player).setAttached((AttachmentType<Boolean>) attachments.getField(field).get(null), true);
    }
    @GameTest public void shortBuilderDepositCannotUseHotbarFamilyVariants(GameTestHelper test) {
        var p = player(test); p.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE_STAIRS, 10));
        p.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE_SLAB, 20));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
        test.assertTrue(Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId)
                && p.getMainHandItem().getCount() == 10 && p.getInventory().getItem(9).isEmpty()
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 11, "Short family dump borrowed from hotbar");
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId), "Short coercion consumed hotbar-only material");
        test.assertTrue(fill(p) && p.getMainHandItem().isEmpty()
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 21, "Completed hold did not include hotbar coercion");
        test.succeed();
    }

    @GameTest public void sidePanelQuickStackRespectsEnderAccessAndMainInventoryScope(GameTestHelper test) {
        var p = player(test);
        var settings = Blockwheel.BUILDERS.settings(p).withFeature(Feature.EXPERIMENTAL_WOOD, true);
        Blockwheel.BUILDERS.configure(p, settings.withFeature(Feature.ENDER_ACCESS, false));
        var inventory = p.getInventory();
        var ender = p.getEnderChestInventory();
        var template = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1), new ItemStack(Items.ENDER_CHEST));
        var carried = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1));
        ender.setItem(0, template.copy());
        inventory.setItem(0, new ItemStack(Items.COBBLESTONE, 5));
        inventory.setItem(9, new ItemStack(Items.COBBLESTONE_SLAB, 6));
        inventory.setItem(10, new ItemStack(Items.ENDER_CHEST));
        inventory.setItem(11, carried.copy());
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 7));

        test.assertTrue(!Blockwheel.BUILDERS.quickStackTemplates(p, true, true)
                && ItemStack.matches(inventory.getItem(11), carried) && ItemStack.matches(ender.getItem(0), template),
                "Side-panel Quick-stack bypassed remote access via carried templates");
        Blockwheel.BUILDERS.configure(p, settings.withFeature(Feature.ENDER_ACCESS, true));
        boolean allowed = Blockwheel.BUILDERS.enderAllowed();
        try {
            Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(false));
            test.assertTrue(!Blockwheel.BUILDERS.quickStackTemplates(p, true, true), "Side-panel Quick-stack bypassed server policy");
            Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(true));
            p.containerMenu.setCarried(new ItemStack(Items.DIRT));
            test.assertTrue(!Blockwheel.BUILDERS.quickStackTemplates(p, true, true), "Side-panel Quick-stack ignored the carried cursor item");
            p.containerMenu.setCarried(ItemStack.EMPTY);
            test.assertTrue(Blockwheel.BUILDERS.quickStackTemplates(p, true, false), "Short Quick-stack missed a compatible main-inventory source");
            var contents = ShulkerSupplyGameTests.contents(ender.getItem(0));
            test.assertTrue(contents.get(0).getCount() == 4 && contents.get(1).getCount() == 1
                    && inventory.getItem(9).isEmpty() && inventory.getItem(10).is(Items.ENDER_CHEST)
                    && inventory.getItem(0).getCount() == 5 && p.getOffhandItem().getCount() == 7
                    && ItemStack.matches(inventory.getItem(11), carried), "Side-panel Quick-stack spent protected items or used the wrong destination");
            inventory.setItem(8, new ItemStack(Items.COBBLESTONE_STAIRS, 2));
            test.assertTrue(Blockwheel.BUILDERS.quickStackTemplates(p, true, true)
                    && inventory.getItem(0).isEmpty() && inventory.getItem(8).isEmpty() && p.getOffhandItem().isEmpty()
                    && inventory.getItem(10).is(Items.ENDER_CHEST) && ItemStack.matches(inventory.getItem(11), carried)
                    && ShulkerSupplyGameTests.contents(ender.getItem(0)).get(0).getCount() == 18,
                    "Held Quick-stack did not include both held slots and the rest of the hotbar without spending protected items");
            test.assertTrue(Blockwheel.BUILDERS.quickStackTemplates(p, false, false) && inventory.getItem(10).isEmpty()
                    && ShulkerSupplyGameTests.contents(ender.getItem(0)).get(1).getCount() == 2,
                    "Side-panel Quick-stack applied the carry rule when disabled");
        } finally { Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(allowed)); }
        test.succeed();
    }
    @GameTest public void shortExperimentalLogPackingUsesOnlyMainSources(GameTestHelper test) {
        var p = player(test); Blockwheel.BUILDERS.configure(p, Blockwheel.BUILDERS.settings(p).withFeature(Feature.EXPERIMENTAL_WOOD, true));
        p.getInventory().setItem(0, new ItemStack(Items.OAK_STAIRS, 24)); p.getInventory().setItem(9, new ItemStack(Items.OAK_STAIRS, 25));
        p.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.OAK_LOG, 12)));
        test.assertTrue(Blockwheel.BUILDERS.fillTemplates(p, p.containerMenu.containerId)
                && p.getMainHandItem().getCount() == 24 && p.getInventory().getItem(9).getCount() == 1
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 18, "Short log packing crossed the hotbar boundary");
        test.assertTrue(fill(p) && p.getInventory().countItem(Items.OAK_STAIRS) == 1
                && ShulkerSupplyGameTests.contents(p.getEnderChestInventory().getItem(0)).get(0).getCount() == 24, "Held log packing lost its incomplete main remainder");
        test.succeed();
    }
    private void metadata(GameTestHelper test, ItemStack before, ItemStack after) {
        var first = before.copy(); var second = after.copy(); first.remove(DataComponents.CONTAINER); second.remove(DataComponents.CONTAINER);
        test.assertTrue(ItemStack.matches(first, second), "Deposit changed outer name/color/metadata");
    }

    @GameTest public void builderModeConvertsHotbarStairsIntoExistingFullBlockTemplates(GameTestHelper test) {
        var player = player(test); var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1), ItemStack.EMPTY);
        player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE_STAIRS, 64)); player.getEnderChestInventory().setItem(0, original.copy());
        test.assertTrue(fill(player) && player.getMainHandItem().is(Items.COBBLESTONE_STAIRS) && player.getMainHandItem().getCount() == 1
                && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(0).getCount() == 64
                && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(1).isEmpty(), "Builder fill ignored a hotbar family variant or its capacity");
        metadata(test, original, player.getEnderChestInventory().getItem(0)); test.succeed();
    }

    @GameTest public void builderOffKeepsFamilyVariantsUnchangedDuringTemplateFill(GameTestHelper test) {
        var player = player(test); Blockwheel.BUILDERS.configure(player, BuilderSettings.defaults());
        var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1));
        player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE_STAIRS, 32)); player.getEnderChestInventory().setItem(0, original.copy());
        test.assertTrue(!fill(player) && player.getMainHandItem().is(Items.COBBLESTONE_STAIRS) && player.getMainHandItem().getCount() == 32
                && ItemStack.matches(original, player.getEnderChestInventory().getItem(0)), "Exact-only mode converted a family variant"); test.succeed();
    }

    @GameTest public void builderFillCombinesOddSlabSourcesWithoutLosingPhysicalRemainders(GameTestHelper test) {
        var player = player(test); player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE_SLAB, 31));
        player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE_SLAB, 2));
        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
        test.assertTrue(fill(player) && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(0).getCount() == 17
                && player.getInventory().countItem(Items.COBBLESTONE_SLAB) == 1, "Odd slab conversion did not conserve exact units"); test.succeed();
    }

    @GameTest public void builderFillUsesExactTemplateItemsBeforeConvertingForOtherSlots(GameTestHelper test) {
        var player = player(test); player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE_STAIRS, 64));
        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1), new ItemStack(Items.COBBLESTONE_STAIRS, 1)));
        test.assertTrue(fill(player), "Mixed templates did not accept supply");
        var contents = ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0));
        test.assertTrue(contents.get(0).getCount() == 2 && contents.get(1).getCount() == 64 && player.getMainHandItem().isEmpty(), "Coercion stole exact supply from a matching template"); test.succeed();
    }

    @GameTest public void builderFillDoesNotConvertCustomizedInputsOrPopulateUnnamedOrEmptySlots(GameTestHelper test) {
        var player = player(test); var custom = new ItemStack(Items.COBBLESTONE_STAIRS, 10); custom.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
        var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1), ItemStack.EMPTY);
        var unnamed = ShulkerSupplyGameTests.box(false, new ItemStack(Items.COBBLESTONE, 1));
        player.getInventory().setItem(0, custom.copy()); player.getEnderChestInventory().setItem(0, original.copy()); player.getEnderChestInventory().setItem(1, unnamed.copy());
        test.assertTrue(!fill(player) && ItemStack.matches(custom, player.getMainHandItem())
                && ItemStack.matches(original, player.getEnderChestInventory().getItem(0)) && ItemStack.matches(unnamed, player.getEnderChestInventory().getItem(1)),
                "Coercion stripped components or widened destination eligibility"); test.succeed();
    }

    @GameTest public void builderFillReturnsPhysicalModdedChangeAndRejectsUnstorableChange(GameTestHelper test) {
        var player = player(test); player.getInventory().setItem(0, new ItemStack(BuilderTestContent.FLOOR, 1));
        var original = ShulkerSupplyGameTests.box(true, new ItemStack(BuilderTestContent.BASE, 1)); player.getEnderChestInventory().setItem(0, original.copy());
        test.assertTrue(fill(player) && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(0).getCount() == 2
                && player.getInventory().countItem(BuilderTestContent.SLAB) == 1, "Three-unit form did not return exact physical change");
        player.getInventory().clearContent(); player.getInventory().setItem(0, new ItemStack(BuilderTestContent.FLOOR, 1));
        for (int slot = 9; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        player.getEnderChestInventory().setItem(0, original.copy());
        test.assertTrue(!fill(player) && player.getMainHandItem().is(BuilderTestContent.FLOOR)
                && ItemStack.matches(original, player.getEnderChestInventory().getItem(0)), "Unstorable fractional change partially withdrew a source"); test.succeed();
    }

    @GameTest public void fillsOccupiedNamedSlotsInPlaceIncludingDuplicateItemTypes(GameTestHelper test) {
        var player = player(test);
        var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 60), ItemStack.EMPTY,
                new ItemStack(Items.COBBLESTONE, 1), new ItemStack(Items.DIAMOND, 3));
        player.getEnderChestInventory().setItem(0, original.copy()); player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 20));
        test.assertTrue(fill(player), "Named templates did not accept matching material");
        var contents = ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0));
        test.assertTrue(contents.get(0).getCount() == 64 && contents.get(1).isEmpty() && contents.get(2).getCount() == 17
                && contents.get(3).getCount() == 3 && player.getInventory().getItem(9).isEmpty(), "Named layout was changed or material was lost");
        metadata(test, original, player.getEnderChestInventory().getItem(0)); test.succeed();
    }

    @GameTest public void ignoresUnnamedBoxesEmptySlotsLooseEnderItemsAndOtherShapes(GameTestHelper test) {
        var player = player(test); Blockwheel.BUILDERS.configure(player, BuilderSettings.defaults()); var unnamed = ShulkerSupplyGameTests.box(false, new ItemStack(Items.COBBLESTONE, 1));
        var named = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE_STAIRS, 1));
        player.getEnderChestInventory().setItem(0, unnamed.copy()); player.getEnderChestInventory().setItem(1, named.copy());
        player.getEnderChestInventory().setItem(2, new ItemStack(Items.COBBLESTONE, 1));
        player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 64));
        test.assertTrue(!fill(player) && player.getInventory().getItem(9).getCount() == 64
                && ItemStack.matches(unnamed, player.getEnderChestInventory().getItem(0))
                && ItemStack.matches(named, player.getEnderChestInventory().getItem(1))
                && player.getEnderChestInventory().getItem(2).getCount() == 1, "Dump filled empty/unnamed storage or converted shapes"); test.succeed();
    }

    @GameTest public void exactComponentsAndActualSmallStackLimitsPreserveLeftovers(GameTestHelper test) {
        var player = player(test); var renamed = new ItemStack(Items.COBBLESTONE, 1); renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Template"));
        var wrong = renamed.copyWithCount(5); wrong.set(DataComponents.CUSTOM_NAME, Component.literal("Other"));
        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, renamed, new ItemStack(Items.SNOWBALL, 14)));
        player.getInventory().setItem(9, renamed.copyWithCount(5)); player.getInventory().setItem(10, wrong.copy());
        player.getInventory().setItem(11, new ItemStack(Items.SNOWBALL, 10));
        test.assertTrue(fill(player), "Exact component template was not fillable");
        var contents = ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0));
        test.assertTrue(ItemStack.matches(contents.get(0), renamed.copyWithCount(6)) && contents.get(1).getCount() == 16
                && ItemStack.matches(wrong, player.getInventory().getItem(10)) && player.getInventory().getItem(11).getCount() == 8,
                "Components, smaller stack limit or unmatched leftovers were lost"); test.succeed();
    }

    @GameTest public void mainInventoryPrecedesHotbarThenOffhandAndCursorIsExcluded(GameTestHelper test) {
        var player = player(test); player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 60)));
        player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 10)); player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 2));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 20));
        test.assertTrue(fill(player) && player.getInventory().getItem(9).isEmpty() && player.getMainHandItem().getCount() == 8
                && player.getOffhandItem().getCount() == 20, "Dump source domains or main-first priority changed");
        player.inventoryMenu.setCarried(new ItemStack(Items.DIAMOND));
        test.assertTrue(!fill(player) && player.inventoryMenu.getCarried().is(Items.DIAMOND), "Dump mutated a cursor transaction"); test.succeed();
    }

    @GameTest public void fullTemplatesLeaveAllRemainingInventoryUntouched(GameTestHelper test) {
        var player = player(test); var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 64));
        player.getEnderChestInventory().setItem(0, original.copy()); player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 64));
        test.assertTrue(!fill(player) && player.getInventory().getItem(9).getCount() == 64
                && ItemStack.matches(original, player.getEnderChestInventory().getItem(0)), "Full template consumed input"); test.succeed();
    }

    @GameTest public void staleSourceOrTargetRejectsTheWholeDeposit(GameTestHelper test) {
        var player = player(test); var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1));
        player.getEnderChestInventory().setItem(0, original.copy()); player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 10));
        var plan = TemplateDeposit.plan(player.getInventory(), player.getEnderChestInventory());
        player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 9));
        test.assertTrue(!plan.transaction().commit() && player.getInventory().getItem(9).getCount() == 9
                && ItemStack.matches(original, player.getEnderChestInventory().getItem(0)), "Stale input partially deposited");
        plan = TemplateDeposit.plan(player.getInventory(), player.getEnderChestInventory());
        var replacement = ShulkerSupplyGameTests.box(false, new ItemStack(Items.COBBLESTONE, 1)); player.getEnderChestInventory().setItem(0, replacement.copy());
        test.assertTrue(!plan.transaction().commit() && player.getInventory().getItem(9).getCount() == 9
                && ItemStack.matches(replacement, player.getEnderChestInventory().getItem(0)), "Stale destination partially deposited"); test.succeed();
    }

    @GameTest public void remoteDepositRespectsPreferencesPolicyAndCurrentMenuId(GameTestHelper test) {
        var player = player(test); var original = ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1));
        player.getEnderChestInventory().setItem(0, original.copy()); player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 5));
        test.assertTrue(!Blockwheel.BUILDERS.fillTemplates(player, player.containerMenu.containerId + 1), "Stale screen ID was accepted");
        Blockwheel.BUILDERS.configure(player, Blockwheel.BUILDERS.settings(player).withFeature(Feature.ENDER_ACCESS, false));
        test.assertTrue(!fill(player), "Disabled player remote access was bypassed");
        Blockwheel.BUILDERS.configure(player, Blockwheel.BUILDERS.settings(player).withFeature(Feature.ENDER_ACCESS, true));
        boolean allowed = Blockwheel.BUILDERS.enderAllowed();
        try {
            Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(false));
            test.assertTrue(!fill(player) && ItemStack.matches(original, player.getEnderChestInventory().getItem(0))
                    && player.getInventory().getItem(9).getCount() == 5, "Remote administrator policy was bypassed");
        } finally { Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(allowed)); }
        test.succeed();
    }

    @GameTest public void openPersonalEnderChestCanFillWithBuilderAndRemoteAccessOff(GameTestHelper test) {
        var player = player(test); Blockwheel.BUILDERS.configure(player, BuilderSettings.defaults());
        player.getInventory().setItem(9, new ItemStack(Items.NETHERRACK, 12));
        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.NETHERRACK, 1)));
        player.containerMenu = ChestMenu.threeRows(7, player.getInventory(), player.getEnderChestInventory());
        boolean allowed = Blockwheel.BUILDERS.enderAllowed();
        try {
            Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(false));
            test.assertTrue(fill(player) && player.getInventory().getItem(9).isEmpty()
                    && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(0).getCount() == 13,
                    "An already open personal ender chest incorrectly required remote/Builder access");
        } finally { Blockwheel.BUILDERS.setPolicy(new BuilderServerConfig(allowed)); }
        test.succeed();
    }

    @GameTest public void explicitRemoteDepositDoesNotRequireAutomaticBuilderOrSupplyEnabled(GameTestHelper test) {
        var player = player(test); Blockwheel.BUILDERS.configure(player, BuilderSettings.defaults());
        player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 3));
        player.getEnderChestInventory().setItem(0, ShulkerSupplyGameTests.box(true, new ItemStack(Items.COBBLESTONE, 1)));
        test.assertTrue(fill(player) && player.getInventory().getItem(9).isEmpty()
                && ShulkerSupplyGameTests.contents(player.getEnderChestInventory().getItem(0)).get(0).getCount() == 4,
                "Explicit storage action incorrectly depended on automatic Builder/Supply mode"); test.succeed();
    }
}
