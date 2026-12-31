# Development and continuous integration

## Fresh checkout and Minecraft targets

Install Git and **JDK 25**, set `JAVA_HOME` to the JDK directory (or add its `bin` directory to PATH), then clone the repository. No system Gradle, Python, optional mod, absolute tool path or pre-existing cache is needed for the normal build/server tests. Initial dependency downloads need internet access to Gradle, Fabric, Maven Central, Mojang and the optional Mod Menu compile API repository.

```sh
git clone https://github.com/matthew-c-lee/blockwheel.git
cd blockwheel
./gradlew build runGameTest releaseArtifacts
./gradlew -Pminecraft_version=26.3 build runGameTest releaseArtifacts
./gradlew -Pminecraft_version=26.4 build runGameTest releaseArtifacts
```

In PowerShell use `.\gradlew.bat` and quote the whole property argument: `'-Pminecraft_version=26.3'`. The wrapper supplies Gradle 9.8.0 and verifies its distribution SHA-256. Its JAR is tracked, and `gradlew` retains its executable bit and LF endings. All targets use Java 25. Minecraft 26.2/26.3 retain Loom 1.17.21; 26.4 uses Loom 1.19.7. The wrapper moves to 9.8.0 because Loom 1.17.21 cannot read 26.4 library metadata and Loom 1.19 requires Gradle 9.8.0.

`gradle.properties` holds `mod_version` and the default `minecraft_version=26.2`. Select another target with `-Pminecraft_version=26.3` or `-Pminecraft_version=26.4`; unsupported targets fail configuration. Dependency profiles live in `gradle/minecraft/<version>.properties`:

| Minecraft | Loader | Fabric API | Mod Menu | Tweakeroo | MaLiLib | Litematica |
| --- | --- | --- | --- | --- | --- | --- |
| 26.2 | 0.19.5 | 0.160.0+26.2 | 20.0.3 | 0.29.5 | 0.29.5 | 0.28.8 |
| 26.3 | 0.19.5 | 0.169.4+26.3 | 21.0.3 | 0.30.2 | 0.30.3 | 0.29.2 |
| 26.4 | 0.20.1 | 0.169.4+26.4 | 22.0.0-rc.3 (beta) | 0.31.3 | 0.31.2 | 0.30.3 |

Optional mod test releases are pinned by immutable Modrinth version IDs. They remain optional and unbundled. All builds share production/test sources, adding only the selected `src/minecraft/<version>/java`, `client` and `gametest` adapters. Fabric metadata uses the shared mod version and bounds Minecraft to the selected drop. See [architecture](ARCHITECTURE.md) for native API differences.

`build` compiles production/client code, creates production/sources archives, and runs JUnit plus Fabric server GameTests through `check`. Listing `runGameTest` alongside `build` does not run it twice in one invocation. `runClientGameTest` is a separate display-dependent suite. Test classes and resources never enter the production archives.

Each target keeps outputs and runtimes under `build/mc<version>/`; switching targets requires no clean. `clean` removes only the selected target's outputs. `releaseArtifacts` stages only production archives and checksums, using Gradle's actual archive outputs:

```text
build/mc26.2/release/blockwheel-1.0.13+mc26.2.jar
build/mc26.2/release/blockwheel-1.0.13+mc26.2-sources.jar
build/mc26.2/release/SHA256SUMS-mc26.2.txt
build/mc26.3/release/blockwheel-1.0.13+mc26.3.jar
build/mc26.3/release/blockwheel-1.0.13+mc26.3-sources.jar
build/mc26.3/release/SHA256SUMS-mc26.3.txt
build/mc26.4/release/blockwheel-1.0.13+mc26.4.jar
build/mc26.4/release/blockwheel-1.0.13+mc26.4-sources.jar
build/mc26.4/release/SHA256SUMS-mc26.4.txt
```

