# Melodi for Android

Native Java music player for Android 8 and later. Adapted from the supplied Melody web project, including its launcher artwork and YouTube Music catalog parsing. The library, controls, queue and lyrics are native. Only the visible [YouTube IFrame Player](https://developers.google.com/youtube/iframe_api_reference) uses Android System WebView. No deployment of the web app is required.

## Free live radio

Open **Live radio** from the home screen, choose **Hits** for pop and chart music or browse **Afrobeats**, **East Africa**, **Hip-hop** or **Amapiano**. Tap a station, then lock the phone. No account, subscription or personal audio files are required. The broadcaster picks the songs and may include ads or talk. An internet connection is required and mobile data charges may apply.

- Use **Next** and **Previous** to switch between the stations in the list you started from. The lock screen and playback notification use the same queue. Pausing closes the stream. Play reconnects to the current broadcast. Stop ends the session.
- Tap **＋** to save a station to your library and the **Saved** filter. Tapping **On air** checks available song titles for the current selection. Eight stations have title feeds. Their metadata updates automatically during playback and may differ slightly from what you hear.
- The directory includes 24 stations selected using [Radio Browser](https://api.radio-browser.info/) and the [laut.fm API](https://api.laut.fm/). Searching the directory happens locally. Tuning in contacts the broadcaster and, where available, its title service. Melodi never records a broadcast. Availability depends on location, station uptime and the phone’s supported audio formats.
- Direct song selection still depends on the source. Regular YouTube playback pauses when the phone locks.

## Listen online

Tap **Listen** on the home screen. Select any track, **Play all** or **Shuffle**, then lock the phone. No personal files, links, accounts or API keys are needed. The player uses the native Android playback service. Starting a selection replaces the active queue with the visible results, beginning at the selected song. Use **⋮** beside a track to play next, enqueue, save to your library or add to a playlist.

- Browse the 126-track Internet Archive selection by genre, artist or title. The app includes a metadata index only. Audio streams over HTTPS. Most tracks are instrumental.
- Enter a style like jazz and tap **Find online** to search [Openverse](https://api.openverse.org/v1/) for additional CC0 audio from Freesound. This sends the search term to Openverse and uses Freesound's high-quality MP3 previews. Results can include loops or instrumental pieces. Tap **All** to return to the curated list.
- **Listen → Sources** opens direct streams, playlist import, online library entries and downloads. YouTube is a separate catalog with foreground playback.
- Hosted files can become unavailable. When a matching mirror is listed, Melodi tries it on preparation failure. With autoplay enabled, playback can move on to the next online selection after a failed load. Three consecutive failed selections stop playback.

### Catalog sources

[FreePD archive](https://archive.org/details/freepd) selections use individual public-domain dedications in the track metadata. Additional entries use the file-specific CC0 labels from the [FreePD mirror](https://archive.org/details/abook-music-freepd-cc0) and the [HoliznaCC0 collection](https://archive.org/details/holizna-cc-0-cosmic-waves). Mirror alternatives were matched against the original archive's file metadata. Artist, title, genre, duration and source URL are listed in [online.json](app/src/main/assets/online.json). No music is bundled in the APK.

## Background playback

Play a local file, a downloaded copy or an authorized direct HTTPS audio stream. Melodi keeps native audio playing after you leave the app or lock the phone. Android's media session provides play, pause, previous, next and seek controls for seekable audio. Headphone disconnection pauses playback. A paused session closes after 15 minutes. You can stop playback earlier from the notification or set a sleep timer in Settings.

For a YouTube catalog result, you can select **Link my audio for background play**. Choose your own audio file or select a track you already added to Melodi. A linked entry shows ♫ and plays your chosen source using the catalog title and lyric lookup. To change it, open the saved track menu and select **Link or change my audio**. Unlinking restores video playback and keeps your audio file.

When autoplay is enabled, a mixed queue skips video-only entries while the screen is off or Melodi is in the background. Playback stops if there is no eligible track left. A regular YouTube entry needs the visible embedded player. Locking the screen pauses that player. The app never converts a video into an audio stream.

## Listen

- **YouTube → Search catalog** opens YouTube Music search and suggestions. Filter by song, artist, album, playlist or video. You can also browse charts, home, moods and genres. Select a song and choose **Play in Melodi**. Alternatively use **YouTube → Play YouTube link** to paste a video URL.
- **Now playing** shows the official player above the native lyrics and queue. Use Play, Pause, the timeline or the embedded controls. **Queue** lists upcoming items. **Start radio** replaces the active queue with related tracks. **Save to Library** adds a YouTube track to the same library as local songs. Version 1.1 bookmarks appear there automatically.
- **YouTube playback** depends on the owner permitting embeds and on regional availability. Android System WebView must be available. YouTube can require another tap to start. Playback pauses when the app loses foreground and stops when leaving the YouTube player for the library. Melodi does not extract audio, bypass restrictions or save YouTube media.
- **Listen → Sources** accepts your own HTTPS audio URLs or M3U playlists of up to 500 HTTPS tracks. Use a direct stream URL for HLS. The Android media framework handles decoding. The track menu saves downloadable files up to 250 MB into private app storage. Live streams and YouTube links cannot be downloaded.
- **Add music** opens Android's system file picker. Select one or more audio files and keep the originals on the device. Tap a track to play and its heart to like it. Use the three-dot menu to change queue position, rename, manage playlists and find related music. Similar local tracks are matched using the artist prefix in filenames.
- **Lyrics** uses [LRCLIB](https://lrclib.net/docs) automatically for YouTube tracks. Melodi sends the track title and artist and compares returned durations locally. Synced matches are held in memory. For local tracks and HTTPS streams, enable **Settings → Local & stream lyrics** to allow lookup using artist and title tags or the display name. Tap the track title to expand the local player.
- **Tap a lyric line** to seek. **Options** lets you correct the artist and title, shift timing by half a second per tap or attach a UTF-8 LRC file up to 256 KB. Imported lyrics take priority on the next play. Missing or untimed results leave the lyrics view available for manual correction.
- **Playlists** supports creating, renaming, deleting, playing and shuffling collections. Favorites and most-played songs are calculated locally.
- **Settings** offers a sleep timer, light and dark themes, playback speed, autoplay, history clearing and JSON backup and restore. Backups contain file references, settings, library data, lyrics and potentially sensitive stream links in plain text. Only restore trusted files. Local tracks require existing Android file grants. Backups exclude audio and are specific to this Android app.

## Limits and privacy

The unofficial YouTube Music metadata endpoint can change or become unavailable. Search suggestions send the query to YouTube Music as you type in the catalog dialog. Personal library filtering stays local. YouTube serves the embedded player, including any ads and access checks. The app does not sign in to your YouTube account or synchronize remote libraries. An automatic lyric lookup can return no match or the wrong version. Automatic lookup preferences are preserved on the device when restoring a backup. The native audio service survives activity recreation. Android can still stop playback if the process is killed. Activity recreation can interrupt YouTube playback and downloads.

## Build

Use JDK 17, SDK 35 and Android Studio or run `./gradlew :app:assembleDebug`. The Gradle 8.9 wrapper is included. The debug APK appears under app/build/outputs/apk/debug. Signing keys are intentionally excluded. A different signing key cannot update an existing installation in place.

## Connected playback check

On a connected, unlocked Android test phone, install both debug and AndroidTest APKs signed with the same key. The standalone instrumentation runner starts an embedded non-musical clip, injects a synthetic LRCLIB response and checks automatic lookup, highlighting, pause, tap-to-seek and teardown. It uses temporary preferences for test playback.

```sh
./gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```

For a separate lock-screen check, start the following command on an unlocked test device. Turn off the screen at `READY_FOR_SCREEN_OFF` and leave it off until the check finishes. The runner uses temporary silent WAV files. It checks the media session, mixed queue, sleep timer and playback position.

```sh
adb shell am instrument -w -e background true dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```

To check live radio controls, use the same screen-off procedure on a phone with a screen lock. The test substitutes a generated silent WAV before Android opens any radio audio URL. It checks playback progress under keyguard, disabled seeking, pause, reconnection, station switching and stop. Station title requests can still run. This test does not verify the broadcasters' audio streams.

```sh
adb shell am instrument -w -e radio true dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```

To verify streaming with no library files, use the same screen-off procedure with the command below. The test mutes its own player, requests real public-domain tracks from the Internet Archive, verifies the playback clock and skips to a second track with the screen off. The test requires internet access and uses mobile data if Wi-Fi is unavailable.

```sh
adb shell am instrument -w -e online true dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```

## Standalone tests

Use JDK 17 with org.json 20240303 in json.jar. Run in a scratch directory with the source repository as REPO. Omit the live argument for offline fixture tests.

```sh
javac -cp json.jar -d classes "$REPO"/tests/*.java "$REPO"/app/src/main/java/dev/felisanod/melodi/{RadioStation,OnlineMusic,AudioQueue,Catalog,Streams,Lyrics,YoutubeId}.java
java -cp classes:json.jar dev.felisanod.melodi.PlayerChecks
java -cp classes:json.jar dev.felisanod.melodi.RadioChecks live
java -cp classes:json.jar dev.felisanod.melodi.Checks live
java -cp classes:json.jar dev.felisanod.melodi.OnlineChecks "$REPO"/app/src/main/assets/online.json live
keytool -genkeypair -keystore tone.p12 -storepass testing -alias localhost -keyalg RSA -validity 2 -dname CN=localhost -ext SAN=ip:127.0.0.1
java -cp classes:json.jar dev.felisanod.melodi.AudioTest tone.p12
```
