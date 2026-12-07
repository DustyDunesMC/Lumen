# Porting MC GUI 0.9.0 to Minestom

Lumen starts from an unmodified copy of MC GUI 0.9.0 (commit `550c208`), a Spigot, Paper and Folia plugin. This file
lists every upstream file, what happens to it in Lumen, and why. Each phase of the port updates the rows it touches.
When the port is done, the file stays as the record of what Lumen kept, changed and dropped.

The verbs mean:

- **keep**: the file stays where it is, unchanged.
- **move**: the file moves to another module or package and behaves as before. Only its package, its imports and the
  smallest edits it needs to compile without Bukkit change.
- **rewrite**: Lumen keeps the behavior and writes the code again for Minestom.
- **drop**: the file goes, for the reason given.

The base package `ai.resourcepack.ui` becomes `net.dustydunes.lumen`. Upstream source files have no per-file copyright
header. The copyright notice is in `NOTICE.md`, which stays unchanged.

## Modules

| Module | Artifact | What | Depends on |
|---|---|---|---|
| `core/` | `lumen-core` | The HTML and CSS renderer, `Canvas`, the palette and map color encodings, the CPU pool, pointers, the shaders, the pack builder and the HTTP pack server | jsoup, JSVG. No Minestom |
| `minestom/` | `lumen-minestom` | `Lumen` (the API), walls, views, input, the map sender, sessions, page features, events and pack delivery | `lumen-core`, and Minestom as `compileOnly` because the host brings it |
| `scripts/` | `lumen-scripts` | The JavaScript canvas engine (Rhino and Babel) | `lumen-core`, Rhino |
| `examples/` | not published | A runnable Minestom demo server and the example pages | `lumen-minestom`, `lumen-scripts`, Minestom, Logback |

Lumen builds against `net.minestom:minestom:2026.12.07a-26.3` and the test kit `net.minestom:testing:2026.12.07a-26.3`
from Maven Central. Phases 0 and 1 started on `2026.10.07-26.2`, and phase 2 moved to 26.3 before any code used
Minestom. Both coordinates match the downloaded POM and sources. Minestom brings Adventure 5.2.0, so
MiniMessage is pinned to 5.2.0 as well.

## Project files

| File | Verb | Why |
|---|---|---|
| `LICENSE` | keep | AGPL-3.0, unchanged |
| `NOTICE.md` | keep | Its term 1 requires it unchanged |
| `README.md` | rewrite | Lumen's own README, with the credit near the top and a Modifications section (AGPL §5a). Phase 7 adds the API docs and adapts upstream's sections on performance, client compatibility and CSS support |
| `NOTES.md` | keep, then adapt | The record of client behavior. A new opening paragraph says these are MC GUI's notes. Each phase rewrites the sections for the code it ports and removes what Lumen dropped |
| `CONTRIBUTING.md` | rewrite | Upstream's describes its `dev` branch, its CI and its CLA. Lumen has a short one of its own |
| `CLA.md` | drop | Upstream's contributor agreement |
| `jitpack.yml` | drop | Upstream's JitPack publishing |
| `build.gradle`, `settings.gradle` | rewrite | A Gradle Kotlin DSL multi-module build on Java 25, with `build-logic` conventions and a version catalog. Phase 1 moves the render and bench tasks to `core/build.gradle.kts` |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | rewrite | Gradle 9.9.1. Gradle 8.10.2 does not run on Java 25 |
| `.gitignore` | rewrite | The same entries as the other Dusty Dunes repositories. `__pycache__/` went with the Python tools |
| `.github/workflows/checks.yml`, `codeql.yml`, `perf.yml`, `regression.yml`, `cla.yml`, `dev-release.yml` | drop | Upstream's CI for its branch model, bench machine, Paper boot tests, CLA bot and releases to its CDN and repository. One `ci.yml` that runs `./gradlew build` replaces them |
| `.github/rulesets/*`, `.github/dependabot.yml` | drop | Upstream's branch rules, and Dependabot pointed at its `dev` branch |
| `ci/box/*`, `ci/perf/*`, `ci/regression/*`, `ci/titles.sh` | drop | Deployment for upstream's bench machine, perf gates on its runners, Paper boot tests and a PR title check. A perf gate can come back once the benches run on `core` |
| `bench/bench.py`, `bench/pages/bench-anim.html` | drop | The whole-server bench drives a Paper server with upstream's private Probe plugin |
| `tools/SpigotNames.java`, `tools/spigot-names.classes` | drop | They build name tables for reflection on Spigot |
| `tools/JfrServerThread.java` | drop | It reads JFR recordings for Paper's "Server thread", and Minestom has no single server thread |

