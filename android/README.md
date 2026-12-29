# A-tools Android — Offline Edition

A-tools Chord Finder analyses audio files entirely on the Android device. It does not require an API server, internet access, or an account, and it does not upload selected audio.

## Features
- Select audio files using the Android document picker.
- Decode supported audio formats using Android's built-in media codecs.
- Estimate musical key and chord changes locally using FFT/chroma template matching.
- Works without network permission or connectivity.

## Build
See [BUILDING.md](BUILDING.md). The GitHub Actions workflow builds a debug APK.

## Notes
Chord recognition is a signal-processing estimate, not a trained source-separation or transcription model. Dense mixes, percussion, distortion, inversions, modulation, and unusual voicings can reduce accuracy. Some uncommon audio codecs may not be supported by the Android device's media decoder.

**Created by Atanu (kbatanu@yahoo.com)**
