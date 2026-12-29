# Build A-tools Android app

## Requirements
- Android Studio with JDK 17
- Android SDK 35
- Gradle sync with internet access

## Open and build
Open the `android/` directory in Android Studio, wait for Gradle sync, then select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Configure the backend
1. Deploy the FastAPI service in `backend/` to an HTTPS host.
2. Open A-tools and replace the placeholder API URL with the deployed endpoint ending in `/analyze`.
3. Select an audio file and tap **Analyze chords**.

The app sends the selected file as multipart field `file`, matching the backend API.

## Current scope
This is the first Android source foundation: audio document selection, playback/pause, and HTTPS multipart upload. It displays the raw JSON response from the backend. Offline decoding/analysis for compressed audio, structured chord timeline UI, synchronized playback, export, and production testing are not yet included. No APK is committed because a verified Android build has not yet been run.
\n\n---\n\n**Created by Atanu (kbatanu@yahoo.com)**\n