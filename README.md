# Lumen

Based on MC GUI by resourcepack.ai (https://mcgui.dev)

Lumen puts HTML and CSS pages into Minecraft for vanilla clients: on walls of maps, or fullscreen in front of the
player, who points with their mouse and clicks. It is a library for [Minestom](https://minestom.net) servers, driven
from Java: there are no in-game commands.

No browser runs. Lumen has its own HTML and CSS renderer, so what works is static HTML and CSS, with links, hover
states, scrolling, sounds and a few form controls made to work in game. A page can also run JavaScript that draws on a
`<canvas>`. Under the pages is a framework for drawing any picture on walls and in fullscreen views, with the player's
mouse, clicks and keys.

Lumen needs Minestom `2026.10.07-26.2` (Minecraft 26.2) and Java 25. Players need Lumen's resource pack, which Lumen
builds and can serve itself.

## Status

The port from MC GUI's Bukkit plugin to a Minestom library is in progress. [`PORTING.md`](PORTING.md) maps every
upstream file to what happens to it and is updated as each phase lands. The API documentation follows once the API
exists.

| Module | What |
|---|---|
| `core/` | The HTML and CSS renderer, the canvas and its map color encodings, the shaders and the pack builder. No Minestom dependency |
| `minestom/` | Walls, views, input, sessions, page features, events and the `Lumen` API |
| `scripts/` | The optional JavaScript canvas engine (Rhino and Babel) |
| `examples/` | A runnable Minestom demo server and the example pages |

Build with `./gradlew build`.

## Modifications

Lumen is a modified version of MC GUI 0.9.0 by resourcepack.ai, ported to Minestom. It is not MC GUI, and it is not
made, approved or supported by resourcepack.ai.

Started 2026-12-07. Changed so far:

- Renamed to Lumen, with the base package `net.dustydunes.lumen`.
- Turned into a Gradle multi-module build (`core`, `minestom`, `scripts`, `examples`) on Java 25 and Minestom
  `2026.10.07-26.2`.
- Removed upstream's contributor agreement, JitPack setup, CI, release workflows and bench machine tooling.

Planned, phase by phase (see [`PORTING.md`](PORTING.md)):

- A Java API on a `Lumen` instance in place of the plugin's commands, `config.yml` and `screens.yml`.
- Walls, fullscreen views and overlays rewritten on Minestom. The no-pack fallback (armor-stand camera, server-placed
  pointer, dithered vanilla colors) is removed: views and walls need the pack.
- HUD hiding by packet interception, Spigot and Paper reflection, Folia threading, Geyser detection, PlaceholderAPI,
  `data-console`, telemetry, the update check and every command removed.
- Pages loaded from a folder, the classpath or memory; placeholders through a resolver API; events as Minestom events.
- The resource pack exposed as bytes and SHA-1, with the built-in pack server on by default. Uploading to
  resourcepack.ai's pack host and merging with other plugins' packs are removed.
- The script engine as a normal dependency, with its download from resourcepack.ai's CDN removed.

## License

AGPL-3.0-or-later, with additional terms under its section 7. Copyright (C) 2026 Josh (@joshdevous) and Stephen
(@stephendotgg), resourcepack.ai, for MC GUI; Lumen's changes are under the same license and terms. See
[`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).

- A copy you give anyone comes with its source, under the same license.
- A server that runs a changed version publishes that version's source to its players.
- A version based on this keeps the credit above, has a name of its own, and is not passed off as an original work.

The bundled fonts keep their own license, the SIL Open Font License (`fonts/*-OFL.txt`).
