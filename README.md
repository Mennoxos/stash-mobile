# Stash Mobile

A native Android client for [Stash](https://github.com/stashapp/stash), styled after the **Matte Stash** plugin and wired into the **Stash Stats** and **Stash Social** plugins.

<p>
<img src="docs/screenshots/02-home.png" width="180">
<img src="docs/screenshots/04-scene.png" width="180">
<img src="docs/screenshots/05-shorts.png" width="180">
<img src="docs/screenshots/06-social.png" width="180">
</p>

## Features

- **Full library**: scenes, performers, studios, tags, groups, galleries, images and markers, with sorting, filters (rating, resolution, duration, organized, favourites, watched), infinite scroll and pull to refresh.
- **Home**: library stats, "your week" from Stash Stats, continue watching, recently added, favourite performers, recently played, unwatched, top rated and random picks.
- **Stable player** (Media3/ExoPlayer): direct play when the device can decode the file, automatic fallback to HLS → DASH → MP4 → WebM transcodes on errors, network retries, decoder fallback, resume position, double-tap seek, speed, loop, zoom, marker ticks and sprite previews on the seek bar, fullscreen and picture-in-picture.
- **Shorts**: a vertical, TikTok-style feed with a pre-buffered player pool. Sources: short clips, vertical videos, everything, markers, unwatched, favourites, a tag, or Social posts. Double-tap to like, O counter, rating, mute and open-full.
- **Scene page**: rating, O count, organized, performers, tags, markers (add one at the current time), your watch stats, galleries, groups and "more with" rows.
- **Matte look**: palettes (matte, oled, slate, warm, forest), accents, density, font style, reduce motion, blur. Can follow the Matte Stash plugin settings on your server.
- **Stash Stats**: plays are reported with the plugin's `record` operation (same event format as the web plugin), plus a stats dashboard with activity, week/hour grid, top performers/tags/studios and history.
- **Stash Social**: feed, stories, likes and comments, read from and written to the Social plugin's store.
- Stash's own play count, O history and resume time are updated too.
- Global search with recent searches, random scene, image viewer with zoom and swipe.

## Install

Grab the APK from the pull request or a release, install it, then sign in with your server URL (for example `http://192.168.1.10:9999`) and an API key from *Settings → Security* in Stash (leave empty if you use no auth).

## Build

Requirements: JDK 17+, Android SDK with platform 37 (minor 2).

```bash
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest    # unit tests + Robolectric screen walkthrough
./gradlew :app:testDebugUnitTest --tests '*ScreensTest*' -Proborazzi.test.record=true   # refresh screenshots in app/build/screens
```

The release build is signed with the debug key so it installs straight away. Swap in your own signing config before publishing.

## Stack

Kotlin 2.5, Jetpack Compose (Material 3), Media3 1.11, OkHttp, kotlinx.serialization, Coil, DataStore. Talks to Stash over GraphQL with the `ApiKey` header.
