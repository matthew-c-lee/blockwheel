# Changelog

## 1.0.13 — Hold Quick-stack

- Hold Explorer's Ender Chest's inventory Quick-stack button for 0.6 seconds to include the hotbar and offhand when filling named ender shulkers. A tap remains main-inventory only. A completed hold fires once and does not repeat on release.

## 1.0.12 — Side-panel Quick-stack

- Explorer's Ender Chest's Quick-stack button in the player inventory also fills existing stacks inside named ender shulkers. It honors Blockwheel's remote access rules and leaves the hotbar, offhand, and any ender chest item required by the panel alone. Loose Quick-stack still runs afterward.

## 1.0.11 — Minecraft 26.4

- Add a Minecraft 26.4 build alongside 26.2 and 26.3, with matching Fabric API and optional Mod Menu, Tweakeroo, MaLiLib and Litematica profiles.
- Adapt screen/button extraction, native GUI pipelines, atlas textures, recipe-book visibility and UI sounds while sharing layouts, input and inventory policies. Preserve native stripping exclusions with optional transformer sounds.
- Upgrade the shared Gradle wrapper to 9.8.0 for 26.4's Loom 1.19.7 requirement; retain Loom 1.17.21 and existing dependency baselines for older targets. CI now verifies and publishes all three builds in one tagged release.

## 1.0.10 — Minecraft 26.2 and 26.3

- Build either Minecraft target from the same checkout with `-Pminecraft_version=26.2` or `26.3`. Pin each target's dependencies and separate compiled outputs, test runtimes and release bundles.
- Adapt native container, item-drop, stripping, rendering and keyboard/mouse APIs for 26.3 while sharing conversion and inventory policies. Select matching optional Mod Menu, Tweakeroo, MaLiLib and Litematica test releases.
- Verify both builds in GitHub Actions. A matching `v<mod_version>` tag publishes one GitHub release with both Minecraft JARs, sources and separate checksums, using generated release notes.

## 1.0.9 — Default bucket restock

- Restock buckets in either hand with Builder Mode and Hand restock enabled, without requiring Shulker Supply. Pouring replaces the spent bucket with a matching filled one; filling the last bucket replaces it with more empties. Support water, lava, powder snow, milk and mob buckets, including milking and fish capture.
- Preserve the bucket vanilla returns in main storage, atomically with the refill. Reuse a freed donor slot when possible; keep vanilla's result if it cannot fit. Retain exact component matching, source gates, named-shulker reserves, thresholds and stack limits.
- Treat empty and milk buckets as building supplies for the non-block shulker preference, and coordinate optional Tweakeroo bucket restocking even when Shulker Supply is off.

## 1.0.8 — Easy Place bundle supply

- Let Easy Place retrieve exact requested blocks from carried bundles through the server's atomic hand-supply request. Use loose exact copies first, then bundled copies, then the existing compatible material and enabled shulker supplies.
- Prevent a matching bundle from blocking main-storage picking or family conversion. Preserve bundle metadata, content order and unrelated item selection, including when the source bundle occupies the selected hotbar slot.
- Keep bundle access limited to Easy Place with Builder Mode and Hand restock enabled. Bundles do not need Shulker Supply; offhand, remote and nested bundles are excluded. Preserve single-click placement, bounded quantities and cancellation when the target or selected slot changes.

## 1.0.7 — Loose-first hand restock

- Merge matching loose main-inventory items before converting more family material during hand restock, then add complete supplied batches in the same transaction. One loose dark oak slab plus three supplied logs now adds 25 slabs within an Add up to 32 limit, clearing the loose slab instead of recreating it as change.
- Keep both hands, actual stack limits, source permissions, protected named slots and stale-inventory validation under the same atomic refill. Refills without loose matching copies retain physical-change handling.

## 1.0.6 — Offhand wheel and honeycomb restock

- Transform a supported offhand block with R when the main hand holds a non-block or is empty. The result stays in the offhand; main-hand blocks retain priority. Both hands and the selected slot are validated before conversion.
- Preserve ordinary conversion limits, physical leftovers, Builder consolidation and supply fallback for offhand transformations, including with Builder Mode disabled for ordinary conversions.
- Restock honeycomb after waxing copper or signs in either hand even with Non-blocks from shulkers off. Keep supply permissions, quantities and named-slot reserves; data packs can extend the `blockwheel:building_supplies` tag.

## 1.0.5 — Radial supply fallback

- When an ordinary radial conversion cannot produce one complete target, Builder Mode now tries the shared Hand restock acquisition planner. Compatible main-storage material and enabled carried/ender shulkers can supply the selected shape even when it is not already crafted.
- Let the held source complete a short supplied batch: one held slab and five supplied slabs can make a trapdoor. Existing exact targets retain priority; automatic restock and Easy Place still exclude loose held material as donors.
- Preserve the radial's one-stack limit, named reserves, source/access rules and atomic storage of unspent held material and physical change. Successful ordinary conversions do not withdraw extra boxed material.

