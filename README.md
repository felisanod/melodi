# Melodi Radio

Melodi Radio 2.1 is a native Android app for listening to live radio in Tanzania and East Africa. It runs on Android 8.0 and later. Browsing, searching, favorites and listening history work offline. Listening requires internet access and may use mobile data. No account or subscription is required.

<p>
  <img src="docs/home.png" width="30%" alt="Tanzania station directory">
  <img src="docs/search.png" width="30%" alt="Kiswahili search results for Mwanza">
  <img src="docs/player.png" width="30%" alt="Radio controls in Kiswahili">
</p>

## Start listening

1. Open **Radio**. The first visit opens Tanzania. Scroll the country bar for Kenya, Uganda, Rwanda, Burundi, DR Congo, South Sudan, Somalia, Ethiopia or International. **East Africa** combines all nine regional lists.
2. Tap **Listen live** on the featured station or choose any row. Use **All genres** to filter by music, news, sports, talk, community, faith or variety.
3. Tap the mini player for the full player. Previous and next follow the results you started from, even after you leave the app or lock the screen. Pause disconnects from the stream and Play rejoins the current broadcast. After 15 minutes on pause, the session closes.
4. Tap the moon for a sleep timer of 15 to 120 minutes. **Stop** ends the session immediately. Headphone disconnection pauses playback.
5. Tap a heart to add a station to **Saved**. The **Recent** tab lists up to 40 stations you have played. Clearing it leaves favorites intact.
6. Tap **SW** for Kiswahili or **EN** for English. Search covers the full directory. Try `Mwanza`, `Zanzibar`, `Bongo Flava`, `habari` or `michezo`.

### Launcher and media controls

Melodi uses an [Android adaptive launcher icon](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive). The gold waveform and dark teal background are separate layers. Android applies the launcher shape. Themed icons use a monochrome layer on supported devices. The status bar uses a small single-color waveform.

Each station has [bundled artwork with a source link](docs/station-logos.md). The directory, mini player and full player all use that station’s artwork. Android receives the same image through the active media session and notification, including when changing stations from the lock screen. The system controls the exact layout and visibility. The Melodi waveform acts as a placeholder while a logo loads or if an image is unreadable.

### Notifications and calls

During an ordinary notification, Melodi keeps the station connected. [Android audio focus](https://developer.android.com/media/optimize/audio-focus#automatic-ducking) temporarily lowers the radio and restores it when the alert ends. If Android delegates that request to Melodi, the player uses 35% of its normal gain until focus returns. The phone’s media volume setting stays unchanged.

An interruption that requires a full pause, such as a call, can still pause playback. Melodi resumes when temporary focus returns. A manual pause or permanent focus loss keeps the radio paused.

### Kwa Kiswahili

Fungua **Redio**, chagua nchi kisha gusa kituo unachotaka kusikiliza. Gusa **Aina zote** kuchagua muziki, habari, michezo au aina nyingine. Gusa alama ya moyo ili kuhifadhi kituo kwenye **Pendwa**. Unaweza kuendelea kusikiliza ukiwa umefunga skrini. Gusa alama ya mwezi ili kuchagua muda wa kuzima redio.

## Directory and privacy

[The bundled directory](app/src/main/assets/stations.json) contains 45 stations in Tanzania, 59 across the other eight regional lists and 18 international stations. Station discovery uses public listings from [Radio Browser](https://api.radio-browser.info/), [laut.fm](https://api.laut.fm/) and the OndaCast entries for [Clouds FM](https://www.ondacast.com/station/clouds-fm) and [Radio Free Africa](https://www.ondacast.com/station/radio-free-africa). Station images load from the app on a background thread. A small memory cache avoids repeated image decoding. The coastal illustration is drawn locally. No audio is bundled or recorded.

Only tuning in contacts a broadcaster. Eight entries with compatible title feeds also request their current program or track title while playing. The remaining entries show the station and genre. Programming, ads, regional availability and uptime are controlled by each broadcaster. The directory is a snapshot. If a connection fails, Melodi retries twice and then lets you retry or change stations. A listing does not guarantee a working stream.

The radio edition uses the same application ID as Melodi 1.5. Updating in place with the same signing key imports recognized radio favorites and recent stations. Previous music preferences and files are left in app storage. The interface no longer includes YouTube, local tracks, downloads or song playlists. The last music player revision is [a6b0e63](https://github.com/felisanod/melodi/commit/a6b0e632be0b196ef50915227e4c3ed760883326).

## Build

Use Android Studio with JDK 17 and Android SDK 35, or run the included wrapper.

```sh
./gradlew :app:assembleDebug
```

Find the APK under `app/build/outputs/apk/debug/`. Signing keys are excluded. A different signing key cannot update an existing installation in place.

## Verification

For the directory and search tests, use JDK 17 and org.json 20240303. Run from the repository root with the path to the JSON jar in `JSON_JAR`.

```sh
mkdir -p build/checks
javac -cp "$JSON_JAR" -d build/checks tests/RadioChecks.java app/src/main/java/dev/felisanod/melodi/{Directory,RadioStation,Streams}.java
java -cp "build/checks:$JSON_JAR" dev.felisanod.melodi.RadioChecks app/src/main/assets/stations.json
```

On an unlocked Android test device, run the following commands for a background test. The instrumentation uses isolated preferences and a generated silent WAV. It decodes every station image and compares the media session and notification artwork against the selected station before and after switching stations. It also checks launcher artwork, migration, bilingual search, favorites, the two player views, timer settings, notification volume reduction and recovery, full interruptions and Android media controls. The test substitutes the WAV for the network source and disables metadata requests. It does not test broadcaster audio.

```sh
./gradlew :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```

For the lock check, run the command below. Turn off the screen at `READY_FOR_SCREEN_OFF` and let the phone lock until the test finishes.

```sh
adb shell am instrument -w -e lock true dev.felisanod.melodi.test/dev.felisanod.melodi.PlayerSmoke
```