## Resources (`src/main/resources/`)

| File | Verb | Why |
|---|---|---|
| `fonts/*.ttf`, `fonts/*-OFL.txt` | move to `core` | The renderer's bundled fonts and their OFL licenses |
| `pages/*` (menu, shop, quests, rules, profile, lantern, minecraft.css) | move to `examples/` | Example pages. Lumen copies nothing into a server folder |
| `config.yml` | drop | Each kept setting becomes a builder option with the same default (see "Settings" below) |
| `plugin.yml` | drop | Lumen is not a plugin and has no commands or permissions |
| `spigot-names/1.21.11.txt` | drop | Only used for reflection on Spigot |

## Examples (`examples/`)

| Path | Verb | Why |
|---|---|---|
| `samples/*.html` | keep under `examples/` | `renderSamples` renders them to check the renderer by eye. `core`'s tests and benches read them from there |
| `classic/*` (the market and the rest) | keep under `examples/` | The tests and benches use them, and the demo server shows them |
| `scripts/pong.html` | keep under `examples/` | The demo's script page |
| `vanilla/pages/*` | keep under `examples/` | Pages in the game's own look |
| `vanilla/VanillaTextures.java` | drop | A Bukkit helper that copies textures out of a server jar |
| `arcade/` | drop | A Bukkit plugin with thirteen games on cabinets. Porting it is a separate project (open question 4) |
| `atlas/` | drop | A Bukkit plugin that draws a live map of Bukkit worlds (open question 4) |

## The renderer (`html/`)

Every file moves to `core` unchanged. None of it imports Bukkit, and its tests run without a server. Each file moves to
`net.dustydunes.lumen.html.*` with only its package and imports changed. Its one dependency outside `html/` is
`framework/api/Cpu`, which moves to `core` too.

| Package | Files |
|---|---|
| `html` | `HoverAhead`, `HtmlRenderer`, `Page`, `ParkedPicture`, `Personal`, `PooledPicture`, `RenderAbandoned`, `RenderBudget`, `Repaint`, `ScrollCache`, `SharedRepaints` |
| `html/css` | `AncestorFilter`, `CssParser`, `Declaration`, `FontFace`, `Matcher`, `Media`, `Selector`, `Shorthands`, `Stylesheet`, `Values` |
| `html/layout` | `Box`, `BoxBuilder`, `FlexLayout`, `GridLayout`, `InlineLayout`, `Layout`, `TableLayout` |
| `html/paint` | `Backgrounds`, `Blur`, `BlurredLayers`, `ClipPaths`, `Controls`, `Filters`, `Painter`, `PixelPool`, `Shadows`, `Shapes`, `Transforms` |
| `html/res` | `AnimatedPicture`, `Picture`, `Pictures`, `Resources` |
| `html/style` | `Len`, `Motion`, `Style`, `Styler` |
| `html/text` | `Fonts`, `TextShaper` |

The host gives `Page` its web cache folder, which upstream kept in `plugins/MCGUI/cache/`. `allow-web` and
`allow-private-hosts` stay, with the same defaults.

## The framework (`framework/`)

