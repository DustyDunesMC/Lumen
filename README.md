# Lumen

Based on MC GUI by resourcepack.ai (https://mcgui.dev)

Lumen shows HTML and CSS pages in Minecraft to players on vanilla clients. A page can hang on a wall of maps, or fill
the player's screen, where they point with the mouse and click. Lumen is a library for [Minestom](https://minestom.net)
servers. A server opens pages from Java, and players get no in-game commands.

Lumen runs no browser. It has its own HTML and CSS renderer, so pages are static HTML and CSS. Links, hover states,
scrolling, sounds and some form controls work in game. A page can also run JavaScript that draws on a `<canvas>`.
Below the pages sits a framework that draws any picture on walls and in fullscreen views and reports the player's
mouse, clicks and keys.

Lumen needs Minestom `2026.10.07-26.2` (Minecraft 26.2) and Java 25. Players need Lumen's resource pack. Lumen builds
the pack and can serve it over HTTP itself.

## Status

The port from MC GUI's Bukkit plugin to a Minestom library is in progress. [`PORTING.md`](PORTING.md) lists every
upstream file and what happens to it, and each phase updates it. API documentation comes once the API exists.

| Module | What |
|---|---|
| `core/` | The HTML and CSS renderer, the canvas and its map color encodings, the shaders and the pack builder. No Minestom dependency |
| `minestom/` | Walls, views, input, sessions, page features, events and the `Lumen` API |
| `scripts/` | The optional JavaScript canvas engine (Rhino and Babel) |
| `examples/` | A runnable Minestom demo server and the example pages |

Build with `./gradlew build`.

## Modifications

Lumen is a modified version of MC GUI 0.9.0 by resourcepack.ai, ported to Minestom. It is not MC GUI. resourcepack.ai
did not make, approve or support it.

The port started on 2026-12-07. Changes so far:

- The project is renamed to Lumen, with the base package `net.dustydunes.lumen`.
- The build is a Gradle multi-module build (`core`, `minestom`, `scripts`, `examples`) on Java 25 and Minestom
  `2026.10.07-26.2`.
- Upstream's contributor agreement, JitPack setup, CI, release workflows and bench machine tooling are removed.

Planned changes, phase by phase (see [`PORTING.md`](PORTING.md)):

- A Java API on a `Lumen` instance replaces the plugin's commands, `config.yml` and `screens.yml`.
- Walls, fullscreen views and overlays are rewritten on Minestom. The no-pack fallback goes (the armor-stand camera,
  the server-placed pointer and dithered vanilla colors), so views and walls need the pack.
- Removed: HUD hiding by packet interception, Spigot and Paper reflection, Folia threading, Geyser detection,
  PlaceholderAPI, `data-console`, telemetry, the update check and every command.
- Pages load from a folder, the classpath or memory. Placeholders come from a resolver API. Page events are Minestom
  events.
- The resource pack is available as bytes and a SHA-1, and the built-in pack server is on by default. Uploads to
  resourcepack.ai's pack host and merging with other plugins' packs are removed.
- The script engine is a normal dependency. Its download from resourcepack.ai's CDN is removed.

## License

AGPL-3.0-or-later, with additional terms under its section 7. MC GUI is Copyright (C) 2026 Josh (@joshdevous) and
Stephen (@stephendotgg), resourcepack.ai. Lumen's changes are under the same license and terms. See
[`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).

- A copy you give anyone comes with its source, under the same license.
- A server that runs a changed version publishes that version's source to its players.
- A version based on this one keeps the credit above, has a name of its own, and does not pass itself off as an
  original work.

The bundled fonts keep their own license, the SIL Open Font License (`fonts/*-OFL.txt`).
