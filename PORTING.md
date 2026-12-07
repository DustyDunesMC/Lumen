# Porting MC GUI 0.9.0 to Minestom

Lumen starts from an unmodified copy of MC GUI 0.9.0 (commit `550c208`), a Spigot, Paper and Folia plugin. This file maps
every upstream file to what happens to it in Lumen, and why. It is the working plan for the port: each phase updates
the rows it touches. When the port is done it stays as the record of what was kept, changed and dropped.

Verbs:

- **keep**: stays where it is, unchanged.
- **move**: moves to another module or package with its behavior unchanged. Only package names, imports and the
  smallest edits needed to compile without Bukkit change.
- **rewrite**: the behavior is kept and the code is written again for Minestom.
- **drop**: removed, with the reason.

Base package `ai.resourcepack.ui` becomes `net.dustydunes.lumen`. Upstream source files carry no per-file copyright
header; the copyright notice lives in `NOTICE.md`, which stays unchanged.

## Modules

| Module | Artifact | What | Depends on |
|---|---|---|---|
| `core/` | `lumen-core` | The HTML and CSS renderer, `Canvas`, the palette and map color encodings, the CPU pool, pointers, the shaders and the pack builder, the HTTP pack server | jsoup, JSVG. No Minestom |
| `minestom/` | `lumen-minestom` | `Lumen` (the API), walls, views, input, the map sender, sessions, page features, events, pack delivery | `lumen-core`, Minestom (`compileOnly`: the host brings it) |
| `scripts/` | `lumen-scripts` | The JavaScript canvas engine (Rhino and Babel) | `lumen-core`, Rhino |
| `examples/` | not published | A runnable Minestom demo server and the example pages | `lumen-minestom`, `lumen-scripts`, Minestom, Logback |

Minestom is `net.minestom:minestom:2026.10.07-26.2` and its test kit `net.minestom:testing:2026.10.07-26.2` (Maven
Central; checked against the downloaded POM and sources). It brings Adventure 5.2.0, so MiniMessage is pinned to
5.2.0 to match.

## Project files