| File | Verb | To | Why |
|---|---|---|---|
| `Framework.java` | rewrite | `minestom` (`Lumen` and its internals) | It owns the pack, the map ids and the views. The `Lumen` instance takes that over, registered on an event node, with no singleton |
| `FrameworkCommand.java` | drop | | Lumen has no commands. `fov` and `pointer` become `Lumen.settings(player)`, `stats` becomes `Lumen.stats()` and `pack` becomes `Lumen.sendPack(player)`. The demo server shows what `test wall` and `test view` showed |
| `OpenTrace.java` | rewrite | `minestom` | Becomes `Lumen.trace(player, on)`. The netty byte counter and the Paper and proxy details go, and the parts Minestom can measure stay |
| `Settings.java` | rewrite | `minestom` (builder options) | Upstream read `config.yml` once. The builder makes the same options as an immutable object |
| `TickMeter.java` | rewrite | `minestom` | Measures each tick task on the thread that runs it, for `Lumen.stats()` |
| `api/Canvas.java` | move | `core` (`canvas`) | The picture model and its encodings. No Bukkit |
| `api/Cpu.java` | move | `core` (`cpu`) | The one pool for CPU-heavy work. The renderer uses it |
| `api/Pointer.java` | move | `core` (`canvas`) | Pointer glyphs, which the pack builder needs |
| `api/HoverLayers.java` | move | `core` (`canvas`) | An interface with no Bukkit. `LayerSet` implements it |
| `api/Click.java` | move | `minestom` (`input`) | Which mouse button. Done in phase 2 |
| `api/Key.java` | move | `minestom` (`input`) | Done in phase 3 |
| `api/CloseReason.java` | move | `minestom` (`view`) | Done in phase 3 |
| `api/HudParts.java` | drop | | It chose which HUD parts the packet filter hid. The pack's shader hides the HUD in a view |
| `api/UIFramework.java` | rewrite | `minestom` (`Lumen`) | The `Lumen` instance has `canvas`, `placeWall` and `openView` |
| `api/View.java`, `api/ViewContent.java`, `api/ViewOptions.java` | rewrite | `minestom` (`view`) | The same semantics on Minestom types. `ViewOptions.hud` goes with HUD hiding. `view.PlayerSettings` replaces `/mcgui fov` and `/mcgui pointer`. Done in phase 3 |
| `api/WallContent.java`, `api/WallScreen.java` | rewrite | `minestom` (`wall.WallContent`, `wall.Wall`) | The same semantics, with Minestom `Player`s as viewers. Callbacks run under Lumen's lock, from its tick task or the acting player's tick thread, where upstream ran them on the server thread. Done in phase 2 |
| `net/MapSender.java` | move | `minestom` (`send`) | Moved with the smallest edits: players are UUIDs, logging is SLF4J, the open trace hook waits for phase 4, and the wire can say a player is full. Dirty rectangles, the byte budget, frame re-pointing, map pooling and its own thread are unchanged. Done in phase 2 |
| `net/Wire.java` | move | `minestom` (`send`) | Players are UUIDs, and `full` lets a wire hold the sender back. Done in phase 2 |
| `net/ServerWire.java` | rewrite | `minestom` (`send.MinestomWire`, `send.PlayerOutbox`) | Writes through `Player.sendPackets`. Minestom says nothing once bytes are written, so each batch of patches is followed by a ping of Lumen's own and counts as in flight until its pong. Done in phase 2 |
| `net/SharedCompression.java` | drop | | Minestom's `CachedPacket` replaces it: `MinestomWire` makes a patch more than one player is sent once, as a `CachedPacket`, which Minestom frames and compresses once. Done in phase 2 |
| `net/Pipeline.java` | rewrite | `minestom` | No netty handlers. `ViewInputListener` reads rotations and clicks through `PlayerPacketEvent`, frames sent afresh show the map they are pointed at, pings are `MinestomWire.afterCaughtUp`, and a held player's abilities are set for real (`PlayerHold`). Hiding a seated player's hotbar and an overlay player's particles is not ported (NOTES.md says why). Done in phase 3 |
| `net/Nms.java`, `net/Reflect.java`, `net/Names.java` | drop | | Reflection into Spigot and Paper. Minestom exposes its packets and entities directly |
| `net/ClientVersion.java`, `net/ViaVersionState.java` | drop | | They track ViaVersion on Paper connections. Minestom speaks one version (26.3), and the handshake gives a client's version if Lumen ever needs it |
| `net/Hud.java`, `net/HudPackets.java`, `net/HudWire.java`, `net/OwnBars.java` | drop | | HUD hiding by packet interception. The pack's shader hides the HUD in views |
| `pack/Shaders.java` | move | `core` (`pack`) | With every dialect upstream ships (1.21.11, 26.1, 26.2, 26.3) |
| `pack/ResourcePack.java` | rewrite | `core` (`PackBuilder`, `ResourcePack`), `minestom` (delivery) | Building the pack (shaders, pointer font, sounds, cursors) splits from sending it and tracking who has it. `PackBuilder` takes sounds and cursors as bytes and pictures instead of reading folders, and `ResourcePack` is the zip and its SHA-1. The asset namespace and overlay prefix are `lumen` instead of `uiengine`. The upload to resourcepack.ai's host goes |
| `pack/PackServer.java` | move | `core` (`pack`) | The hardened HTTP server. On by default, with an optional public URL |
| `pack/ShaderCode.java` | drop | | Only `SiblingShaders` and `MergeCheck` used it, to read other plugins' merged shaders |
| `pack/ForeignShaders.java`, `pack/MergeCheck.java`, `pack/Siblings.java`, `pack/SiblingShaders.java`, `pack/OnTop.java`, `pack/JoinOrder.java`, `pack/PackFetch.java` | drop | | They merge with and watch other Bukkit plugins' packs. A Lumen host merges the pack bytes itself |
| `platform/Platform.java` | drop | | Differences between Spigot and Paper |
| `platform/Threads.java` | drop | | Folia and the Bukkit scheduler. Lumen uses Minestom's scheduler and acquirables |
| `platform/Bedrock.java` | rewrite | `minestom` (`Lumen.Builder.canSee`) | A `Predicate<Player>` hook that says whether a player can see walls and views. Done in phase 2 for walls |
| `render/Palette.java`, `render/SymbolHash.java` | move | `core` (`encoding`) | The map color table and its encodings |
| `render/BuilderMark.java` | move | `core` (`encoding`) | The mcgui.dev mark, behind the `builder-mark` option (on by default). mcgui.dev's reader depends on its hash and tag, so they must not change |
| `world/MapWall.java` | rewrite | `minestom` (`maps.MapWall`, `maps.FramePackets`) | Item frames that exist only on clients, sent per viewer as packets with ids from `Entity.generateId`. A frame sent afresh shows the map the sender points it at, which upstream's netty handler did. Placed walls done in phase 2; a view's frames, camera and signature come in phase 3 |
| `world/MapPool.java` | move | `minestom` (`maps`) | No Bukkit. Done in phase 2 |
| `world/Walls.java` | rewrite | `minestom` (`walls.Walls`, `walls.PlacedWall`, `listeners.WallInputListener`, `listeners.ConnectionListener`) | Placed walls, crosshair aim, clicks, scrolling and view distance. A block hides a pixel when it is `solid()`, where upstream traced collision shapes. Done in phase 2; hiding walls in a seated player's view comes with views |
| `world/Views.java` | rewrite | `minestom` (`views.Views`, `OpenView`, `Seats`, `PlayerHold`, `ViewEntities`, `listeners.ViewInputListener`) | Client-pointer views and overlays only. The armor-stand camera, the mannequin camera and the server-placed pointer go with the no-pack fallback, and a player with no room to be held gets no view. Done in phase 3; see NOTES.md, "Views on Minestom", for what changed |
| `world/PrivateView.java` | rewrite | `minestom` (`views`) | Hides entities and walls in a seated player's way, through the player's viewer rule. Done in phase 3 |
| `world/LayerSet.java` | move | `minestom` (`views`) | Hover layers. No Bukkit. Done in phase 3; arming layers comes with pages (`ClientHovers`) in phase 4 |
| `world/MouseSteps.java` | move | `minestom` (`views`) | Mouse sensitivity detection. No Bukkit. Done in phase 3 |

