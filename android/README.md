# A-tools Android

The Android client is planned as a Kotlin/Jetpack Compose app with local audio playback, on-device basic WAV analysis, cloud API analysis, and automatic fallback. The cloud API contract is `POST /analyze` with multipart field `file`; see `../backend/README.md`.

To create/build the native app, open the Android project in Android Studio with JDK 17 and Android SDK 35. The first app source package is maintained separately until the complete Gradle project and device testing are committed here. This directory is the Android integration guide, not an APK.