## 1.0.4 — Chest normalization and placeable supplies

- Normalize eligible variants withdrawn from chests and placed in non-hotbar inventory while Builder Mode and storage normalization are enabled. Normal clicks and completed drags keep the chosen destinations; shift-clicks merge existing base stacks first. Preserve cursor material, physical fractions, capacity limits and untouched chest/hotbar contents.
- Keep shulker restocking available for placeable decorations and world objects when Non-blocks from shulkers is off: frames, paintings, armor stands, boats/rafts, minecarts, end crystals, spawn eggs, fire charges and filled buckets. Food, pearls, rockets and other non-placeables still follow the switch.
- Allow data packs to identify additional modded placement items with the `blockwheel:placeable_items` item tag.

## 1.0.3 — Easy Place single-click hotfix

- Finish the original Easy Place click after a missing item arrives from supply. Resume Litematica once with the server-confirmed hand stack, including when the activation button has already been released and hold-to-place is disabled.
- Cancel delayed placement if the original target, selected slot, world, settings or inventory context changes. Keep native placement checks, orientation and duplicate-placement protection.
- Replace repeated Easy Place calls in the integration fixture with single native right clicks, and cover cancellation after target or slot changes.

## 1.0.2 — Easy Place, bulk deposits and fence gates

- Let Litematica Easy Place request missing building items through Hand restock, using the configured refill amount, compatible family material and enabled carried/ender shulker supplies. Litematica keeps its own pick slots and placement behavior; all inventory changes remain server-authoritative.
- Include the offhand after main inventory and hotbar in a completed 0.6-second dump hold. Short presses remain main-inventory only. Exact matching, Builder family conversion and experimental log packing share this scope.
- Scroll over the fence option to switch between fence and fence gate in the same wheel position. One gate is worth two planks, ignoring sticks; gates join their plank families and share ordinary conservation and stack limits.
- Add an optional Litematica 0.28.8 / MaLiLib 0.29.5 client profile without bundling or requiring either mod.

## 1.0.1 — Hotfix

- Fix automatic restocking after offhand placement, item use and completed eating, including the last item. Both hands use the same refill settings, supply permissions and named reserves without spending the other hand's loose items.
- When a radial conversion cannot make one complete target, enabled Shulker Supply can retrieve existing exact targets from eligible carried or ender-chest shulkers. Two held planks can retrieve stored logs while both planks move into main inventory outside the hotbar.
- Preserve named-box reserves and metadata, respect supply/ender permissions, and leave everything unchanged if the displaced stack cannot fit. Successful conversions retain their existing behavior.
- Include the Minecraft version in build filenames and provide production/sources JARs with SHA-256 checksums through GitHub Actions.

## 1.0.0 — Initial public release

- Hold R, move toward a shape and release to transform compatible building blocks. Fixed directions, a neutral cancel area and Minecraft hotbar styling keep the wheel compact and predictable. Highlighted borders retain all three colored bands through the bottom corners. Resource-pack frame sampling separates outline/padding from the bevel while retaining vanilla's appearance.
- Convert between full blocks, stairs, slabs, walls and fences. Ordinary wooden signs cost two planks each, ignoring sticks, and occupy bottom-left. Optional wooden trapdoors retain their vanilla plank ratio.
- Keep output to one native stack in hand, preserve exact physical leftovers, and safely route inventory overflow. Signs use their native 16-item limit.
- Enable optional Builder Mode for pickup routing, storage normalization, hand restock, family-aware pick block and radial material consolidation. The wheel remains usable by itself.
- Optionally use carried and personal ender-chest shulkers, with one item protected in every occupied named template slot. Short-release refill uses main inventory; a 600 ms hold includes the hotbar exactly once, with button progress feedback.
- Configure pick fallbacks through a searchable visual editor, including log/wood, anvil and copper defaults. Configure gameplay and interface features through the built-in screen or optional Mod Menu.
- Optionally extend wood families with unstripped logs and wood. Exact integer accounting and slot-aware compaction prefer logs and secondary planks without increasing clutter. Stripped variants, shelves and hanging signs remain outside this family system.
- Discover compatible modded forms from data, tags and recipes. Shape definitions can scope inferred bases through `base_tags`; overrides support unusual relationships.

Targets Minecraft Java Edition 26.2, Fabric Loader 0.19.5+, Fabric API 0.160.0+26.2 and Java 25. Mod Menu and Tweakeroo are optional and are not bundled. See [release verification](docs/VERIFICATION.md) for executed checks and practical limits.
