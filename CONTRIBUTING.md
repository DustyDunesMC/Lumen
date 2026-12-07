# Contributing to Lumen

Lumen is Dusty Dunes' fork of MC GUI 0.9.0, ported to Minestom. [`AGENTS.md`](AGENTS.md) has the code style and the
rules, [`NOTES.md`](NOTES.md) what is not obvious about the code, and [`PORTING.md`](PORTING.md) where the port stands.

- Branch from `main` and open a pull request into `main`. CI runs `./gradlew build` on every pull request.
- Titles follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) (`feat:`, `fix:`, `perf:` and
  so on).
- Run `./gradlew build` (JDK 25) before you push.
- Behavior only a real client can confirm (shaders, the camera, the pointer) is checked in a 26.2 client, and the pull
  request says what was checked and how.

Contributions are under the project's license: AGPL-3.0-or-later with the additional terms in
[`NOTICE.md`](NOTICE.md).
