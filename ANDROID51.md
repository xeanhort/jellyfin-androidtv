# Jellyfin for Android TV 0.20 on Android 5.1

This branch is Jellyfin for Android TV 0.20.3 with changes to run on Android 5.1 (API 22), for the TV devices that can't
be updated. The official app needs Android 6 since 0.20; its last version for Android 5 is 0.19.10. This is not an
official version: please don't report its problems to the Jellyfin project.

## What changes

- **`android51/`**, a Gradle plugin, goes through every class of the app and its libraries while building. What only
  exists since Android 6 is replaced with the classes in `app/src/main/java/org/jellyfin/androidtv/android51/`: with
  `minSdk` 23 the libraries no longer check for it.
- **Sound:** the FFmpeg library of 1.9.0 can't be loaded on Android 5.1, so the build takes the one of 1.8.0, which has the
  same functions.
- **Dolby sound sent to the television without decoding:** Android 5 plays on while it is paused, starts counting from zero
  again after that and gives wrong times. Media3 1.8.0 worked around it, 1.11.2 no longer does: `DolbyTrack` does it now.
  As it takes no sound until it plays, the player no longer waits for that to start (`soundReady`).
- **Dolby Digital Plus (E-AC3) of one or two channels:** the app decodes it itself, with FFmpeg (`SoundRenderersFactory`). Some devices with
  Android 5.1 stayed on the first picture if it was sent to the television, or to their own decoder. With more channels nothing changes.
- **Comparing two ways of playing a video:** with the tag `stats` in the server, the app shows how much work it is for the device while it
  plays (processors, dropped frames, sound cuts, freezes) next to the ones measured before, and sends a report to the logs of the server at
  the end (`PlaybackStats`). With the tag `device-sound`, the app doesn't decode the sound of the point above.
- **Decoders:** what Media3 only does on Android 6 because of its faulty decoders is done on Android 5.1 too.
- **Speed:** up to Android 9, Compose multiplies two whole matrices for each parent of each of its views on every frame.
  In a grid, with a view per card, that was most of the work of the main thread. Now it adds the positions up, and the
  cards are plain views (`ClassicCardView`) that look the same.
- **Backgrounds:** the app asks the server for them in 1280 pixels at most. In 4K, a picture is bigger than the whole texture
  cache of Android 5, which sent it to the graphics chip again for every frame: the film grid went from 160-450 ms to 10 ms
  per frame in the emulator. They also fade in without a layer of their own.
- **Crash after leaving the player:** a screen could take the focus back while it faded out, and Compose crashed on the next key
  ("parameter must be a descendant of this view"). The official app has it on every version of Android
  ([#6070](https://github.com/jellyfin/jellyfin-androidtv/issues/6070)).
- **Language:** `jellyfin.language` in `gradle.properties`, for devices that don't offer it. Empty: the one of the device.
- **Texts of the guide:** they were always in English. Also the times: with 24 hours if the language uses them, and the time left for a program, which was wrong outside UTC.
- **Live TV:** Pluto TV, Samsung TV Plus and Rakuten TV have a row each. Their channels are those with a name that ends with
  "· Pluto", "· Samsung" or "· Rakuten".
- **Logos of the channels:** the server gives them a new tag every time it refreshes the guide, so the app downloaded them all again.
  Now it does it once a week.
- **Languages of the sound:** `jellyfin.sound` in `gradle.properties`, in order, as the server only admits one for each user. It's
  for what is played for the first time: after that, the server remembers the track. With the sound in one of the languages of
  `jellyfin.understood`, only forced subtitles start by themselves, if the user has the "smart" mode of the server.
- **First report to the server:** it had the track that the player starts with, before the right one is set. As the server remembers
  what it's told, a video left in its first seconds started in another language the next time.
- **Next episode:** the language of the sound, and having no subtitles, only go on in it if they were chosen by hand. In the official
  app they always do, also in the next film, so an episode without subtitles took the forced ones away from the one after it.
- **Name:** `org.jellyfin.androidtv.compat51`, "Jellyfin 0.20", to have it next to the official app.
- **Number of the build:** `jellyfin.revision`, at the end of the version ("0.20.3-5"), to know which one a device has.

## Building

`./gradlew assembleRelease`. On GitHub, "App / Build" does it for the branches called `release-*`.

## Moving to a new version

1. Merge its tag and change `jellyfin.version` in `gradle.properties`.
   Keep `.github/workflows` equal to the one in the main branch (`git checkout master -- .github/workflows`): without
   the `workflow` permission, GitHub only takes build files that are already in another branch.
2. Build it. If a library has a new `minSdk` the build says which: add it to `tools:overrideLibrary` in the manifest.
3. `python3 android51/missing.py app.apk $ANDROID_HOME/platforms/android-37.0/data/api-versions.xml 22 23` lists what is
   left of Android 6. In 0.20.3 there are 26 uses: some check the version, others are only for much newer versions, and
   the rest already exist on Android 5.1 as hidden methods. Anything else goes to the lists in
   `android51/src/main/kotlin/Android51.kt`, with its replacement.
