# beta — watch live

A fast, open source IPTV player for **Android, Android TV and Windows**. Every category,
notice and channel comes from a single JSON API, so the whole catalog — and even the
update link — can change on your server without a new build.

[![CI](https://github.com/johirxofficial/beta/actions/workflows/build.yml/badge.svg)](https://github.com/johirxofficial/beta/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**Version 5.3.1** · developer **johirxofficial** · Kotlin + Jetpack Compose + Media3 · Electron + native mpv for Windows

## Download

| Platform | File |
| --- | --- |
| Android phone / tablet / TV | `beta-v5.3.1.apk` from [Releases](https://github.com/johirxofficial/beta/releases) |
| Windows 10 / 11 (64-bit) | `beta-5.3.1-portable.exe` from the same release |

The APK is also published as **`beta-latest.apk`**, which always points at the newest
release — that is the URL the in-app updater uses. On Windows just run the portable `.exe`;
there is no installer.

> **Clean install required for v5.0.0 users:** the project moved from the `x` name to
> **beta**, including the Android application id (`com.johirxofficial.beta`). Android
> treats that as a different app, so uninstall the old **X** build once, then install
> **beta 5.3.0**. The old and new apps cannot be updated in place.
>
> **One-time clean install for pre-5.3.0 beta users:** earlier CI builds used a fresh debug
> key on every run, so Android rejected in-place updates. Starting with 5.3.0, releases use
> a stable signing key. Uninstall the old beta once, install 5.3.0, and future releases
> update normally.

## What's new in 5.3.1

- **Catalog loaded from GitHub.** Android and Windows now read the catalog from
  `docs/api/categories.json` on the `main` branch, so adding or changing a source no longer
  needs a new build.
- **New StreamX source.** The refreshed catalog adds the StreamX server alongside Funtime,
  Toffee, SuperNet and the existing inline channels.

## What's new in 5.3.0

- **Private source UI.** The API URL, host, playlist URL and stream URL are no longer shown
  anywhere in the app. Error text is sanitized so a data-source address is not leaked.
- **Native Windows player.** Desktop playback now runs in **mpv**, a strong native player
  with its own controls, playlist, hardware decoding and keyboard shortcuts. The old
  HTML5 / `hls.js` / `mpegts.js` player has been removed.
- **ExoPlayer default controls on Android.** Manual playback buttons were replaced by the
  Media3 `PlayerView` controller. Channel list, favorites, aspect ratio, rotation and PiP
  are still available.
- **Automatic GitHub release detection.** Android and Windows check the repository's
  latest GitHub release, show the version, and prompt to update even when the data server
  is down.
- **Telegram support on failure.** Catalog, playlist and player failures show a Telegram
  contact for urgent help. Override the handle with
  `-Pbeta.telegramUsername=@your_handle` or `support.telegram` in the catalog.
- **Android TV group tabs.** Group chips now scroll automatically as remote focus moves
  through them.
- **Default ExoPlayer + mpv** keeps the app friendly on phones, TVs and desktop.

## Features

- Category catalog loaded from one JSON API — no cache, always fresh
- Two source modes per category:
  - `source.type = "playlist"` — downloaded and parsed on demand
  - `source.type = "inline"` — channels played straight from the API response
- Android playback through Media3/ExoPlayer: HLS, MPEG-TS, MP4, MKV, WebM, DASH, MP3/AAC
- Windows playback through native **mpv**: HLS, MPEG-TS, MP4 and more, with hardware decoding
- Per-channel `Referer`, `User-Agent`, `Cookie` and `Origin` headers
- Instant search, group filter, favorites and recently watched
- Notice marquee and automatic GitHub release update prompts
- List/grid layouts, dark/light/system theme, focus rings for remotes
- Data-source details hidden from the UI; full secrecy requires a server-side gateway

## Player controls

### Android phone / tablet

| Action | How |
| --- | --- |
| Show or hide controls | Tap the video; ExoPlayer hides them automatically |
| Play / pause | ExoPlayer controller, Space, or the media play/pause key |
| Previous / next channel | ExoPlayer next/previous buttons, remote channel up/down, or D-pad left/right while controls are hidden |
| Channel list | **Channels** button, **Menu**, **C** or **L** |
| Rotate | **Landscape / Portrait** button, or rotate the device |
| Aspect ratio | **Fit → Zoom → Fill** |
| Picture-in-picture | **PiP** (Android 8.0+, phones/tablets) |
| Favorite | **Save / Saved** in the top bar, or **F** |
| Back | **Back** button or system Back (closes the channel list first) |

### Android TV / Google TV

The default ExoPlayer controller is fully D-pad driven. The channel list opens with
**Menu**, channel up/down changes channels, and group chips scroll automatically as focus
moves. Rotation and PiP buttons are hidden on TV.

### Windows desktop

Playing a channel opens the native **mpv** fullscreen player. Use mpv's built-in controls,
playlist button, keyboard shortcuts and the mouse. Press **Esc** to return to beta.

| Key | Action |
| --- | --- |
| `Space` | Play / pause |
| `Left` / `Right` | Previous / next channel |
| `PageUp` / `PageDown` | Previous / next channel |
| `Esc` | Close the native player |

## Supported devices

| Device | Support |
| --- | --- |
| Phones (Android 5.0+) | Yes |
| Tablets & foldables | Yes, 2–6 columns |
| Android TV / Google TV | Leanback launcher + D-pad focus + banner |
| Chromebooks / Android desktop windows | Resizable, 2–6 columns |
| Windows 10 / 11 (x64) | Portable `.exe` with native mpv |
| Picture-in-picture | Android 8.0+ |

## No cache — by design

There is **no cache system** in the Android app:

- no OkHttp disk cache, no HTTP cache (requests send `Cache-Control: no-store`)
- no saved JSON snapshot, no bundled fallback catalog
- no in-memory category/playlist cache — reopening a category downloads it again

If the server is unreachable the app shows the **Reload / App update / Telegram / Close**
dialog instead of stale data. The only things kept between launches are your own settings,
favorites and watch history. The Windows app stores layouts and favorites in `localStorage`.

Channel logos and category flags are loaded with the platform image loader, which keeps its
normal image cache. That is image loading, not API data.

## Source privacy

The app hides the data endpoint, playlist URLs and stream URLs from the UI:

- no API URL field in Android or Windows settings
- no source host in the footer or player subtitle
- no stream URL fallback in channel rows
- sanitized network and player error messages
- API URL configurable only at build time with `-Pbeta.apiUrl=...`

**Important:** a client cannot keep a remote URL completely secret from a determined user.
For full protection, put a server-side gateway in front of the upstream provider and give
the app only signed gateway URLs. The UI privacy changes in 5.3.0 stop casual source
disclosure; they are not a substitute for a server-side proxy.

## Telegram support

The default contact is **@johirxofficial**. Change it without editing code:

```bash
./gradlew :app:assembleRelease -Pbeta.telegramUsername=@your_handle
```

Or set it in the catalog:

```json
"support": { "telegram": "@your_handle" }
```

The app shows the handle in catalog, playlist and player failure dialogs.

## Changing the API

The default API is the catalog hosted in this repo. It is intentionally not shown in the
app. Bake in your own endpoint at build time:

```kotlin
// app/build.gradle.kts
buildConfigField(
    "String",
    "DEFAULT_API_URL",
    "\"https://your-server.com/categories.json\"",
)
```

or pass `-Pbeta.apiUrl=https://your-server.com/categories.json` to Gradle.

A public demo catalog also lives in this repo:

```
https://raw.githubusercontent.com/johirxofficial/beta/main/docs/api/default-categories.json
```

## JSON API format (v2)

```json
{
  "schema": "beta.catalog.v2",
  "app": "beta",
  "app_info": {
    "name": "beta",
    "tagline": "watch live",
    "developer": "johirxofficial",
    "version": "5.3.1",
    "version_code": 531,
    "homepage": "https://github.com/johirxofficial/beta"
  },
  "updated": "2026-12-06 12:00",
  "source": "beta private catalog",
  "stats": { "categories": 2, "channels": 851 },
  "notices": [
    "beta 5.3.1 — new StreamX source and a refreshed catalog loaded from GitHub."
  ],
  "support": { "telegram": "@johirxofficial" },
  "update": {
    "latest_version": "5.3.1",
    "version_code": 531,
    "apk_url": "https://github.com/johirxofficial/beta/releases/latest/download/beta-latest.apk",
    "desktop_url": "https://github.com/johirxofficial/beta/releases/latest",
    "message": "New StreamX source and a refreshed catalog loaded from GitHub.",
    "size_mb": 11.5
  },
  "categories": [
    {
      "id": "indian",
      "name": "Indian",
      "type": "country",
      "logo": "https://flagcdn.com/w80/in.png",
      "count": 849,
      "source": {
        "type": "playlist",
        "format": "auto",
        "url": "https://iptv-org.github.io/iptv/countries/in.m3u"
      }
    },
    {
      "id": "featured",
      "name": "Featured",
      "type": "mixed",
      "count": 2,
      "source": {
        "type": "inline",
        "channels": [
          {
            "name": "Channel One",
            "url": "https://example.com/live/one.m3u8",
            "logo": "https://example.com/one.png",
            "group": "Entertainment"
          }
        ]
      }
    }
  ]
}
```

### Playlist URLs

`source.url` may point at **any** endpoint: `.m3u`, `.m3u8`, `.php`, `.txt`, an Xtream
`get.php?...` route, or a URL with no extension. The app fetches the response and detects:

1. M3U/M3U8 content (`#EXTM3U` / `#EXTINF`)
2. JSON channels (`{"channels":[...]}`, a bare array, or a nested `source.channels`)
3. A plain list of stream URLs, one per line

Relative stream URLs in an M3U playlist are resolved against the playlist URL.

### Notices and app update

| Key | Type | Meaning |
| --- | --- | --- |
| `notices` | `string[]` | Lines shown in the marquee under the header |
| `support.telegram` | `string` | Telegram handle shown on failures |
| `update` | `object` | App update metadata |
| `update.latest_version` | `string` | Version shown in Settings, e.g. `"5.3.0"` |
| `update.version_code` | `int` | Android `versionCode` of the new APK |
| `update.apk_url` | `string` | Direct APK download used by **Update now** |
| `update.desktop_url` | `string` | Page opened by the Windows app |
| `update.message` | `string` | Release notes shown in the update section |
| `update.size_mb` | `number` | Optional size hint |

Android also checks `https://api.github.com/repos/johirxofficial/beta/releases/latest`
independently of the catalog. If a newer release exists, the app shows its version and an
update prompt even when the data server is down.

The updater downloads with OkHttp into `cacheDir/updates`, then hands the file to the
system installer through a `FileProvider`. The app never installs anything silently:
Android shows its normal confirmation dialog. `REQUEST_INSTALL_PACKAGES` is declared so
the installer can be opened.

### Category and channel fields

| Field | Meaning |
| --- | --- |
| `id` / `slug` | Stable id (falls back to a slug of `name`) |
| `name` / `title` | Display name |
| `logo` / `icon` | Category or channel image |
| `type` | Free-form category label, e.g. `country`, `genre`, `mixed` |
| `count` / `channels_count` | Number shown before the playlist is opened |
| `source.type` | `inline` or `playlist` |
| `source.url` | Playlist endpoint (any extension) |
| `source.channels` | Inline channel array |
| Channel `url` / `link` / `stream` / `m3u8` | Stream URL (http, https, rtsp, rtmp) |
| Channel `group` / `group_title` | Group header + subtitle |
| Channel `headers` | Extra HTTP headers: `Referer`, `User-Agent`, `Cookie`, `Origin` |

### M3U playlists

```m3u
#EXTM3U
#EXTINF:-1 tvg-id="one" tvg-logo="https://example.com/one.png" group-title="News",Channel One
#EXTVLCOPT:http-referrer=https://example.com/
https://example.com/live/one.m3u8
#EXTINF:-1,Channel Two
https://example.com/live/two.ts
```

`tvg-logo`, `tvg-name`, `group-title`, `#EXTGRP`, `#EXTVLCOPT` (referrer / user agent /
cookie), `#KODIPROP` stream headers and both quoted/unquoted attributes are read. Duplicate
stream URLs are skipped, and M3U, Xtream `m3u_plus`, and plain URL lists are supported.

## Build from source

### Android

Requirements: JDK 17 and Android SDK API 35 — or just let GitHub Actions do it.

```bash
./gradlew :app:testDebugUnitTest     # parser tests
./gradlew :app:assembleDebug         # app/build/outputs/apk/debug/
./gradlew :app:assembleRelease       # app/build/outputs/apk/release/
```

### Windows desktop app

Requirements: Node.js 20+ and 7-Zip. The native mpv player is downloaded automatically
into `desktop/bin/mpv` and bundled into the portable EXE.

```bash
cd desktop
npm install
npm start        # run the app (fetches mpv on first run)
npm run dist     # release/beta-5.3.1-portable.exe
```

CI runs the tests, builds both APKs and the Windows exe on every push; pushing a `v*` tag
publishes `beta-vX.Y.Z.apk`, `beta-latest.apk` and `beta-<version>-portable.exe`.

## Releasing

1. Bump `versionCode` / `versionName` in `app/build.gradle.kts`, `version` in
   `desktop/package.json`, and the version fields in `docs/api/categories.json`.
2. Update `.github/RELEASE_NOTES.md`.
3. Commit and push `main`, then push the matching tag:

   ```bash
   git tag v5.3.1
   git push origin main --tags
   ```

4. GitHub Actions publishes the new APK and portable EXE to the release. Editing catalog
   sources alone only needs steps 1-3 if you want a new version number; the catalog itself
   is served from `main` and needs no build.

Release APKs are signed with a stable keystore supplied by the repository Actions secrets
`BETA_KEYSTORE_BASE64`, `BETA_KEYSTORE_PASSWORD`, `BETA_KEY_ALIAS` and `BETA_KEY_PASSWORD`.
Keep the keystore and credentials in `.secrets/` (gitignored) and back them up; losing them
breaks in-place updates. When the secrets are absent — local builds and pull requests — the
release build falls back to debug signing so it still installs for testing.

## Project layout

```
app/src/main/java/com/johirxofficial/beta/
├── MainActivity.kt            # theme-aware activity, edge-to-edge system bars
├── BetaApp.kt                 # Coil image loader
├── data/
│   ├── Models.kt              # Channel, Category, Catalog, AppUpdate
│   ├── PlaylistJsonParser.kt  # v2 source parsing + support/update
│   ├── M3uParser.kt           # M3U / M3U8 / Xtream parsing
│   ├── Repository.kt          # network only + GitHub release check
│   ├── Settings.kt            # private endpoint, theme, layouts, playback
│   ├── UpdateManager.kt       # APK download + package installer
│   └── UserDataStore.kt       # favorites + history
└── ui/
    ├── AppRoot.kt             # navigation + player channel list
    ├── HomeScreen.kt          # header, ticker, favorites, category grid/list
    ├── ChannelsScreen.kt      # search, groups, auto-scrolling TV chips
    ├── PlayerScreen.kt        # ExoPlayer default controls, channel list, PiP
    ├── SettingsSheet.kt       # layouts, playback, update, about
    └── theme/                 # dark + light BetaTheme

desktop/                      # Electron app for Windows
├── main.js                   # window, catalog bridge, native mpv process
├── preload.js                # isolated betaapi IPC bridge
├── scripts/fetch-mpv.ps1     # downloads the Windows mpv build
├── renderer/                 # index.html, styles.css, app.js
└── assets/                   # beta icon.png + icon.ico
```

`docs/api/categories.json` is the public demo catalog. It is generated from public
[iptv-org](https://github.com/iptv-org/iptv) playlists and contains no private server
credentials. `tools/migrate_catalog_v2.py` converts an older catalog to the v2 layout.

## Third-party player

The Windows build bundles **mpv** (GPLv2+) from
[shinchiro/mpv-winbuild-cmake](https://github.com/shinchiro/mpv-winbuild-cmake). The mpv
source is available from the mpv project and that build repository. Android uses
[Media3/ExoPlayer](https://github.com/androidx/media).

## Disclaimer

This app is only a player and ships no content of its own. The demo catalog links to
publicly available playlists; stream availability and geo-restrictions are controlled by
their providers. If you add streams, make sure you have the right to distribute them in
your country.

## License

MIT — see [LICENSE](LICENSE).
