# OnePlus Ace3V

[![Build APK](https://github.com/Chungchuyen/OnePlus-Ace3V/actions/workflows/build.yml/badge.svg)](https://github.com/Chungchuyen/OnePlus-Ace3V/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/Chungchuyen/OnePlus-Ace3V)](https://github.com/Chungchuyen/OnePlus-Ace3V/releases/latest)

A personal all-in-one root/LSPosed app for the **OnePlus Ace 3V** running
ColorOS, merging several modules into a single APK with a unified
Jetpack Compose interface. It is a device-specific build derived from the
maintainer's ColorOS Plus v2.6.9, rewritten with a Compose main app
(the only exception is the Facebook login WebView), COUI-style components
and a true-black AMOLED theme.

- Main app: `com.oneplus.ace3v`
- Companion Video Engine: `com.oneplus.ace3v.videoengine` (separate APK in
  each release, managed from inside the app)

> **Status:** personal project, developed and tested on the maintainer's
> OnePlus Ace 3V (PJF110, ColorOS 17). Other devices and ColorOS versions
> are not tested and not claimed to be supported.

## Features

One APK contains the main app plus these modules:

- **OnePlus Guard** — battery and bootloader information, keep-screen-on,
  cache cleaning, per-app network blocking and private DNS controls,
  app backup/restore including permissions, root module backup, partition
  extraction/flashing with ARB checks and verified backups.
- **Fluid Cloud lyrics** — synced lyrics (preferring word-by-word,
  duration-matched sources) shown in the ColorOS Fluid Cloud / live
  activity area, with a bounded local cache.
- **FCMfix** — keeps Firebase Cloud Messaging delivery reliable when
  ColorOS freezes Google Play services: it unfreezes the push pipeline
  when a push arrives and reconnects automatically with backoff and
  Doze maintenance-window retries. No manual button, no polling while
  healthy.
- **ColorTweaks** — InxLocker, LuckyTool features, downloads & updates
  helpers, maintenance tools, status-bar hiding, and in-app ad blocking
  (no DNS/VPN change, so carrier zero-rating for specific apps is kept).
- **Hide My Applist** — hides the installed-app list from target apps
  (e.g. banking apps cannot see root/LSPosed apps) via the official
  HMA-OSS oss-179 Zygisk module (frknkrc44, AGPL-3.0), bundled at build
  time with SHA-256 verification. The Premium entry shows module/manager
  status and installs, updates, removes (via root) and opens the HMA-OSS
  manager app. Requires Zygisk (KernelSU: ZygiskNext or ReZygisk, only
  one enabled) and a reboot after installing. Nothing is hidden by
  default.
- **Coogle** — Google Lens / Circle to Search / Gemini gesture
  integration for ColorOS.
- **Video Engine companion** — yt-dlp/FFmpeg-based video downloading,
  installed and updated from the APK shipped in each release.

The LSPosed scope covers 14 packages. Enable only one of this module or
ColorOS Plus at a time when testing hooks, and re-tick the scope after
installing a new module build.

## Requirements

- OnePlus Ace 3V (PJF110) on ColorOS 17 — the only tested configuration.
- Android 12 or newer (`minSdk 31`), arm64.
- Root (KernelSU) and LSPosed/Vector with libxposed API 102 support.
- Some features additionally use root modules managed from the companion
  screens inside the app.

## Installation

1. Download both APKs from the
   [latest release](https://github.com/Chungchuyen/OnePlus-Ace3V/releases/latest):
   the main app and the Video Engine companion.
2. Install the main APK, open it once, and let it set up the companion
   (or install the companion APK manually).
3. In LSPosed, enable **OnePlus Ace3V** and tick its scope (14 packages).
4. Reboot, open the app, and run the one-tap health check to confirm the
   scope and companion are detected.
5. Configure each module from its section in the app. Settings are stored
   locally; configuration backup/restore is available in the app and a
   backup is taken automatically before importing a configuration.

## Building

Pushing to `main` builds both APKs and publishes a release automatically
([`.github/workflows/build.yml`](.github/workflows/build.yml)). The
release tag comes from `version` in
`app/src/main/assets/scripts/module.prop`; per-version notes live in
[`changelog/`](changelog/).

Local build:

```shell
python3 tools/restore-binaries.py
./gradlew :app:assembleRelease :videoengine:assembleRelease
```

Binary assets that the maintainer's tooling cannot push as text (wrapper
jar, icons, companion zip) are stored base64-encoded in `tools/binary/`
and restored by `tools/restore-binaries.py`. Release signing reads the
keystore from GitHub Actions Secrets (`KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); no signing key or
password is stored in this repository. A local release build needs those
environment variables and `app/keystore/qt.p12`.

## Project structure

```text
app/            Main app and merged modules (Guard, Fluid Cloud, FCMfix,
                ColorTweaks, Coogle)
videoengine/    Companion Video Engine app (yt-dlp/FFmpeg)
zygisk-backend/  Zygisk backend components
tools/          Binary restore script and base64-encoded binary assets
changelog/      Per-version release notes (Vietnamese)
.github/        CI build and release workflow
RULES.md        Maintainer rules for this project
```

## Troubleshooting

- **Notifications delayed after reboot or deep sleep** — open the app
  once after updating so FCMfix reloads its configuration; it reconnects
  automatically, including from Doze maintenance windows.
- **Live Caption tile missing after reboot** — run "Install / update via
  root" in the Companion section.
- **Circle to Search slow to open** — the Google search process is killed
  while unused and cold-starts; locking the Google app in Recents avoids
  this at a small battery cost.
- **Health check reports missing scope** — re-tick the LSPosed scope for
  the new build and reboot.

## Known issues and limitations

- Tested only on the maintainer's Ace 3V / ColorOS 17; behavior on other
  devices or ROMs is unknown.
- Guard backups are integrity-checked (SHA-256) but not encrypted; older
  backups without `sha256sums.txt` cannot be restored. OTA partition
  extraction accepts HTTPS URLs only.
- The Lyricon bridge is disabled in this merged build; lyrics come from
  the built-in sources.
- The interface is primarily Vietnamese.

## Uninstallation

Disable the module in LSPosed, reboot, then uninstall the main app and
the Video Engine companion. Root modules installed through the companion
screens can be removed individually from those screens before
uninstalling.

## Changelog

Per-version notes are in [`changelog/`](changelog/) and on the
[Releases](https://github.com/Chungchuyen/OnePlus-Ace3V/releases) page.

## Credits

This project merges and adapts upstream work including ColorTweaks,
Coogle, FCMfix, HMA-OSS (Hide My Applist), InxLocker and LuckyTool. Their license and notice files
are kept in the repository root (`COLORTWEAKS-LICENSE.txt`,
`COOGLE-LICENSE.txt`, `COOGLE-NOTICE.txt`, `FCMFIX-LICENSE.txt`,
`FCMFIX-NOTICE.txt`, `INXLOCKER-LICENSE.txt`, `LUCKYTOOL-LICENSE.txt`,
`COLORLYRIC-LICENSE.txt`, `VIDEOENGINE-LICENSE.txt`,
`HMA-OSS-LICENSE.txt`).

## Disclaimer

Personal project for a rooted device. Flashing partitions, root modules
and system hooks can brick a device or break updates; use at your own
risk. Not affiliated with OnePlus, OPPO, or Google.

## License

Merged components keep their own licenses — see the `*-LICENSE.txt` and
`*-NOTICE.txt` files in the repository root. No single project-wide
license file is provided.