Install the JAR without `-sources` for your Minecraft version, with matching Fabric API. In a bundle directory, use `sha256sum -c SHA256SUMS-mc26.2.txt` (or the other target), or compare `Get-FileHash -Algorithm SHA256 *.jar` in PowerShell. The historical checked-in `release/` directory is not CI input. Generated caches, builds, runtimes and logs are ignored.

## GitHub Actions and releases

The single `.github/workflows/build.yml` runs on pushes, pull requests and manual dispatch. Its `verify` matrix builds **26.2, 26.3 and 26.4** independently on Ubuntu 24.04 with Temurin 25 and the checked-in wrapper:

```sh
./gradlew --no-daemon --console=plain -Pminecraft_version=<target> build runGameTest releaseArtifacts
```

All three matrix entries must pass. Fail-fast is disabled so one target's failure does not hide the other targets' results. Read-only permissions, a 30-minute timeout per build and cancellation of superseded runs are configured. Gradle's action validates wrapper JARs and manages its cache; PR/non-default-branch runs only read it. There is no overlapping Java/Gradle cache.

Successful verification uploads separate **blockwheel-1.0.13+mc26.2**, **blockwheel-1.0.13+mc26.3** and **blockwheel-1.0.13+mc26.4** bundles. Open **Actions → Build and test → successful run → Artifacts**, download/extract the matching bundle, and install the JAR without `-sources`. Reports and logs are separate **blockwheel-verification-mc<target>-<attempt>** artifacts, even on failure. Binaries are retained for 30 days; diagnostics for 14, subject to repository policy.

To publish, increment `mod_version`, review/commit the changes, then push a matching tag:

```sh
git tag v1.0.13
git push origin v1.0.13
```

Tag names must equal `v<mod_version>` in that checkout. A `v*` tag mismatch fails verification. After **all three** verification jobs succeed, one downstream job downloads only their installable bundles, requires all nine expected files and validates all three checksum manifests. It creates **one GitHub release** for that tag, with the three Minecraft JARs, their sources and distinct checksum assets. GitHub generates release notes automatically; no hand-written release description is required. Assets are passed together to `gh release create`, which uploads them before publication. Branch pushes, PRs and ordinary manual dispatches upload Actions artifacts without publishing a release. Existing releases are not overwritten by reruns.

