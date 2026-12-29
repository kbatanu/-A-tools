# A-tools Android

Native Kotlin/Jetpack Compose Android app source is in this folder.

## Features in this starter
- Select an audio file from the device.
- Play and pause selected audio locally.
- Send audio to the configured A-tools HTTPS chord-analysis API.
- Display the analysis JSON response.

## Build
Open the `android/` folder in Android Studio with JDK 17 and Android SDK 35, or use the GitHub Actions workflow at `.github/workflows/android-apk.yml`. See [BUILDING.md](BUILDING.md).

The app is a starter build. It does not yet include synchronized chord timeline playback or complete offline decoding for compressed formats.

---

**Created by Atanu (kbatanu@yahoo.com)**
