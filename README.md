# Stash Mobile

A native Android client for [Stash](https://github.com/stashapp/stash), built for phones: a dark, animated, mobile-first design with a TikTok-style Shorts feed.

<p>
<img src="docs/screenshots/02-home.png" width="180">
<img src="docs/screenshots/04-scene.png" width="180">
<img src="docs/screenshots/05-shorts.png" width="180">
<img src="docs/screenshots/09-performer.png" width="180">
</p>

## Features

- **Full library**: scenes, performers, studios, tags, groups, galleries, images and markers, with sorting, filters (rating, resolution, duration, organized, favourites, watched), infinite scroll and pull to refresh.
- **Home**: a swipeable featured hero, continue watching (with time left), recently added, favourite performers, unwatched, browse by tag, top rated, recently played and random picks.
- **Stable player** (Media3/ExoPlayer): direct play when the device can decode the file, automatic fallback to HLS → DASH → MP4 → WebM transcodes on errors, network retries, decoder fallback, resume position, fullscreen and picture-in-picture.
- **Player controls**: double-tap the sides to skip (taps add up), press and hold for 2× (configurable), swipe sideways to scrub with sprite previews, swipe up/down for brightness (left) and volume (right) in fullscreen, marker chapters with previous/next, a control lock, speed and stream picker, loop, zoom, and an up-next countdown when a scene ends.
- **Shorts**: a vertical, TikTok-style feed with a pre-buffered player pool. A Stash / RedGifs switch sits at the top, and one feed pill under it opens a picker with every feed as a card: short clips, vertical videos, everything, markers, unwatched, favourites or tags for Stash; trending, new, top week/month, following, saved and search for RedGifs. Double-tap to like, O counter, rating, mute and open-full.
- **Organize** (Library → Organize): a swipeable deck of files that need attention. Swipe right when a file is done (it's marked organized), left for later, up to mark it for deletion (adds the tag "Marked for deletion", nothing is deleted). A performer is recommended for scenes but not required (one-shots can be marked done without one); images come in folder batches and need a gallery (a performer is recommended). Under each card, suggestions come from the file name (names and aliases, also spelled `ava.lane` or `AvaLane`), from other files in the same folder, from the picked gallery's people, and from what you used last, so most files take one or two taps. "New gallery" makes a gallery named after the folder. Undo, a "done today" counter and queues for not organized, no performer, no gallery and no tags.
- **Edit** on a scene page opens the same editor for one scene: performers, studio and tags with suggestions, search and create.
- **Heat bar**: the seek bar shows where a scene gets watched most (and where O was pressed), and a "Best part" pill jumps there. With the [Stash Stats](https://github.com/Mennoxos/stash-stats) plugin installed, the heat is shared with the web player and your other devices; phone sessions are sent there too (Settings → Player can turn that off). Without it, the phone keeps its own heat.
- **Gallery tab**: galleries and images behind one switch, each with search, sort and filters.
- **Navigation**: pages glide in from the right; going back (button, gesture or Android predictive back) shrinks the page into a rounded card that follows your finger and slides away. Tabs drift in the direction of the tab you picked.
- **Scene page**: rating, O count, organized, performers, tags, markers (add one at the current time), galleries, groups and "more with" rows.
- **Look and feel**: Midnight, OLED, Graphite, Ocean and Plum backgrounds, seven accents, spacing and grid options, privacy blur. Cards morph into the player when opened, pages slide, buttons spring, lists load with shimmer placeholders; reduce motion and haptics can be turned off.
- Stash's own play count, O history and resume time are updated too.
- Global search with recent searches, random scene, image viewer with zoom and swipe.
- **Up next queue**: long-press any scene for Queue or Play next, or tap Queue on a scene page. The player plays your queue before its own "more with" pick, a strip on the scene page says what's next, and Library → Up next lets you reorder, shuffle, clear or play all. Each server keeps its own queue.
- **Sleep timer** on the scene page: pause after 5 to 90 minutes, or stop when the scene ends.
- **Insights** (Library → Insights): time watched, how much of the library you've seen, and your most watched performers, studios and tags as animated bars, plus your most played and most O scenes.
- **Customizable Home**: Settings → Home picks which rows show and in what order. Random picks reshuffle from their header.
- **Privacy**: lock the app with fingerprint, face or screen lock (asked again after a minute away), and hide it from the recent apps screen.
- **Launcher shortcuts**: long-press the app icon for Shorts, Surprise me, Up next and Organize.
- Quick sheet extras: clear a scene's progress (drops it from Continue watching), jump to its Shorts.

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