## Pages (top level, `chat/`, `event/`, `script/`)

| File | Verb | To | Why |
|---|---|---|---|
| `MCGUIPlugin.java` | rewrite | `minestom` (`Lumen`) | The builder does the wiring. Telemetry, the update check, the startup banner and copying bundled pages go. Lumen logs one INFO line at startup with its name, its version and the credit |
| `MCGUI.java` | rewrite | `minestom` (`Lumen`) | `open`, `close`, `page` and `exists` become instance methods |
| `Session.java` | rewrite | `minestom` | One player's page on one screen. The render pipeline it drives stays, and the parts that touch Bukkit change |
| `Screens.java` | rewrite | `minestom` | Placed screens and views. `screens.yml` goes, and the host places walls in code |
| `AnimFrames.java`, `ClientHovers.java`, `FirstPictures.java`, `Renders.java`, `Forms.java`, `Keys.java` | move | `minestom` | No Bukkit, but they share package-private members with `Session` |
| `PageStore.java` | rewrite | `minestom` (`PageSource`) | Pages from a folder (with optional live reload), the classpath or memory |
| `Placeholders.java` | rewrite | `minestom` | The built-in placeholders and a resolver API. PlaceholderAPI goes |
| `Heads.java` | rewrite | `minestom` | Skins of online players from Minestom, others from Mojang |
| `Sounds.java` | rewrite | `minestom` | The host registers sounds through the API, and Lumen plays them with Adventure |
| `PageImport.java` | rewrite | `minestom` | A small utility, `PageImport.fetch(code, targetDir)`, with no command |
| `Stats.java` | rewrite | `minestom` | `Lumen.stats()` returns a record |
| `UiCommand.java` | drop | | Lumen has no commands |
| `StartupNotes.java` | drop | | Console notes at startup about Bukkit setup |
| `chat/Chat.java` | drop | | The plugin's chat colors. `data-message` sends MiniMessage through Minestom's Adventure |
| `event/PageClickEvent.java` | rewrite | `minestom` | A cancellable Minestom player event |
| `event/PageOpenEvent.java`, `event/PageCloseEvent.java` | rewrite | `minestom` | Minestom player events |
| `script/Script.java` | move | `core` | The interface a page's script engine implements |
| `script/ScriptEngine.java` | rewrite | `scripts` | Loads the engine from the classpath. The CDN download and its SHA-256 check go |

