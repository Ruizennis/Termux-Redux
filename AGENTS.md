# AGENTS.md — Termux Redux

Contributor and coding-agent guide for the Termux-Redux repository.

## Variants and Single Source of Truth

`app/gradle.properties` defines package identity and launcher name:

- `main`: `REDUX_PKG=com.reduxD`, `REDUX_APP_NAME=Redux`
- `test`: `REDUX_PKG=com.reduxT`, `REDUX_APP_NAME=Redux Test`

`REDUX_PKG` must stay an exact 10-character replacement for `com.termux` so binary patching preserves string lengths and offsets. `app/app/build.gradle` reads both values, injects `manifestPlaceholders.TERMUX_APP_NAME` (used directly in `AndroidManifest.xml`), passes `-DREDUX_PKG` to `ndkBuild`, and syncs `TermuxConstants.java` on `preBuild`.

## Important Files

### Build and CI
- `app/gradle.properties` — defines `REDUX_PKG` and `REDUX_APP_NAME` per branch.
- `app/app/build.gradle` — reads Redux properties, configures `applicationId`, `manifestPlaceholders`, `ndkBuild` `cFlags`, `preBuild` sync, and `:app:patchBootstrap`.
- `scripts/patch_bootstrap.py` — patches `bootstrap-aarch64.zip` paths during Gradle builds. Required for every CI and local build.
- `.github/workflows/redux-single-apk.yml` — builds `arm64-v8a` release APKs on `main` and `test` (`retention-days: 3`, `overwrite: true`). On `v*` tags, skips Actions artifact upload and publishes a GitHub Release with `softprops/action-gh-release@v2`.

### Native C Layer (`app/app/src/main/cpp/`)
- `Android.mk` — compiles `libredux_deb_hook.so` and `libredux_bridge.so` with `-DREDUX_PKG`.
- `redux_deb_hook.c` — standalone C `.deb` patcher. Rewrites `/data/data/com.termux` -> `/data/data/REDUX_PKG` in uncompressed `data.tar` / `control.tar`, preserves tar checksums, and cleans up cache. Zero network sockets or daemons.
- `redux_bridge.c` — native CLI client for `redux-open`, `redux-share`, `redux-clip`, `redux-toast`, `redux-vibrate`, `redux-dialog`, and `termux-*` aliases. Every command handles `-h`/`--help` with exit `0` before reading stdin or calling the provider.

### Bridge and Core Utilities (`app/app/src/main/java/com/termux/redux/`)
- `ReduxBridgeServer.kt` — same-UID abstract Unix domain socket server (`\0$packageName.bridge` via `LocalServerSocket`). - `ReduxBridgeProvider.kt` — content provider entrypoint handling bridge calls from native CLI tools. - `ReduxBridgeInstaller.kt` — installs `redux-*` binaries and `termux-*` compat wrappers (including `termux-open-url` and `termux-notification`) into `$PREFIX/local/bin/`.
- `ReduxNotify.kt` — implements `redux-notify` (`-p`, `-s`, `-i`, `-q`, `-h`/`--help`).
- `ReduxLinks.kt` — URL highlighting preferences and instant double-tap opener (`sUrlDoubleTapHandler`).
- `ReduxDrawerTheme.kt` — styling for the sessions drawer, including text-only `Keyboard` and `New` buttons.
- `ReduxPrefs.kt` — persisted Redux settings (`osc52Enabled` is enabled internally).
- `ReduxDebPatcher.kt` — coordinates `.deb` patching using `TermuxConstants.TERMUX_PACKAGE_NAME`.

### Compose UI (`app/app/src/main/java/com/termux/redux/ui/`)
- `ReduxSettingsScreen.kt` — Material 3 segmented settings menu (`Basics` / `Advanced`), `BackHandler` swipe-back for sub-pages, `ReduxCard` styling, `Clickable Links` under Appearance, and `About & Credits`.
- `ReduxMirrorCard.kt` — region `FilterChip` mirror picker, parallel HEAD latency ping, custom mirror add/delete, and `Apply & update`.
- `ReduxPkgInstallerCard.kt` — process-level singleton `ReduxPkgInstaller`, tap-to-resume notification, non-interactive `apt`/`dpkg` restore, `pip` compiler env vars, retry/skip loop for unavailable local `pip` packages, and cleanup of `~/pkg-list.txt` and `~/pip-list.txt`.
- `ReduxLogsCard.kt` — log viewer reading from `~/.redux/logs/`.
- `ReduxTheme.kt` — Material 3 light/dark palettes, dynamic color support, OLED mode, and Monochrome (`mono`) preset.

### Upstream Files with Redux Changes
- `app/app/src/main/AndroidManifest.xml` — uses `${TERMUX_APP_NAME}` for app/activity labels, enables `android:enableOnBackInvokedCallback="true"` (Predictive Back), and removes obsolete `tools:targetApi="m"`. - `app/app/src/main/res/xml/redux_file_paths.xml` — `FileProvider` cache roots (`updates/`, `redux_logs/`, `redux_open/`). - `app/app/src/main/res/values/strings.xml` — `TERMUX_APP_NAME` entity set to `Redux`; `TERMUX_STYLING_APP_NAME` set to `Redux:Styling`. - `app/app/src/main/res/values-night/themes.xml` — uses `@android:color/white` instead of `@color/red_400` so dialog buttons and active accents stay white. - `app/app/src/main/java/com/termux/app/terminal/TermuxTerminalSessionActivityClient.java` — calls `finishAndRemoveTask()` when the last session finishes cleanly or the service stops. - `app/terminal-view/src/main/java/com/termux/view/TerminalView.java` — exposes `sUrlDoubleTapHandler` so links open on the first double-tap.  ## Guidelines  - Gate `ensureAptHook`, `ReduxBridgeInstaller.install`, and `ReduxSetupActivity` behind bootstrap completion (`$PREFIX/bin/login` exists).
- Keep `com.termux`, `com.reduxD`, and `com.reduxT` able to run side-by-side.
- Keep `main` and `test` package identities separated strictly through `app/gradle.properties`.
- When promoting changes from `test` to `main`, preserve `main` `app/gradle.properties`:

```bash
git checkout main && git merge --no-commit --no-ff test && git checkout main -- app/gradle.properties
```

- For stable releases, push a version tag (`git tag v0.1 && git push origin v0.1`) so CI attaches the APK to a GitHub Release instead of consuming Actions artifact storage quota.
- Write Redux logs to `~/.redux/logs/`.
- Use `@android:color/white` or theme attributes in XML resources rather than raw hex values that fail resource linking.
- Check `git branch --show-current` and `app/gradle.properties` before pushing to avoid building the wrong variant.

## What Not To Do

- Do not introduce localhost/TCP servers or persistent background daemons without explicit review (the same-UID abstract Unix socket is the approved IPC mechanism).
- Do not delete `scripts/patch_bootstrap.py` — Gradle `:app:patchBootstrap` depends on it.
- Do not change `REDUX_PKG` to a string longer or shorter than 10 characters (`com.termux` length).
- Do not overwrite `main` `app/gradle.properties` when merging from `test`.
- Do not place CLI flag parsing after stdin reads in `redux_bridge.c` (`-h`/`--help` must exit `0` immediately).
- Do not leave dead code or silenced warnings behind; remove unused code directly.
- Do not hardcode `"Termux Redux"` in `AndroidManifest.xml` labels; always use `${TERMUX_APP_NAME}`.
- Do not remove upstream Termux attribution or license references from `About & Credits` and `README.md`.
