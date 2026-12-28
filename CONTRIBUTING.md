# Contributing to Lumen

Lumen is Dusty Dunes' fork of MC GUI 0.9.0, ported to Minestom. [`AGENTS.md`](AGENTS.md) has the code style and the
rules. [`NOTES.md`](NOTES.md) explains what is not obvious about the code, and [`PORTING.md`](PORTING.md) tracks the
port.

- Branch from `main` and open a pull request into `main`. CI runs `./gradlew build` on every pull request.
- Titles follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) (`feat:`, `fix:`, `perf:` and
  so on).
- Run `./gradlew build` (JDK 25) before you push.
- Check shaders, the camera and the pointer in a 26.4.1 client, and say in the pull request what you checked and how.

Contributions fall under the project's license, AGPL-3.0-or-later with the additional terms in
[`NOTICE.md`](NOTICE.md).