## Script engine (`src/scripts/`)

| File | Verb |
|---|---|
| `script/engine/Canvas2D.java`, `Engine.java`, `PageScript.java`, `ScriptCanvas.java`, `Transpiler.java` | move to `scripts`, package `net.dustydunes.lumen.scripts` |

## Tests (`src/test/`)

Each test moves with the code it tests. Benches and tools that need only the renderer move to `core`'s test sources,
with their Gradle tasks.

| File | Verb | Why |
|---|---|---|
| `html/**` tests and benches (`BandsTest`, `RepaintTest`, `RenderSamples`, `RenderBench`, `StyleBench`, `Torture`, `TortureCases`, `HtmlFuzz`, `RenderDiff`, `AllocBench`, `TileBench`, `HoverCost`, `LoadBench` and the rest) | move to `core` | They test the renderer. `TileBench`, `TileScrollTest` and `RecordingWire` drive `MapSender`, so they move with it to `minestom` in phase 2 |
| `framework/api/*Test`, `framework/render/*Test`, `framework/pack/ShadersTest`, `PackServerTest` | move to `core` | They test the canvas, palette, shaders and pack server. `ShadersTest` builds the pack with `PackBuilder` and reads JSON with Gson, now a test dependency |
| `framework/pack/ForeignShadersTest`, `MergeCheckTest`, `OnTopTest`, `RemergeTest`, `ShaderCodeTest`, `SiblingShadersTest`, `TestPacks` | drop | The code they test is dropped |
| `framework/net/MapSender*Test`, `MapPoolTest` | move to `minestom` | They test the sender through the recording `Wire`. Done in phase 2, with `TileScrollTest`, `TileBench` (`:lumen-minestom:tileBench`) and `RecordingWire`, which drive the sender too |
| `framework/net/ViaVersionStateTest`, `com/viaversion/.../ViaChannelHandler.java` | drop | ViaVersion support is dropped |
| `framework/world/LayerSetTest`, `MouseStepsTest` | move to `minestom` | Done in phase 3 |
| `framework/OpenTraceTest` | move to `minestom` | |
| Top-level tests (`SessionRig`, `FirstPicturesTest`, `SharedPictureTest`, `PersonalShareTest`, `ClientHoversTest`, `FormsTest`, `PageStoreTest`, `ScriptTest`, the benches) | move to `minestom` | They drive `Session`. `SessionRig` runs sessions without a server |
| `PageImportTidyTest` | move to `minestom` | |
| `script/engine/TranspilerTest` | move to `scripts` | |
| `src/paperTest/**` (`HudTest`, `PaperNet`, `SharedCompressionTest`, `SharedCompressionBench`) | drop | They test HUD hiding and shared compression on a Paper server |
| `src/test/resources/scroll/*` | move to `core` | Long and fixed pages for the scroll tests |
| `src/test/resources/foreign-shaders/*` | drop | Fixtures for `ForeignShadersTest` |

