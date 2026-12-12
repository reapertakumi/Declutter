# Declutter

Clean up your phone gallery by swiping through photos and videos one at a time, like a dating app: swipe left to delete, swipe right to keep.

<img src="docs/home.png" width="300" alt="Main screen and swipe screen mockups">

## Features

- **Main screen:** *Pictures* and *Videos* come first, and all your albums are listed below them.
- A **Clean** button at the bottom centre works on whatever you're looking at:
  - On the main screen, it cleans everything.
  - Inside Pictures, Videos or an album, it cleans just that group.
- **Swipe screen** (each photo or video fills the screen):
  - ⬅️ Swipe left to **delete**
  - ➡️ Swipe right to **keep**
  - ⬆️ Swipe up for **details** (name, size, resolution, date, length, album, location)
  - ⬇️ Swipe down to **skip** (no decision, so it comes back next time)
  - Use **Close** or Android's back gesture to finish
- **Safe deleting:** nothing is removed while you swipe. When you finish, you see a summary of how much space you'll free, then Android asks you to confirm.
- **Undo** the last swipe, and tap buttons are there if you'd rather not swipe.
- **Remembers what you kept**, so the next clean picks up where you left off. Kept photos show a green check in grids, and each group shows how many you've kept.
- **Albums or months:** switch the home screen between albums and months (like January 2025) and clean one month at a time.
- **Progress bars** on every album and month, and while you swipe, showing how much you've reviewed.
- **Grease-pencil marks:** swiping draws a red X (delete) or a green ring (keep) over the photo.
- **Updates itself:** on launch, the app checks this repo for a newer release and offers to install it.
- Lightweight, with no ads or tracking. It only goes online to check this repo for updates. Works on Android 8.0 and newer.

## Install

Download `Declutter.apk` from the [latest release](../../releases/latest) and open it on your phone. You may need to allow installing apps from unknown sources.

Every push also builds an APK. You'll find it in the **Actions** tab, under the run's *Artifacts*.

## Build it yourself

```bash
./gradlew assembleRelease   # needs JDK 17 and the Android SDK
```

Built with Kotlin, Jetpack Compose and Coil.

## Making a release

Bump `versionName` (and `versionCode`) in `app/build.gradle.kts` and push to `main`. The workflow builds the APK and publishes a new release, such as `v1.0.1`, with the APK attached. A release you publish by hand on GitHub also gets the APK attached automatically.
