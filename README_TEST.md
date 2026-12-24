# Redux Test (`com.reduxT`)

This branch builds **Redux Test**, a side-by-side testing variant of Termux Redux. It uses its own package ID (`com.reduxT`) so it installs cleanly alongside both **Redux** (`com.reduxD`) and stock **Termux** (`com.termux`) without touching their data.

> **Heads up:** Test builds receive work-in-progress changes before they reach `main`. Do not treat `com.reduxT` as your daily driver without backing up anything important.

## What's different in test builds

- **Side-by-side package ID:** `com.reduxT` (`Redux Test`) configured via `app/gradle.properties`
- **Auto-bundled test suite:** Test builds automatically unpack the repo's `TESTS/` scripts into `~/TESTS/` once per `versionCode` (never bundled into `com.reduxD` release builds). Everything inside `~/TESTS/` is safe to delete anytime.
- **On-demand styling fonts:** Extra `.ttf` fonts download from `main/styling-fonts/` and cache in `~/.termux/fonts/` to keep the APK lightweight (~34 MB). The default Termux font and all color schemes stay offline.

## Quick test checklist

- **Settings cleanup**
  - *Appearance*: launcher icon, wallpaper sliders (hidden with drop-down animation when translucent wallpaper mode is off), and extra-key highlight swatches (hidden with drop-down animation when Material You is on)
  - *Terminal*: color scheme picker, on-demand font picker (notice card + Default offline reset + cached indicator), and logs
- **Kitty Graphics**
  - Run `bash ~/TESTS/kitty/kitty_protocol_test.sh` (pure Bash, verifies protocol responses & security checks)
  - Run `bash ~/TESTS/kitty/kitty_visual_test.sh` (checks rendering, crop/offset, and clean top-left)

## Shipping & promoting

- Build/watch a test APK: `ghship "message" -wD`
- Test builds are intended to be bundled together and merged into `main` for a version tag (`v*`) release once verified.
