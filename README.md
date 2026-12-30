# Melodi for Android

Native Java music player for Android 8 and later. Adapted from the supplied Melody web project, including its launcher artwork and YouTube Music catalog parsing. No WebView or hosted copy of the web app is required.

## Listen

- **Explore** opens YouTube Music search, suggestions, charts, home, moods and genres. Filter by song, artist, album, playlist or video. Tap a collection to browse it. Track actions include saving a link, sharing, starting radio and opening the official player. Saved links are separate from playable audio files.
- **Streams** accepts your own HTTPS audio URLs or M3U playlists of up to 500 HTTPS tracks. Use a direct stream URL for HLS. The Android media framework handles decoding. The track menu saves downloadable files up to 250 MB into private app storage. Live streams and YouTube links cannot be downloaded.
- **Add music** opens Android's system file picker. Select one or more audio files and keep the originals on the device. Tap a track to play and its heart to like it. Use the three-dot menu to change queue position, rename, manage playlists and find related music. Similar local tracks are matched using the artist prefix in filenames.
- **Lyrics** accepts UTF-8 LRC files up to 256 KB. Tap the lyrics row while a track is selected. Use one timestamp per line such as [00:01.50] followed by text.
- **Playlists** supports creating, renaming, deleting, playing and shuffling collections. Favorites and most-played songs are calculated locally.
- **Settings** offers a sleep timer, light and dark themes, playback speed, autoplay, history clearing and JSON backup and restore. Backups contain file references, settings, library data, lyrics and potentially sensitive stream links in plain text. Only restore trusted files. Local tracks require existing Android file grants. Backups exclude audio and are specific to this Android app.

## Limits and privacy

The unofficial YouTube Music metadata endpoint can change or become unavailable. Search suggestions send the query to YouTube Music as you type in the catalog dialog. Personal library filtering stays local. YouTube Music handles its own playback, ads, sign-in and subscription features outside Melodi. Local controls, playback history, downloads and sleep timer only govern Melodi audio. There is no account sync, lyrics service, translation, Last.fm, Discord, AI recommendation backend or shared listening server. Activity recreation can interrupt playback and transfers. There is no persistent foreground service.

## Build

Use JDK 17, SDK 35 and Android Studio or run `./gradlew :app:assembleDebug`. The Gradle 8.9 wrapper is included. The debug APK appears under app/build/outputs/apk/debug. Signing keys are intentionally excluded. A different signing key cannot update an existing installation in place.

## Standalone tests

Use JDK 17 with org.json 20240303 in json.jar. Run in a scratch directory with the source repository as REPO. Omit the live argument for offline fixture tests.

```sh
javac -cp json.jar -d classes "$REPO"/tests/*.java "$REPO"/app/src/main/java/dev/felisanod/melodi/{Catalog,Streams}.java
java -cp classes:json.jar dev.felisanod.melodi.Checks live
keytool -genkeypair -keystore tone.p12 -storepass testing -alias localhost -keyalg RSA -validity 2 -dname CN=localhost -ext SAN=ip:127.0.0.1
java -cp classes:json.jar dev.felisanod.melodi.AudioTest tone.p12
```