| File | Verb | Why |
|---|---|---|
| `LICENSE` | keep | AGPL-3.0, unchanged |
| `NOTICE.md` | keep | Unchanged, as its term 1 requires |
| `README.md` | rewrite | Lumen's own README: the credit near the top, a Modifications section (AGPL §5a), and in phase 7 the API docs, keeping upstream's sections on performance, client compatibility and CSS support |
| `NOTES.md` | keep, then adapt | The record of hard-won client behavior. A preface says it is MC GUI's notes; each phase rewrites the sections whose code it ports and removes what was dropped |
| `CONTRIBUTING.md` | rewrite | Upstream's describes its `dev` branch, its CI and its CLA. Rewritten briefly for this fork |
| `CLA.md` | drop | Upstream's contributor agreement |
| `jitpack.yml` | drop | Upstream's JitPack publishing |
| `build.gradle`, `settings.gradle` | rewrite | Gradle Kotlin DSL multi-module build with `build-logic` conventions and a version catalog, Java 25. The render and bench tasks move to `core/build.gradle.kts` in phase 1 |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/` | rewrite | Gradle 9.9.1, which runs on Java 25 (8.10.2 does not) |
| `.gitignore` | rewrite | Same entries as the other Dusty Dunes repositories; `__pycache__/` went with the Python tools |
| `.github/workflows/checks.yml`, `codeql.yml`, `perf.yml`, `regression.yml`, `cla.yml`, `dev-release.yml` | drop | Upstream's CI: its branch model, its bench machine, Paper boot tests, its CLA bot and releases to its CDN and repository. Replaced by one `ci.yml` that runs `./gradlew build` |
| `.github/rulesets/*`, `.github/dependabot.yml` | drop | Upstream's branch rules and its `dev`-branch Dependabot |
| `ci/box/*`, `ci/perf/*`, `ci/regression/*`, `ci/titles.sh` | drop | Upstream's bench machine deployment, perf gates against its runners, Paper boot tests and PR title check. A perf gate can come back once the benches run on `core` again |
| `bench/bench.py`, `bench/pages/bench-anim.html` | drop | The whole-server bench drives a Paper server with upstream's private Probe plugin |
| `tools/SpigotNames.java`, `tools/spigot-names.classes` | drop | Spigot name tables, only for reflection on Spigot |
| `tools/JfrServerThread.java` | drop | Reads JFR for upstream's "Server thread"; Minestom has no single server thread |

## Resources (`src/main/resources/`)

| File | Verb | Why |
|---|---|---|
| `fonts/*.ttf`, `fonts/*-OFL.txt` | move to `core` | The renderer's bundled fonts, with their OFL licenses |
| `pages/*` (menu, shop, quests, rules, profile, lantern, minecraft.css) | move to `examples/` | Example pages; nothing is copied into a server folder any more |
| `config.yml` | drop | Every setting becomes a builder option with the same default (see "Settings" below) |
| `plugin.yml` | drop | No plugin, no commands, no permissions |
| `spigot-names/1.21.11.txt` | drop | Spigot reflection only |

## Examples (`examples/`)

| Path | Verb | Why |
|---|---|---|
| `samples/*.html` | move to `core` test resources | What `renderSamples` renders to check the renderer by eye |
| `classic/*` (market and the rest) | keep under `examples/` | Pages the tests and benches use, and the demo server shows |
| `scripts/pong.html` | keep under `examples/` | A script page for the demo |
| `vanilla/pages/*` | keep under `examples/` | Pages in the game's own look |
| `vanilla/VanillaTextures.java` | drop | A Bukkit helper that copies textures out of a server jar |
| `arcade/` | drop | A Bukkit plugin (thirteen games on cabinets). Porting it is a project of its own; open question below |
| `atlas/` | drop | A Bukkit plugin (a live world map from Bukkit worlds); same |

## The renderer (`html/`): move to `core`, unchanged

No Bukkit in any of it, and it is tested on its own. Every file moves to `net.dustydunes.lumen.html.*` with only its
package and imports changed. The one link outside `html/` is `framework/api/Cpu`, which moves to `core` too.

| Package | Files |
|---|---|
| `html` | `HoverAhead`, `HtmlRenderer`, `Page`, `ParkedPicture`, `Personal`, `PooledPicture`, `RenderAbandoned`, `RenderBudget`, `Repaint`, `ScrollCache`, `SharedRepaints` |
| `html/css` | `AncestorFilter`, `CssParser`, `Declaration`, `FontFace`, `Matcher`, `Media`, `Selector`, `Shorthands`, `Stylesheet`, `Values` |
| `html/layout` | `Box`, `BoxBuilder`, `FlexLayout`, `GridLayout`, `InlineLayout`, `Layout`, `TableLayout` |
| `html/paint` | `Backgrounds`, `Blur`, `BlurredLayers`, `ClipPaths`, `Controls`, `Filters`, `Painter`, `PixelPool`, `Shadows`, `Shapes`, `Transforms` |
| `html/res` | `AnimatedPicture`, `Picture`, `Pictures`, `Resources` |
| `html/style` | `Len`, `Motion`, `Style`, `Styler` |
| `html/text` | `Fonts`, `TextShaper` |

`Page`'s web cache folder (`plugins/MCGUI/cache/`) becomes a path the host gives; `allow-web` and
`allow-private-hosts` stay, with the same defaults.

## The framework (`framework/`)

| File | Verb | To | Why |
|---|---|---|---|
| `Framework.java` | rewrite | `minestom`: `Lumen` and its internals | Owns the pack, map ids and views; becomes the `Lumen` instance (no singleton), registered on an event node |
| `FrameworkCommand.java` | drop | | Commands are dropped. `fov`, `pointer` become `Lumen.settings(player)`; `stats` becomes `Lumen.stats()`; `pack` becomes `Lumen.sendPack(player)`; `test wall`/`test view` live on in the demo server |
| `OpenTrace.java` | rewrite | `minestom` | Kept as `Lumen.trace(player, on)`. Its netty counting handler and Paper and proxy details go; what Minestom can tell stays |
| `Settings.java` | rewrite | `minestom`: builder options | One reading of config.yml becomes the builder's immutable options |
| `TickMeter.java` | rewrite | `minestom` | Measured per tick task on whichever thread runs it, for `Lumen.stats()` |
| `api/Canvas.java` | move | `core` | No Bukkit. The picture model and its encodings |
| `api/Cpu.java` | move | `core` | The one pool for CPU-heavy work, used by the renderer |
| `api/Pointer.java` | move | `core` | Pointer glyphs; the pack builder needs them |
| `api/HoverLayers.java` | move | `core` | An interface with no Bukkit; `LayerSet` implements it |
| `api/Click.java`, `api/Key.java`, `api/CloseReason.java` | move | `minestom` | Input types of the view API |
| `api/HudParts.java` | drop | | Only chose which HUD parts the packet filter hid. The pack's shader hides the HUD in a view |
| `api/UIFramework.java` | rewrite | `minestom`: `Lumen` | The entry point is the `Lumen` instance (`canvas`, `placeWall`, `openView`) |
| `api/View.java`, `api/ViewContent.java`, `api/ViewOptions.java` | rewrite | `minestom` | Same semantics on Minestom types. `ViewOptions.hud` goes with HUD hiding |
| `api/WallContent.java`, `api/WallScreen.java` | rewrite | `minestom`: `WallContent`, `Wall` | Same semantics; viewers are Minestom `Player`s |
| `net/MapSender.java` | rewrite | `minestom` | Kept: dirty rects, byte budget, frame re-pointing, map pooling, its own thread. Writes through Minestom's `Player.sendPacket` and `CachedPacket` instead of netty |
| `net/Wire.java` | rewrite | `minestom` | The sender's seam for tests, kept |
| `net/ServerWire.java` | rewrite | `minestom` | The Minestom `Wire` |
| `net/SharedCompression.java` | rewrite | `minestom` | Replaced by Minestom's `CachedPacket` (`PacketSendingUtils.sendGroupedPacket`), which frames and compresses a packet once for every player it goes to |
| `net/Pipeline.java` | rewrite | `minestom` | Its jobs become Minestom listeners and per-player sends: rotations read through a packet listener, frames re-pointed per player by the sender, inventory concealed while seated, particles kept from an overlay's player. No netty handlers |
| `net/Nms.java`, `net/Reflect.java`, `net/Names.java` | drop | | Reflection into Spigot and Paper. Minestom's packets and entities are its API |
| `net/ClientVersion.java`, `net/ViaVersionState.java` | drop | | ViaVersion state for Paper connections. Minestom speaks 26.2; a client version, if it matters, comes from the handshake |
| `net/Hud.java`, `net/HudPackets.java`, `net/HudWire.java`, `net/OwnBars.java` | drop | | HUD hiding by packet interception: the pack's shader hides the HUD in views |
| `pack/Shaders.java` | move | `core` | Every dialect upstream ships (1.21.11, 26.1, 26.2, 26.3) |
| `pack/ResourcePack.java` | rewrite | `core`: pack builder; `minestom`: delivery | Building (shaders, pointer font, sounds, cursors) is split from sending and tracking. Upload to resourcepack.ai's host goes. Sounds and cursors are registered through the API |
| `pack/PackServer.java` | move | `core` | The hardened HTTP server, on by default, with an optional public URL |
| `pack/ShaderCode.java` | drop | | Only used to read other plugins' merged shaders (`SiblingShaders`, `MergeCheck`) |
| `pack/ForeignShaders.java`, `pack/MergeCheck.java`, `pack/Siblings.java`, `pack/SiblingShaders.java`, `pack/OnTop.java`, `pack/JoinOrder.java`, `pack/PackFetch.java` | drop | | Merging with and watching other Bukkit plugins' packs. A Lumen host merges the pack bytes itself |
| `platform/Platform.java` | drop | | Spigot and Paper differences |
| `platform/Threads.java` | drop | | Folia and the Bukkit scheduler. Minestom's scheduler and acquirables instead |
| `platform/Bedrock.java` | rewrite | `minestom` | A `Predicate<Player>` hook: can this player see walls and views |
| `render/Palette.java`, `render/SymbolHash.java` | move | `core` | The map color table and its encodings |
| `render/BuilderMark.java` | move | `core` | The mcgui.dev mark, kept as an option (`builder-mark`, on by default). Its hash and tag are a contract with mcgui.dev's reader |
| `world/MapWall.java` | rewrite | `minestom` | Client-only item frames, per viewer, sent as packets |
| `world/MapPool.java` | move | `minestom` | No Bukkit |
| `world/Walls.java` | rewrite | `minestom` | Placed walls, crosshair aim, clicks, scroll, view distance |
| `world/Views.java` | rewrite | `minestom` | Client-pointer views and overlays only. The armour-stand camera, the mannequin camera and the server-placed pointer go with the no-pack fallback |
| `world/PrivateView.java` | rewrite | `minestom` | Hiding entities and walls in a seated player's way |
| `world/LayerSet.java` | move | `minestom` | Hover layers; no Bukkit |
| `world/MouseSteps.java` | move | `minestom` | Sensitivity detection; no Bukkit |

## Pages (top level, `chat/`, `event/`, `script/`)

| File | Verb | To | Why |
|---|---|---|---|
| `MCGUIPlugin.java` | rewrite | `minestom`: `Lumen` | Wiring becomes the builder. Telemetry, the update check, the startup banner and copying bundled pages go. Lumen logs one INFO line at start with its name, version and the credit |
| `MCGUI.java` | rewrite | `minestom`: `Lumen` | `open`, `close`, `page`, `exists` on the instance |
| `Session.java` | rewrite | `minestom` | One player's page on one screen. The render pipeline it drives is kept; its Bukkit edges change |
| `Screens.java` | rewrite | `minestom` | Placed screens and views. `screens.yml` goes: the host places walls in code |
| `AnimFrames.java`, `ClientHovers.java`, `FirstPictures.java`, `Renders.java`, `Forms.java`, `Keys.java` | move | `minestom` | No Bukkit; tied to `Session` by package-private members |
| `PageStore.java` | rewrite | `minestom` (`PageSource`) | Folder (with optional live reload), classpath and in-memory sources |
| `Placeholders.java` | rewrite | `minestom` | The built-in placeholders and a resolver API. PlaceholderAPI goes |
| `Heads.java` | rewrite | `minestom` | Online players' skins from Minestom, others from Mojang |
| `Sounds.java` | rewrite | `minestom` | Sounds registered through the API and played with Adventure |
| `PageImport.java` | rewrite | `minestom` | A small utility, `PageImport.fetch(code, targetDir)`. No command |
| `Stats.java` | rewrite | `minestom` | `Lumen.stats()` returns a record |
| `UiCommand.java` | drop | | Commands are dropped |
| `StartupNotes.java` | drop | | Startup console notes about Bukkit setup |
| `chat/Chat.java` | drop | | The plugin's chat palette. A page's `data-message` is MiniMessage sent with Minestom's Adventure |
| `event/PageClickEvent.java` | rewrite | `minestom` | A cancellable Minestom player event |
| `event/PageOpenEvent.java`, `event/PageCloseEvent.java` | rewrite | `minestom` | Minestom player events |
| `script/Script.java` | move | `core` | The interface a page's script engine implements |
| `script/ScriptEngine.java` | rewrite | `scripts` | Loads the engine from the classpath. The CDN download and its SHA-256 check go |

## Script engine (`src/scripts/`): move to `scripts`

| File | Verb |
|---|---|
| `script/engine/Canvas2D.java`, `Engine.java`, `PageScript.java`, `ScriptCanvas.java`, `Transpiler.java` | move to `net.dustydunes.lumen.scripts` |

## Tests (`src/test/`)

Tests follow the code they test. Benches and tools that only need the renderer move to `core`'s test sources with
their Gradle tasks.

| File | Verb | Why |
|---|---|---|
| `html/**` tests and benches (`BandsTest`, `RepaintTest`, `RenderSamples`, `RenderBench`, `StyleBench`, `Torture`, `TortureCases`, `HtmlFuzz`, `RenderDiff`, `AllocBench`, `TileBench`, `HoverCost`, `LoadBench` and the rest) | move to `core` | They test the renderer. `LoadBench`, `TileBench` and `RecordingWire` also drive `MapSender`; they move with it if they need it (decided in phase 1) |
| `framework/api/*Test`, `framework/render/*Test`, `framework/pack/ShadersTest`, `PackServerTest` | move to `core` | Canvas, palette, shaders, pack server |
| `framework/pack/ForeignShadersTest`, `MergeCheckTest`, `OnTopTest`, `RemergeTest`, `ShaderCodeTest`, `SiblingShadersTest`, `TestPacks` | drop | Their code is dropped |
| `framework/net/MapSender*Test`, `MapPoolTest` | move to `minestom` | The sender, on the recording `Wire` |
| `framework/net/ViaVersionStateTest`, `com/viaversion/.../ViaChannelHandler.java` | drop | ViaVersion is dropped |
| `framework/world/LayerSetTest`, `MouseStepsTest`, `framework/OpenTraceTest` | move to `minestom` | |
| Top-level tests (`SessionRig`, `FirstPicturesTest`, `SharedPictureTest`, `PersonalShareTest`, `ClientHoversTest`, `FormsTest`, `PageStoreTest`, `ScriptTest`, the benches) | move to `minestom` | They drive `Session`; `SessionRig` runs sessions without a server |
| `PageImportTidyTest` | move to `minestom` | |
| `script/engine/TranspilerTest` | move to `scripts` | |
| `src/paperTest/**` (`HudTest`, `PaperNet`, `SharedCompressionTest`, `SharedCompressionBench`) | drop | They test HUD hiding and shared compression against a Paper server |
| `src/test/resources/scroll/*` | move to `core` | Long and fixed pages for the scroll tests |
| `src/test/resources/foreign-shaders/*` | drop | Fixtures for `ForeignShadersTest` |

## Settings: `config.yml` to builder options

Every kept setting becomes a builder option with upstream's default. Dropped: `pages-folder` (a `PageSource`),
`gui-alias`, `ui-alias`, `chat.*`, `import-url` (a `PageImport` argument), `telemetry`, `update-check`,
`views.default-fov` and `views.debug-pointer` (server-pointer only), `views.client-pointer` (always on),
`views.hide-hud.*`, `resource-pack.mode` (the built-in server is on by default; turn it off or give a public URL),
`resource-pack.merge-shaders`, `screens.shared-compression` (Minestom's grouped packets), `debug`.

Kept: `live-reload`, `builder-mark`, `allow-web`, `allow-private-hosts`, `render-timeout`, `park-pictures-after`,
`click-sound`, `animation-fps`, `scroll-step`, `tile-shift`, `hover-ahead`, `hover-ahead-cpu`,
`hover-repaints.megabytes`, `first-pictures.entries`, `first-pictures.megabytes`, `sharing.personal-pages`,
`views.size`, `views.height`, `views.pointer-speed`, `views.hover-layers`, `views.shaders-notice`,
`walls.pixels-per-map`, `walls.scroll-wheel`, `walls.right-click-fullscreen`, `resource-pack.bind`,
`resource-pack.port`, `resource-pack.public-url`, `resource-pack.required`, `resource-pack.prompt`,
`screens.max-bytes-per-second-per-player`, `screens.view-distance`, `screens.reach`, `screens.dither`,
`cpu-threads`, `map-id-base`.

## Minestom findings so far

Read from the `2026.10.07-26.2` sources:

- **Client packets run on the player's tick, not the network thread.** `PlayerSocketConnection.processPackets`
  queues every play packet (`Player.addPacketToQueue`) and `Player.interpretPacketQueue` handles them in the player's
  tick; only a fixed set (handshake, keep-alive, login and the like) is handled at once. Upstream read a seated
  player's rotation on the netty thread so the pointer's move skipped the tick. With the client-placed pointer the
  client draws the pointer itself every frame, so this only delays what the server works out from it (hover, click
  position) by up to a tick. Phase 3 decides whether that is acceptable or needs a hook.
- **Grouped packets.** `PacketSendingUtils.sendGroupedPacket` wraps a packet in a `CachedPacket`, framed (and
  compressed) once and written to every player in the group, while `minestom.grouped-packet` is on (the default).
  That is what `SharedCompression` did by hand.
- **Resource packs** are sent with Adventure's `ResourcePackRequest` through `Player.sendResourcePacks`, and answers
  arrive as `PlayerResourcePackStatusEvent`.
- **Test kit**: `net.minestom.testing` has `Env`, `EnvTest`, `TestConnection` and `Collector` for headless tests of
  events and packets sent.

## Open questions

These are listed in the phase summaries too, and answered there.

1. **Comments.** The global and Dusty Dunes rules say no comments, Javadoc only; the port brief says keep upstream's
   why-comments on rewritten code. Proposed: rewritten code carries its why in class and method Javadoc, never in
   line comments; moved code (the renderer) keeps its comments untouched.
2. **One package for sessions.** Upstream keeps `Session` and its helpers in one package on purpose (package-private
   coupling, tests in the same package). Dusty Dunes splits packages by kind. Proposed: keep them together in
   `net.dustydunes.lumen.page`, split only what has no package-private ties.
3. **No room to hold the player.** Upstream fell back to the mannequin camera and server pointer when a player could
   not be held still (a one-block shaft, buried). That fallback is dropped with the no-pack fallback. Proposed: the
   view refuses to open and the caller gets the reason.
4. **The arcade and atlas examples** are Bukkit plugins. Dropped for now; port either if wanted.
5. **Client versions.** Minestom speaks 26.2 only. The pack still ships every dialect (1.21.11 to 26.3) for servers
   behind a translating proxy, but only 26.2 can be tested directly.
