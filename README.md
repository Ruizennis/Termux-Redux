# Redux

## Termux Revisited.

[![Downloads](https://img.shields.io/github/downloads/Ruizennis/Termux-Redux/total?style=flat-square&label=downloads)](https://github.com/Ruizennis/Termux-Redux/releases) [![Latest release](https://img.shields.io/github/v/release/Ruizennis/Termux-Redux?style=flat-square&label=latest)](https://github.com/Ruizennis/Termux-Redux/releases/latest) ![Arch](https://img.shields.io/badge/arch-arm64--v8a%20only-2ea043?style=flat-square)

> **Development notice:** Redux is still in active development and is almost entirely vibe coded. Things can break, change shape, or get rewritten between builds. Back up anything you care about before switching to it.

Redux is an Android terminal emulator and Linux environment fork based on [Termux](https://github.com/termux/termux-app). It keeps compatibility with upstream Termux packages and scripts, while replacing older UI and removing the need for extra companion apps for basic Android integration.

## Contents

- [Differences from Termux](#differences-from-termux)

- [Side-by-side variants](#side-by-side-variants)

- [Built-in commands](#built-in-commands)

- [Setup and package restore](#setup-and-package-restore)

- [Settings and theming](#settings-and-theming)

- [Installation](#installation)

- [Building](#building)

- [Troubleshooting](#troubleshooting)

- [Credits and license](#credits-and-license)

## Differences from Termux

Stock Termux is solid, but a few daily friction points add up on newer versions of Android. Redux focuses on fixing those without changing how the shell itself works:

- **No companion API app required** for everyday actions. Opening files/APKs, sharing, clipboard access, toasts, vibration, dialogs, and notifications all run through a built-in native bridge over a same-UID abstract Unix socket. No localhost web server and no background daemon.
- **Regular Termux packages still work.** A small compiled C hook (`libredux_deb_hook.so`) rewrites `/data/data/com.termux` paths inside `.deb` archives on the fly, so standard repositories install cleanly under a different package ID.
- **Modern Settings UI.** Legacy preference screens are replaced with Material 3 segmented cards, dynamic colors, OLED mode, a Monochrome theme preset, and Android swipe-back navigation inside sub-pages.
- **Built-in Mirror Manager.** Switch mirrors by region, ping latency in parallel, add or remove custom mirrors, and apply/update without dropping into a curses menu.
- **First-run restore flow.** Imports `pkg` and `pip` lists in the background with tap-to-resume notifications, non-interactive conffile handling, retry/skip for unavailable local `pip` packages, and cleanup of list files afterward.
- **Day-to-day polish.** Double-tapping a URL opens it on the first double-tap. Running `exit` or pressing `Ctrl+D` on the last session closes cleanly and removes the task from Recents (`finishAndRemoveTask`). Predictive Back is enabled in the manifest. Drawer buttons use clean text-only styling, and dialog buttons use white text instead of bright red.
- **Centralized logs.** Redux writes its logs to `~/.redux/logs/` for quick inspection in Settings.

## Side-by-side variants

Redux is built from a single config (`app/gradle.properties`) so stock Termux and Redux builds can stay installed at the same time:

| Variant | Branch | Package ID | App name |
| :--- | :--- | :--- | :--- |
| Stock Termux | upstream | `com.termux` | Termux |
| Redux | `main` | `com.reduxD` | Redux |
| Redux Test | `test` | `com.reduxT` | Redux Test |

Each package ID is an exact 10-character replacement for `com.termux`, which keeps binary string lengths and offsets intact during bootstrap and package patching.

## Built-in commands

The native bridge installs these tools into `$PREFIX/local/bin/` once bootstrap finishes:

- `redux-open` — open files or URLs (auto-detects `.apk` files and hands them off to the Android package installer via `FileProvider`)

- `redux-share` — share files or piped text through the Android share sheet

- `redux-clip` — read or write the Android clipboard (`-g`/`get`, `-s`/`set`, or stdin)

- `redux-toast` — show a short or normal toast message

- `redux-vibrate` — trigger device vibration (`-d ms`)

- `redux-dialog` — prompt for text input (`text`) or yes/no confirmation (`confirm`) and print the result to stdout

- `redux-notify` — post Android notifications (`-p`, `-s`, `-i`, `-q`)

All commands support `-h` and `--help` with exit code `0` without hanging on stdin.

Common `termux-*` wrapper aliases (including `termux-open`, `termux-open-url`, `termux-share`, `termux-clipboard-get`, `termux-clipboard-set`, `termux-toast`, `termux-vibrate`, `termux-dialog`, and `termux-notification`) are also installed so existing scripts keep working.

## Setup and package restore

Bootstrap is always allowed to finish first before any Redux hooks, bridge binaries, or setup screens run. Once `$PREFIX/bin/login` exists, the setup flow can:

### Package restore (`apt` / `pkg`)

- Installs exported lists in batches of 50
- Non-interactive dpkg defaults (`--force-confdef --force-confnew`)

### Python restore (`pip`)

- Sets compiler env vars (`PATH`, `LD_LIBRARY_PATH`, `TMPDIR`)
- Retries and skips local-only packages missing from PyPI

### Progress and cleanup

- Runs in a background singleton
- Tap-to-resume notification
- Deletes `~/pkg-list.txt` and `~/pip-list.txt` when done

## Settings and theming

Settings are split into two sections styled after Chrome Material 3 layout:

- **Basics**
  - **Appearance** — theme mode (System, Light, Dark), dynamic colors, accent presets (including Monochrome), OLED mode, and clickable link highlighting
  - **Mirrors** — region filters (`All`, `Default`, `North America`, `Europe`, `Asia`, `Oceania`, `Custom`), latency pings, custom URLs, and apply/update
  - **Terminal** — styling, fonts, and background options
- **Advanced**
  - **Updates & GitHub** — repository info, PAT configuration, and release checks
  - **Backup & Setup** — setup wizard and package import
  - **Termux preferences** — remaining upstream keyboard, extra keys, and debugging controls
  - **About & Credits** — project links, upstream attribution, and license info

## Installation

Download the latest **`arm64-v8a`** APK from the [Releases](https://github.com/Ruizennis/Termux-Redux/releases) page and install it directly.

**Note:** Official releases only contain **`arm64-v8a`** builds (no `armeabi-v7a`, `x86`, or `x86_64` APKs).

Because Redux uses its own package ID (`com.reduxD` or `com.reduxT`), it will not overwrite stock Termux (`com.termux`) or replace its data directory.

To update later, install a newer APK signed with the same key over the existing app.

## Building

CI builds `arm64-v8a` release APKs via `.github/workflows/redux-single-apk.yml`:

- Pushes to `main` and `test` build a branch-labeled artifact kept for 3 days (`retention-days: 3`, `overwrite: true`).
- Pushing a version tag (`v*`) skips Actions artifact storage and publishes a GitHub Release with the APK attached and auto-generated release notes.

To build locally with Gradle, set `REDUX_PKG` and `REDUX_APP_NAME` in `app/gradle.properties` and run:

```sh
./gradlew :app:assembleRelease
```

Note that `scripts/patch_bootstrap.py` is required during `:app:patchBootstrap`. See `AGENTS.md` for architecture notes and branch workflow rules.

## Troubleshooting

- **Missing packages or failed restores:** check the logs in Settings or directly inside `~/.redux/logs/`.
- **APK install fails from CLI:** make sure you are on a build that includes the `redux_open/` `FileProvider` cache root in `app/app/src/main/res/xml/redux_file_paths.xml`.
- **Links or terminal gestures:** double-tapping a URL opens it directly; single taps keep normal terminal behavior.
- **Reporting issues:** open an issue on [GitHub](https://github.com/Ruizennis/Termux-Redux/issues) with the Android version, app variant (`Redux` or `Redux Test`), and the relevant log output.

## Credits and license

Redux is based on the open-source [Termux](https://github.com/termux/termux-app) app and relies on [termux-packages](https://github.com/termux/termux-packages) for its bootstrap and package repositories.

All upstream credit belongs to the Termux maintainers and contributors. Redux is distributed under the [GNU General Public License v3.0](https://www.gnu.org/licenses/gpl-3.0.html).
