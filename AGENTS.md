# AGENTS.md

Rules for anyone, human or AI, working in this repository. **Keep this file current.** When the maintainers set a rule, give feedback or change a decision, update this file in the same change.

## The project

Lumen puts HTML and CSS pages into Minecraft for vanilla clients, on walls of maps and in fullscreen views, as a library for Minestom servers with a Java API and no commands. It is a modified version of MC GUI 0.9.0 by resourcepack.ai, ported from a Bukkit plugin; [PORTING.md](PORTING.md) maps every upstream file to what happened to it.

Lumen is a product of its own. It never depends on the network that runs it.

## Layout

```
build-logic/                Gradle convention plugins (lumen.java-conventions, lumen.library-conventions)
gradle/libs.versions.toml   all dependency versions
core/                       the HTML and CSS renderer, the canvas and map color encodings, shaders and the pack builder; no Minestom
minestom/                   walls, views, input, sessions, page features, events and the Lumen API
scripts/                    the optional JavaScript canvas engine (Rhino and Babel)
examples/                   a runnable Minestom demo server and the example pages
```

Modules are Gradle projects named `lumen-<module>`, published as `net.dustydunes.lumen:lumen-<module>`. `examples` is not published.

## License rules

These come from the AGPL and the section 7 terms in [NOTICE.md](NOTICE.md), and are not negotiable.

- `LICENSE` and `NOTICE.md` stay exactly as they are, and so does every copyright notice.
- The project is Lumen. Never present it as MC GUI, or as made, approved or supported by resourcepack.ai. Their names appear only in the credit and in truthful "based on MC GUI" statements.
- The credit, verbatim: `Based on MC GUI by resourcepack.ai (https://mcgui.dev)`. It stays near the top of `README.md` and in the one INFO line Lumen logs when it starts, next to Lumen's name and version.
- The README's Modifications section lists what changed from MC GUI 0.9.0, with dates. Update it with each change that matters.
- Lumen stays AGPL-3.0-or-later with the same section 7 terms. Nothing GPL-only or incompatible comes in; a piece vendored from elsewhere keeps its own header and says where it came from.

## Code style

- **No comments in Lumen's own code.** That covers code, build scripts, CI workflows and config files. Javadoc is the only exception, and never on fields. The why that upstream wrote in comments (client behavior, measurements, traps) goes into the class or method Javadoc of the code that rewrites it, or into [NOTES.md](NOTES.md). Code moved from MC GUI unchanged keeps its comments until it is rewritten.
- **Always use `this.` and `super.`** for fields and for instance and inherited method calls, wherever the language allows it.
- **No awkward line breaks.** Don't split a call chain or an expression across lines just to fit. Pull a part out into a well-named local variable. Builders and long argument lists may span lines.
- **No braces around a single statement.** An `if`, `for` or `while` with one statement puts it on the same line. Braces only when the body has more than one statement, or an `else` follows.
- **Use whitespace to group code.** Put blank lines between members, and inside method bodies between logical steps (setup, work, return).
- **Proper OOP, one responsibility per class.**
- **One kind of thing per package.** Split a package with more than about six classes, or with two kinds of class side by side.
- **No single-use constants.** Inline a number, name or text used in one place. Keep a constant only when several places share it, when it's part of the API, or when it caches something costly to build.
- **Listeners are named `<Thing>Listener`** and live in a `listeners` package.
- **Use Lombok wherever it removes boilerplate.** Prefer records for plain immutable data.
- **Log through SLF4J with `@Slf4j`.** Libraries depend on `slf4j-api` only and leave the logging backend to the host. Log errors meant for operators as one clear message.
- **Write tests for anything with a format, ordering or cleanup.** Tests use JUnit 6 and live in `src/test/java`. Use Minestom's test kit (`net.minestom:testing`) for what runs headless: events, sessions, packets sent.

## Rules

- **The API is an instance, not a singleton.** Everything goes through a `Lumen` made by its builder, so a server can hold several and tests can make their own.
- **`core` has no Minestom and no Bukkit.** It is the renderer and the picture model; it stays testable on its own.
- **Mind Minestom's threading.** There is no main thread: each instance and its chunks tick on their own threads. Change an entity only from its own tick, its events or tasks scheduled on it; reach another through its acquirable. Every API callback documents which thread it runs on.
- **Behavior a real client must confirm** (shaders, the camera, the pointer) is never called working because it compiles. Say what to check in a 26.2 client.
- **British English for players, American English for code.** Everything a player reads is British (colour, armour). Code, Javadoc, commits and docs are American.
- **Java 25.** Gradle build scripts use the Kotlin DSL. Every dependency version goes in `gradle/libs.versions.toml`, and common build setup in `build-logic`.
- **Minestom `2026.10.07-26.2`** (Minecraft 26.2). Check Minestom APIs against that version's sources, not memory.

## Workflow

- **No self-attribution, ever.** AI agents must not add `Co-Authored-By` trailers, "Generated with ..." footers or any other credit to themselves in commits, PRs, issues, code, comments or docs.
- The default branch is **`main`**. Changes go through pull requests, and CI builds every PR and every push to `main`.
- Don't commit or push unless asked.
