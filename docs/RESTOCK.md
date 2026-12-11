# Hand restock settings

Open **Mods → Blockwheel → Configure → Restock**, or right-click the Builder icon in inventory and select **Restock**. Join a world running Blockwheel to edit its saved per-player settings.

| Setting | Default | Behavior |
| --- | --- | --- |
| Hand restock | On when Builder Mode is enabled | Refill the affected main hand or offhand after successful use, placement or completed consumption |
| Restock below | 6 | Refill when fewer than this many items remain; 1 means only when empty |
| Add up to | 32 | Maximum additional items per refill, rather than the final stack size |
| Non-blocks from shulkers (Supply page) | On | Permit carried and ender shulkers to refill non-block items when Shulker Supply is enabled |

Both numbers range from 1 to 99. The sliders also support left/right arrow keys in one-item steps. Requests are validated and saved by the server; changes survive world reopen, death and reconnect alongside the existing feature preferences. Older player data receives the new numeric defaults without changing its feature switches.

At the defaults, six remaining items do not trigger a refill. Five remaining items plus sufficient supply become 37. An empty hand receives up to 32 items. If only nine compatible items are available, five become 14. A sixteen-item stack such as snowballs is still capped at sixteen, regardless of the configured refill amount.

Both hands use these settings independently. Placing a block, throwing an item or finishing food in the offhand refills that offhand, including after its last item is consumed. The selected main-hand stack stays in place. The offhand is a refill destination, not a supply source for the other hand; loose hotbar and equipment stacks are not donors.

Refills use the existing ordered source planner, family ratios, named-slot reserves and physical change. Unsafe or unavailable refills leave the inventory unchanged. Drops, intentional slot changes and inventory moves do not trigger them. The quantity setting applies to hand restocking; pickup routing, pick block and manual radial conversions retain their own existing limits.

Matching loose items in main inventory merge into the hand first. The same refill then uses complete conversion batches from the remaining permitted material, up to the additional-quantity and stack limits. For example, one loose dark oak slab plus three supplied logs adds 25 slabs with **Add up to 32**. It consumes the loose slab and leaves the next log whole. Both parts commit together; the refill continues even when the loose item alone would take the hand above the trigger threshold. With no matching loose items, the existing physical-change behavior remains available.

## Buckets

Buckets are included by default when Builder Mode and Hand restock are enabled; ordinary main-inventory supply does not require Shulker Supply or Tweakeroo. After pouring water/lava or placing powder snow or a mob, the hand receives a component-identical filled bucket if one is available. Filling the last empty bucket supplies more empties and stores the collected bucket. Milking, fish capture and completed milk drinking follow the same policy in either hand.

The returned bucket is stored in main inventory in the same transaction as the refill. A donor slot freed by the withdrawal can hold it, including when inventory began full. If no safe storage exists, the original vanilla result stays in hand and no supply is spent or dropped. Other loose hotbar/offhand stacks remain excluded as donors. A bucket that changes type counts as zero of its original item remaining, so even Restock below 1 handles the replacement. Remaining stacks of empty buckets retain the normal exclusive threshold, additional quantity and native 16-item cap.

With Shulker Supply enabled, empty and filled buckets retain access when Non-blocks from shulkers is off. Source gates and named-slot reserves still apply; a single filled bucket in a named shulker slot is protected like any other last template item.

## Litematica Easy Place

With optional Litematica, Hand restock also supplies a missing Easy Place block before placement. A single click waits for the supplied item and resumes placement once while the original target remains valid. Initial acquisition uses **Add up to** and Litematica's pick-slot rules; subsequent placement uses the normal threshold. Both use the same material planner and supply gates. See [Easy Place](LITEMATICA.md).

This initial Easy Place request can also retrieve exact copies from carried bundles, after loose matching main-storage items and before conversion or shulker supplies. Bundle extraction does not require Shulker Supply and remains scoped to Easy Place; ordinary after-use hand restock does not withdraw from bundles.

The radial also reuses material acquisition when its ordinary conversion cannot produce a complete item and Builder Mode is enabled. It can obtain the selected shape from compatible main storage and enabled shulkers, including combining the held source with supplied material. This is an explicit manual action: its cap remains one target stack, independent of the automatic Hand restock toggle, threshold and additional amount. Source permissions, named reserves and physical capacity remain mandatory. Automatic hand restock and Easy Place do not spend the loose held item as a donor.

## Non-block supplies

The **Supply** page contains **Non-blocks from shulkers**, alongside the other source choices. With it off, pearls, rockets and ordinary food cannot be withdrawn automatically from carried or ender shulkers. Eligible copies in ordinary main inventory can still refill the hand. Placeable items retain shulker supplies, including blocks without transformation families, item frames and glow frames, paintings, armor stands, boats/rafts, minecarts, end crystals, spawn eggs, fire charges and filled buckets. These items use building supply even when they have another use. Ordinary signs, beds, rails and redstone were already included as block items.

Placement still follows vanilla consumption rules: returned items are preserved, and interactions that neither consume items nor perform a recognized bucket replacement do not trigger restocking. Modded subclasses of the supported placement types are recognized automatically; data packs can add other world-placement items to the `blockwheel:placeable_items` item tag.

Honeycomb also retains shulker supply with **Non-blocks from shulkers** off. Successfully waxing copper or a sign can refill either hand using the same threshold, amount and named-slot reserves. The `blockwheel:building_supplies` item tag contains honeycomb and lets data packs add other building utilities.

The switch applies only to automatic hand restocking. Explicit pick block and manual named-shulker deposits retain their normal rules. It does not enable Shulker Supply or remote ender access; their existing player/server gates remain required.

## Tweakeroo

Tweakeroo is optional. Blockwheel obtains and converts material on the server itself; it does not call Tweakeroo to fetch stacks or read Tweakeroo's restock item filters, threshold or amount. These Blockwheel settings control supported items in either hand while Builder Mode and Hand restock are active.

If Tweakeroo is installed, a narrow compatibility guard prevents both mods from restocking the same controlled hand, including the offhand. Turning off Builder Mode or Hand restock returns that behavior to Tweakeroo. Its unrelated features and tool handling remain its own. See [Tweakeroo coordination](TWEAKEROO.md).

## Hotkeys

**Toggle Builder Mode** and **Fill named ender shulkers** are both unbound by default under **Options → Controls → Key Binds → Blockwheel**. They are normal gameplay keys and do not execute while typing or navigating screens. Holding either key does not repeat it. For fill, a short release deposits only main-inventory items; holding for 0.6 seconds fires once and includes the hotbar. Releasing a completed hold does nothing.

The toggle uses the same saved, server-confirmed setting as the Builder button. The fill key uses the same validated manual deposit request as the ender button, including the saved Ender Chest Access preference, server permission, empty cursor and named/occupied template rules. Builder Mode controls whether family forms can convert during that deposit; automatic Shulker Supply does not have to be on.