## Progress

| Phase | State |
|---|---|
| 0. Plan and skeleton | Done |
| 1. `core` | Done. The renderer, canvas, CPU pool, encodings, shaders, pack builder and pack server are in `core`, with no Minestom or Bukkit imports. Their 157 tests pass, and `renderSamples` and the bench tasks run as `:lumen-core:` tasks. Tests and benches run from the repository root, where the example pages are. The rest of upstream's code is still in `src/`, outside the build, until its phase moves it |
| 2. Walls | Done. `Lumen` (builder, tick task, the credit in its startup line), placed walls with client-only frames, the map sender on Minestom with ping-based back-pressure, map colours from Minestom's data, crosshair aim, clicks, the scroll wheel, view distance, and enough pack delivery to see a wall: the pack served on port 25602 and sent with `Lumen.sendPack`, and who has it loaded. Headless tests cover the wire, the walls' packets and input. The demo server (`./gradlew :examples:run`) puts a test picture on a wall. Not yet checked in a client |
| 3. Views | Done. Fullscreen views and overlays with the client-placed pointer: held still on a flagged spot, private frames in the camera's block, the pointer and mouse steps, clicks placed by the rotation after them, the wheel and hotbar, keys, sneak to close, an overlay's take and keep with its signature and blur flag, hover layers' frames, and putting the player back exactly on close. `Lumen.openView`, `viewOf`, `closeView` and `settings`. Headless tests cover opening, closing, the pointer, clicks, no room and an overlay's take. The demo's wall opens a test view fullscreen and as an overlay. Not yet checked in a client |

## Settings

Each kept `config.yml` setting becomes a builder option with upstream's default.

These settings are dropped, with the reason in brackets where it isn't the dropped feature itself: `pages-folder`
(replaced by a `PageSource`), `gui-alias`, `ui-alias`, `chat.*`, `import-url` (an argument to `PageImport`),
`telemetry`, `update-check`, `views.default-fov` and `views.debug-pointer` (only for the server-placed pointer),
`views.client-pointer` (always on), `views.hide-hud.*`, `resource-pack.mode` (the built-in server is on by default,
and the host can turn it off or give a public URL), `resource-pack.merge-shaders`, `screens.shared-compression`
(Minestom groups packets itself) and `debug`.

These settings stay: `live-reload`, `builder-mark`, `allow-web`, `allow-private-hosts`, `render-timeout`,
`park-pictures-after`, `click-sound`, `animation-fps`, `scroll-step`, `tile-shift`, `hover-ahead`, `hover-ahead-cpu`,
`hover-repaints.megabytes`, `first-pictures.entries`, `first-pictures.megabytes`, `sharing.personal-pages`,
`views.size`, `views.height`, `views.pointer-speed`, `views.hover-layers`, `views.shaders-notice`,
`walls.pixels-per-map`, `walls.scroll-wheel`, `walls.right-click-fullscreen`, `resource-pack.bind`,
`resource-pack.port`, `resource-pack.public-url`, `resource-pack.required`, `resource-pack.prompt`,
`screens.max-bytes-per-second-per-player`, `screens.view-distance`, `screens.reach`, `screens.dither`,
`cpu-threads` and `map-id-base`.

