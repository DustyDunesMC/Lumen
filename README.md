# Lumen

Based on MC GUI by resourcepack.ai (https://mcgui.dev)

Lumen shows HTML and CSS pages in Minecraft to players on vanilla clients. A page can hang on a wall of maps, or fill
the player's screen, where they point with the mouse and click. Lumen is a library for [Minestom](https://minestom.net)
servers. A server opens pages from Java, and players get no in-game commands.

Lumen runs no browser. It has its own HTML and CSS renderer, so pages are static HTML and CSS. Links, hover states,
scrolling, sounds and some form controls work in game. A page can also run JavaScript that draws on a `<canvas>`.
Below the pages sits a framework that draws any picture on walls and in fullscreen views and reports the player's
mouse, clicks and keys.

Lumen needs Minestom `2026.12.17a-26.4.1` (Minecraft 26.4.1) and Java 25. Players need Lumen's resource pack. Lumen builds
the pack and can serve it over HTTP itself.

## Modifications

Lumen is a modified version of MC GUI 0.9.0 by resourcepack.ai, ported to Minestom starting on 2026-12-07. It is
not MC GUI. resourcepack.ai did not make, approve or support it.

- 2026-12-11: Lumen's own code switches to American spelling (color, center), and the default pack prompt now
  says "full color". Code kept from MC GUI keeps its spelling.
- 2026-12-20: Lumen moves to Minecraft 26.4.1 and Minestom `2026.12.17a-26.4.1`. The pack has shaders for 26.4 at its
  root, and those for 26.3 in an overlay of their own.
- 2026-12-25: An overlay opens as soon as the client has shown it drew the world without the panel, where it used
  to wait at least 100 ms.
- 2026-12-25: The pack no longer replaces the game's `position_tex_color` shader, which made mods that draw with it,
  such as Essential, fail in every frame. The client leaves the hotbar, hearts and crosshair out by itself, as it is
  told it is in spectator mode while a view is open.
- 2026-12-26: A view changes who sees whom at the end of a server tick only. Doing so from the sender's thread could
  leave the whole server waiting for a lock.
- 2027-01-01: A view leaves its player's inventory alone. Their client used to show it empty while a view was open.

## License

AGPL-3.0-or-later, with additional terms under its section 7. MC GUI is Copyright (C) 2026 Josh (@joshdevous) and
Stephen (@stephendotgg), resourcepack.ai. Lumen's changes are under the same license and terms. See
[`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).

- A copy you give anyone comes with its source, under the same license.
- A server that runs a changed version publishes that version's source to its players.
- A version based on this one keeps the credit above, has a name of its own, and does not pass itself off as an
  original work.

The bundled fonts keep their own license, the SIL Open Font License (`core/src/main/resources/fonts/*-OFL.txt`).
