# SMPCore

Paper plugin (Java 21, compiled against paper-api 1.21.11) copying BagelSMP's /sell, /sellmulti, /worth, /ah, /orders, /settings, /team and /leaderboard. The README has the user-facing behavior. `docs/bagelsmp-reference.md` and `docs/bagelsmp-guis.json` are the observed BagelSMP screens to match.

- Build and unit-test with `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew build`. The output is `build/libs/smp-core-<version>.jar`. Bump `version` in `build.gradle.kts` for releases.
- For menu or command changes, also run `e2e/` against a disposable local Paper server: offline mode, whitelist off, `Tester` opped, a fresh `plugins/SMPCore`. Use free ports and stop the server afterward. mineflayer speaks 1.21.11 and 26.1 natively. Through ViaBackwards on 26.3, its bots are kicked for invalid movement, so test 26.3 by checking that the plugin starts.
- Money is a `long` of cents everywhere. Format it with `Money.brief`/`Money.full`, and parse player input with `Money.parse`.
- All game and database work runs on the server thread, through the single SQLite connection in `Database`. Exception: chat runs async, so it reads only the concurrent caches in `Settings` and `Teams`.
- Menus extend `Menu`. To change a page, sort or filter, build a new menu and `open` it. Never open or close inventories directly inside a click handler; `Menu.open`/`close` run them next tick. Items a player hands to a menu or a chat prompt must come back on close, quit and shutdown: `closed()` handlers, `ChatPrompt` onCancel, and `SMPCore.onDisable` (a disabling plugin receives no events).
- `src/main/resources/prices.yml` and `docs/bagelsmp-*` are generated from a capture by `~/Desktop/bagelsmp-bot/extract-prices.js`. That local, unversioned project also has the `explore.js` bot that made the capture. Regenerate them together rather than hand-editing a large batch. Space bot actions on live servers 1.5s or more apart.