Builder options so far (phases 2 and 3): `views.pointer-speed` is `pointerSpeed`, `views.hover-layers` is
`hoverLayers`, `views.shaders-notice` is `shadersNotice`, `screens.max-bytes-per-second-per-player` is `bytesPerSecondPerPlayer`,
`screens.view-distance` is `viewDistance`, `screens.reach` is `reach`, `screens.dither` is `dither`, `cpu-threads` is
`cpuThreads`, `map-id-base` is `mapIdBase`, `resource-pack.bind`, `port` and `public-url` are `packServer`
(`PackServerOptions`), `resource-pack.required` is `packRequired` and `resource-pack.prompt` is `packPrompt`.

## What the Minestom sources show

These come from reading the `2026.10.07-26.2` sources, and were checked again in the `2026.12.07a-26.3` sources.

- **Client packets run on the player's tick.** `PlayerSocketConnection.processPackets` queues each play packet with
  `Player.addPacketToQueue`, and `Player.interpretPacketQueue` handles the queue during the player's tick. Only a
  fixed set (handshake, keep-alive, login and a few more) runs at once on the network thread. Upstream read a seated
  player's rotation on the netty thread so the pointer moved without waiting for a tick. With the client-placed
  pointer, the client still draws the pointer every frame. The server's hover and click position can lag by up to one
  tick. Phase 3 decides whether that lag is acceptable or needs a hook.
- **Grouped packets.** `PacketSendingUtils.sendGroupedPacket` wraps a packet in a `CachedPacket`, which Minestom frames
  and compresses once and sends to every player in the group. This is on while `minestom.grouped-packet` is true, the
  default. `SharedCompression` did the same by hand.
- **Resource packs.** `Player.sendResourcePacks` sends an Adventure `ResourcePackRequest`, and the client's answers
  arrive as `PlayerResourcePackStatusEvent`.
- **Test kit.** `net.minestom.testing` has `Env`, `EnvTest`, `TestConnection` and `Collector` for headless tests of
  events and sent packets.
- **26.3 left clicks.** The 26.3 client reports a left click with `ClientPunchPacket`, and `ClientAnimationPacket` is
  gone. Minestom calls `PlayerHandAnimationEvent` before every swing, so walls and views read left clicks from that
  event.
- **26.3 teleport confirms.** `ClientTeleportConfirmPacket` carries the player's position, and Minestom calls
  `PlayerMoveEvent` when it differs from where the server sent them. Views wait for the seat teleport's confirm before
  they trust rotations, so phase 3 has to tell that move from a real one.
- **26.3 post effects.** `PostEffectsPacket` sets the post effects the client runs. Upstream switched the overlay's
  kept-world effect on with a glowing entity at the eye. Phase 3 can try this packet instead, which only a 26.3 client
  can confirm.

## Open questions

The phase summaries repeat these and record the answers.

1. **Comments.** The global and Dusty Dunes rules allow Javadoc and no other comments. The port brief asks to keep
   upstream's comments that explain why. Proposal: rewritten code puts that reasoning in class and method Javadoc and
   never in line comments, and moved code such as the renderer keeps its comments as they are.
2. **One package for sessions.** Upstream keeps `Session` and its helpers in one package on purpose, because they
   share package-private members and their tests sit in the same package. Dusty Dunes splits packages by kind.
   Proposal: keep them together in `net.dustydunes.lumen.page`, and split out only classes with no package-private
   ties.
3. **No room to hold the player.** When upstream could not hold a player still (in a one-block shaft, or buried), it
   used the mannequin camera and the server-placed pointer. Lumen drops that with the no-pack fallback. Proposal: the
   view refuses to open, and the caller gets the reason.
4. **The arcade and atlas examples.** Both are Bukkit plugins, dropped for now. Either can be ported if wanted.
5. **Client versions.** Minestom speaks 26.3 only. The pack still ships every dialect from 1.21.11 to 26.3 for servers
   behind a translating proxy, but only 26.3 can be tested directly.