Only the release job has `contents: write`; it uses the automatic `GITHUB_TOKEN`, with no personal publishing token required. Checkout credentials are not persisted. The workflow uses official checkout/setup-java/setup-gradle/upload-artifact actions and [download-artifact v8](https://github.com/actions/download-artifact), plus the runner's [GitHub CLI](https://cli.github.com/manual/gh_release_create). Enable Actions and these actions in repository settings if needed. This does not publish to Modrinth or CurseForge.

## Client and render tests

Client tests are opt-in because they need graphics and take longer. In **Actions → Build and test → Run workflow**, enable **client_tests** and select `baseline`, `modmenu`, `tweakeroo` or `litematica`. The client matrix runs all Minecraft targets with their matching dependency profile. Each 60-minute job uses Xvfb/Mesa, software OpenGL and **1600×1000**, and verifies all 12 vanilla/restored/standard/HD reference captures at GUI scales 2/3/4 with Python/Pillow. Missing frames and assertions fail the job. Screenshots/reports/logs are retained even on failure. Linux runner graphics still require an observed remote run; local Windows checks do not prove that environment.

Use the GitHub Actions workflow for unattended graphical tests so the virtual display has its own pointer. On Windows, a local client run requires an explicit `-PallowDesktopClientTests=true` because the test window can capture and reposition the real pointer. This does not affect normal builds, JUnit or server GameTests.

For intentional local testing with an OpenGL-capable display (add the opt-in above on Windows):

```sh
./gradlew -Pminecraft_version=26.2 runClientGameTest
./gradlew -Pminecraft_version=26.3 runClientGameTest
./gradlew -Pminecraft_version=26.3 runClientGameTest -PtestModMenu=true
./gradlew -Pminecraft_version=26.3 runClientGameTest -PtestTweakeroo=true
./gradlew -Pminecraft_version=26.3 runClientGameTest -PtestLitematica=true
./gradlew -Pminecraft_version=26.3 runClientGameTest -PtestEnderPocketJar=/path/to/enderpocket-26.3.jar
```

Optional profiles can be combined. For Linux, use `LIBGL_ALWAYS_SOFTWARE=true xvfb-run -a -s '-screen 0 1600x1000x24'` before the Gradle command, with Xvfb, xauth and Mesa EGL/GL installed. Screenshots are in `build/mc<version>/run/clientGameTest/screenshots/`. Python 3/Pillow are needed only for the image checks; see the scripts in [README](../README.md#build-and-test). A new client run recreates that target's test runtime; preserve diagnostics first if needed.

On 26.3/26.4, `NativeTestInput` sends Easy Place clicks through the native SDL pre-input callback before Fabric's mouse driver. Fabric suppresses native SDL dispatch during tests, while MaLiLib uses that earlier callback to track hotkeys. A test-only optional mixin exposes the current injected button to MaLiLib's hardware polling. Acquisition and placement still run through Litematica's native handlers and Blockwheel's server transactions. These helpers stay in the GameTest source set.

Client GameTests set `fabric.noGui=true` so Fabric Loader failures remain in the logs instead of opening a blocking desktop error dialog. The Minecraft test window still renders normally. The 26.4 test run explicitly selects OpenGL for the existing Mesa/frame-verification workflow; production uses Minecraft's selected graphics backend. Persistence fixtures compare native serialized item data across world reloads, preserving exact saved item/count/components while avoiding references to obsolete default-component registries.

## Validation in this workspace

Unlike [VERIFICATION.md](VERIFICATION.md), which records the earlier release environment, this section records dated checks in this checkout.

The checks below ran before the version-only bump to **1.0.1**, while the mod metadata still read `1.0.0`. Tests were not rerun for that version bump, as requested.

- `tasks --all`: confirmed `build`, `runGameTest`, `runClientGameTest` and `releaseArtifacts` with wrapper 9.5.1/Loom 1.17.21. `build --dry-run` confirmed the existing server-GameTest dependency; `releaseArtifacts` therefore also runs server verification through `build`.
- `build runGameTest releaseArtifacts`: passed with Temurin JDK 25; **90 JUnit tests**, zero failures/errors, and **225 required server GameTests** passed. Six new server cases cover zero-batch retrieval, reserves/metadata, source priority, settings/server gates, exact-only eligibility, full storage and stale snapshots. Existing successful conversions remain covered.
- Wrapper JAR and distribution SHA-256 values matched Gradle's official checksum endpoints. The Unix wrapper's shell syntax and `./gradlew --version` passed under Git Bash. Its working file has no CR bytes, and the executable bit is recorded in Git.
- `actionlint` 1.7.12: the workflow passed static validation. Remote runner execution is a separate check; no GitHub Actions run is claimed here.

- An isolated source copy with a separate, initially empty Gradle user home downloaded its own Gradle/dependencies; `clean build runGameTest releaseArtifacts` passed with the same **90 JUnit / 225 server tests**. A PowerShell harness initially treated harmless compiler stderr as an exception; rerunning with normal native-process stderr handling completed successfully. No previous environment's cache or script was needed by the project.
- `runClientGameTest`: the full baseline suite passed on Windows/OpenGL at 1600×1000, including the new native zero-preview R-release retrieval. Optional Mod Menu/Tweakeroo profiles and Linux Xvfb/Mesa were not executed locally.
- The workflow's frame-verification shell block was executed under Git Bash against the actual client captures (substituting only the local Python executable): **all 12 vanilla/restored/standard/HD frames passed**, covering GUI scales 2/3/4. Fabric prefixes screenshot filenames with sequence numbers; CI's lookup accepts those prefixes and requires exactly one match. The workflow's metadata block also produced `blockwheel-1.0.0+mc26.2` as expected.
- Both staged JAR checksums verified. Archive inspection found **159 runtime entries / 101 sources entries**, no test mods/fixtures, nested third-party dependencies or Minecraft assets. Runtime `fabric.mod.json` retains `version: 1.0.0` and the original supported dependency minimums.
- No remote Actions run was launched or observed. Commit/push remains the handoff; the first remote run must confirm Ubuntu and action-runtime behavior.

The offhand-restock follow-up compiled production, client and GameTest sources and rebuilt the 1.0.1 release bundle with `compileGametestJava releaseArtifacts -x test -x runGameTest`. Six server regression cases and native client placement/use/eating scenarios were added and compiled. No unit, server or client tests were executed for this follow-up, as requested; the earlier runtime results above do not validate these new paths.

On November 25, 2026, the 1.0.2 update initially compiled production/client, JUnit and GameTest sources, staged the release archives, and resolved the optional Litematica runtime profile without executing tests. Litematica 0.28.8 and MaLiLib 0.29.5 release checksums and relevant bytecode signatures were inspected. After runtime testing was authorized, `build runGameTest` passed with **93 JUnit tests**, zero failures/errors, and **243 required server GameTests**. These include offhand restocking, schematic acquisition, bulk offhand exact/family/log deposits and gate recipe accounting.

`runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` then passed the full client suite on Windows/OpenGL at 1600×1000 with Litematica 0.28.8, MaLiLib 0.29.5 and Tweakeroo 0.29.5 loaded together. Native scenarios exercised offhand placement/use/completed eating, bulk dump holds, fence/gate scrolling and release, and both default and rewritten Easy Place with actual acquisition, placement and restocking. Initial failures identified test-fixture issues: an old assertion expected scrolling over a fence to leave it unchanged, and Litematica reloads configuration on world join. The Easy Place fixture now reapplies its options after joining and uses the upstream default direct-click policy. Focused Easy Place runs and the subsequent full run passed; no production changes were needed during this verification.

The workflow's frame checks passed for **all 12 vanilla/restored/standard/HD captures** at GUI scales 2/3/4. `actionlint` and `git diff --check` passed, and both staged 1.0.2 JAR checksums matched. These are local results; no remote Actions or Linux headless run is claimed.

The **1.0.3** follow-up replaces the repeated Easy Place polling with one native right click and disables Litematica's hold-to-place behavior in the fixture. This reproduced the reported failure against 1.0.2: the hand received seven cobblestone while the target remained air. The fix resumes the native handler once after authoritative inventory synchronization. The regression configures below eight/add seven, so a single click must acquire seven, place one and restock seven, leaving thirteen in hand and six stairs in the named source. Additional scenarios verify that looking toward a different ghost needing the same item, or switching slots during supply, cancels placement without another withdrawal.

The broader experiment also observed an additional placement on a later, already-stocked click in Litematica 0.28.8's experimental `easyPlacePostRewrite` path. This hotfix preserves native local picking; its one-click regression targets the missing-item action and checks the final authoritative count after five further ticks. Litematica defaults to the original path.

`build runGameTest releaseArtifacts` passed for 1.0.3 with **93 JUnit / 243 required server tests**, and the staged production archive reports version 1.0.3 with no test fixtures, nested dependencies or Minecraft assets.

The same invocation's full `runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` suite passed on Windows/OpenGL, including single-click acquisition/placement/restock and target/slot cancellation in both Easy Place paths. All **12 frame checks**, both release checksums, `actionlint` and `git diff --check` passed. No remote Actions run was launched or observed.

On November 26, 2026, **1.0.4** fixes ordinary main-storage normalization after chest withdrawals and classifies placeable decorations, vehicles and other native world-placement items as building supplies. Four new chest scenarios failed before the normalization fix. The final `build runGameTest releaseArtifacts` passed with **93 JUnit tests**, zero failures/errors, and **257 required server GameTests**. New cases cover chest clicks, shift-click merging, completed drags, cursor/physical leftovers, capacity failure, unchanged hotbar/outbound transfers, settings/components, native frame placement, 24 placement-item examples, nine non-placeable examples and a test-only data-pack placement tag.

Focused native client tests with Tweakeroo passed for chest click/shift-click/hotbar transfers and main/offhand normal/glow frame placement from carried/ender shulkers with **Non-blocks from shulkers OFF**. The initial shift-click fixture sent zero modifiers through Fabric's generic mouse helper; it now supplies Shift in the actual 26.2 mouse event. No production input dispatch was changed for this fixture correction.

The full `runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` suite then passed at 1600×1000 on Windows/OpenGL, including both Easy Place paths. All **12 frame checks**, both staged release checksums, archive exclusions, `actionlint` and `git diff --check` passed. The production placement tag is empty; its debug-stick fixture stays in the test source set. No remote Actions run was launched for this update.

On November 29, 2026, **1.0.5** extends only the zero-output radial fallback to the shared hand-supply acquisition planner. Six new scenarios reproduced the old exact-target-only failure. Compatible main storage and enabled shulkers can now supply the selected shape, and the explicit manual action can combine its held source with those donors. Existing exact targets retain priority. Automatic hand and schematic supply retain their exclusion of loose held donors; ordinary successful radial conversions keep their prior source rules.

`build runGameTest releaseArtifacts runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` passed with **93 JUnit tests**, zero failures/errors, and **271 required server GameTests**, followed by the full native client suite at 1600×1000 on Windows/OpenGL. Added server cases cover planks/logs, held-plus-boxed slabs, access/source gates, reserves/metadata, physical change, full storage, stale hand/box snapshots, main-only fallback, 64-target and native 16-sign caps, unchanged successful conversions and automatic-supply isolation. Existing exact-only restriction fixtures were updated to the newly requested behavior. Four native R-release cases verify zero local previews with boxed planks, boxed logs, a held-plus-boxed slab batch, and main-only supply with Shulker Supply off.

All **12 UI frame checks**, both staged 1.0.5 JAR checksums, runtime archive exclusions, `actionlint` and `git diff --check` passed. No new dependency was added and no remote Actions run was launched for this update.

On November 30, 2026, **1.0.6** adds server-selected offhand radial conversions when the main hand is empty or holds a non-block, plus honeycomb building supply after successful waxing. `build runGameTest releaseArtifacts runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` completed successfully with **93 JUnit tests**, zero failures/errors, and **284 required server GameTests**. New server cases cover main-hand priority, unchanged tool components, bounded offhand payloads, stale/replayed requests, selected-slot and both-hand binding, physical fractions, output caps, Builder consolidation, supplied batches, atomic capacity failure and native copper/sign waxing with non-block shulker access disabled.

The focused native client run with Tweakeroo and the full compatibility suite passed on Windows/OpenGL at 1600×1000. Native R input covers a tool or empty main hand, main-block priority, cancellation after hand/slot changes, physical leftovers and a supplied offhand trapdoor batch. Native right clicks wax copper and refill honeycomb in both hands from carried/ender named boxes. Both existing Easy Place paths also passed. All **12 UI frame checks**, both release checksums, archive exclusions, `actionlint` and `git diff --check` passed; the production building-supply tag contains honeycomb and excludes test fixtures. No dependency changed or remote Actions run was launched.

On December 4, 2026, **1.0.7** stages matching loose main-storage copies before completing a hand refill with exact supplied batches. One loose dark oak slab plus three logs adds 25 slabs within the configured 32-item limit, without recreating the loose slab as physical change. Three new server regressions failed before the fix. `build runGameTest releaseArtifacts` then passed with **93 JUnit tests**, zero failures/errors, and **291 required server GameTests**. Coverage includes both hands, carried/ender and named/unnamed sources, reserves/metadata, combined source tiers, quantity/native capacity, restricted supplies, unchanged boxed-only physical change and stale all-or-nothing commits.

The full `runClientGameTest -PtestLitematica=true -PtestTweakeroo=true` suite passed on Windows/OpenGL at 1600×1000, including the new native right-click offhand slab placement: six held slabs become five after placement, then thirty after the combined refill, with the loose slab consumed, three boxed logs spent and the named pickaxe unchanged. An initial chest test failure sampled the server while the second click was still pending (stairs remained on the cursor); the test now uses Fabric's serverbound-packet synchronization before its unchanged authoritative assertion. Both Easy Place paths, all **12 UI frame checks**, both 1.0.7 release checksums, archive exclusions and `git diff --check` passed. No dependency changed or remote Actions run was launched.

The December 4, 2026 **1.0.8** follow-up adds exact carried-bundle withdrawal only to schematic hand supply. `build runGameTest releaseArtifacts` passed with **93 JUnit tests**, zero failures/errors, and **300 required server GameTests**. New cases cover exact/loose priority, a partial bundle combined with family conversion, component matching, names/order/selection, held-bundle displacement, blocked capacity, stale bundle/hand snapshots, Builder/Restock gates, excluded remote/offhand/nested sources, native stack limits and unchanged ordinary-restock donors. Initial cases failed against the earlier implementation; an overweight-bundle fixture needed an unselected constructor because vanilla rejects its invalid stack when creating a mutable selected view.

The focused `LitematicaClientTests` run with both `-PtestLitematica=true -PtestTweakeroo=true` passed on Windows/OpenGL at 1600×1000. Both native Easy Place paths cover single-click bundle-only placement with Shulker Supply off, loose exact copies before bundled ones, conversion around a locked bundle, bundled netherrack without a family, a carried hotbar bundle, retained metadata/selection and target/slot cancellation during bundled supply. An initial native assertion expected physical change in the next slot; the planner correctly reused the newly emptied source slot, and the fixture now checks that actual destination. Both staged 1.0.8 checksums, archive exclusions and `git diff --check` passed. The full client/render suite was not rerun for this follow-up; its prior 1.0.7 results remain recorded separately. No dependency changed or remote run was launched.

On December 11, 2026, **1.0.9** adds default bucket restocking in either hand, including vanilla replacement buckets, native milking/fish capture and completed milk use. Nine new server regressions reproduced the earlier failures. `build runGameTest releaseArtifacts` passed with **93 JUnit tests**, zero failures/errors, and **310 required server GameTests**. The server cases cover native water/lava/powder placement, filling, milking/fish capture, empty-bucket thresholds/quantity, milk/mob bucket returns, capacity with freed donor slots, blocked remote returns, exact named reserves, source exclusions, unrelated returns, stale plans and disabled features.

The bucket client scenario passed without Tweakeroo. The final focused `BucketRestockClientTests` and existing `RestockClientTests` then passed with actual Tweakeroo 0.29.5 on Windows/OpenGL at 1600×1000. They exercise real main/offhand clicks for fluids, powder snow, filling and cow milking, completed milk drinking, unchanged named tools, stale-reference suppression, integrated-server callback ownership and native Tweakeroo handoff when Blockwheel restock is disabled. Native tests exposed two issues fixed in production: menu deltas omitted a refilled powder-snow hand that matched its old snapshot, and Tweakeroo's consumption callback also ran on the integrated-server player. Bucket refills now explicitly synchronize their final native slot, and bucket ownership suppresses that competing server callback.

The final archive was refreshed with `releaseArtifacts -x test -x runGameTest` after those checks and the last tooltip/client compatibility changes. Both 1.0.9 checksums, archive exclusions, final metadata/mixin/tooltip checks and `git diff --check` passed. The full client/render suite was not rerun for this update. No dependency changed or remote run was launched.

On December 17, 2026, **1.0.10** was built separately for **Minecraft 26.2 and 26.3**, preserving Java 25, wrapper 9.5.1, Loom 1.17.21 and the 26.2 dependency baseline. Each target passed `build runGameTest releaseArtifacts runClientGameTest -PtestLitematica=true -PtestTweakeroo=true -PtestModMenu=true`: **94 JUnit tests**, zero failures/errors, **311 required server GameTests**, and the full native client suite on Windows/OpenGL at 1600×1000. Both default and rewritten Easy Place passed with single native clicks, bundle/remote acquisition, placement, restocking and target/slot cancellation. The existing native inventory, bucket, offhand, Mod Menu, pick, wood and radial scenarios passed with the matching optional mod releases from the profile table.

The shared metadata tests now reject the other Minecraft drop, and a new native server case verifies manual leftover entities, pickup delay and vanilla drop statistics. The 26.3 port preserves native stripping exclusions through the block-transformer registry, handles nullable rule-provider fallbacks, and uses native mouse constants and the updated tracked-drop signature. The Easy Place fixture adapts Fabric's suppressed SDL dispatch and MaLiLib's hardware polling without calling placement handlers directly.

The workflow's captured-frame shell block passed **all 12 vanilla/restored/standard/HD checks per target**, covering GUI scales 2/3/4. Both runtime and sources checksums, Java class version, selected adapters, Fabric Minecraft/API requirements and archive exclusions passed inspection; test fixtures, Minecraft assets and bundled optional mods were absent. The release-validation shell block accepted all six merged assets and both checksum manifests. Matching-tag metadata succeeded and a mismatched tag failed. `actionlint` and `git diff --check` passed. These are local results; no remote Actions run or GitHub release was launched. Changes remain ready to review and commit, with a matching `v1.0.10` tag configured to publish both builds after CI succeeds.

On December 30, 2026, **1.0.11** adds **Minecraft 26.4** and retains separate 26.2/26.3 builds. Loom 1.17.21 failed to parse 26.4's library metadata; the 26.4 profile therefore uses Loom 1.19.7, whose published plugin variant requires Gradle 9.8.0. The wrapper was upgraded to 9.8.0 while retaining Java 25 and the older targets' Loom/Loader/API baselines. Both the wrapper JAR and distribution use verified official Gradle checksums; `gradlew` retains LF endings and Git's executable bit.

All three targets passed **94 JUnit tests** with zero failures/errors and **311 required server GameTests**. Each target also passed the full **18-entrypoint native client suite**, with its pinned Mod Menu, Tweakeroo, MaLiLib and Litematica profiles, on Windows/OpenGL at 1600×1000. Both Easy Place paths, bucket and item-frame restocking, offhand transformations, inventory controls, world persistence, dedicated reconnect, wood, pick and sign scenarios passed. The workflow's image-check block passed **12 captured-frame checks per target** at GUI scales 2/3/4, including standard and HD resource packs.

The 26.4 client port adapts screen/button extraction, GUI pipelines, texture resources, sound holders, visibility and the relocated recipe-book narrow-width state. Native server tests caught the new optional transformer sound type before release. A client startup failure exposed an invalid helper method in an accessor interface; the final 26.4 JAR was checked to contain only the valid recipe-book field accessor, with the helper in `ClientGui`. Persistence assertions now compare native serialized stacks across registry reloads; exact saved container contents and metadata passed world reopen and dedicated reconnect.

The final 26.4 bundle was refreshed with `releaseArtifacts -x test -x runGameTest` after the successful server/unit and full client runs. Both older targets then passed `build runGameTest releaseArtifacts runClientGameTest -PtestLitematica=true -PtestTweakeroo=true -PtestModMenu=true` using the new wrapper and shared GUI adapters. All six JAR checksums, Minecraft/Loader/API requirements, Java 25 class version, selected adapters and archive exclusions passed; test fixtures, Minecraft assets and bundled optional mods were absent. The CI release validator accepted **nine assets** and all three checksum manifests. Metadata checks accepted `v1.0.11` for every target and rejected a mismatched tag; workflow lint and diff checks passed. No remote Actions run or GitHub release was launched. The pre-existing untracked `bin/` directory was left untouched.
