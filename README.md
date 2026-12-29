# A-tools

A hybrid music chord finder with a responsive web app, Android client, and Python audio-analysis API.

## Project structure
- `web/` — browser-based chord finder.
- `backend/` — FastAPI audio-analysis service.
- `android/` — Android client integration.

## Status
The cloud analyzer is a chroma/template-matching baseline, not a trained transcription model. Results can be uncertain with dense mixes, inversions, modulation, and unusual voicings. The Android client still needs full API integration and playback-synchronized chord rendering.

## Privacy
Cloud analysis uploads selected audio to the A-tools server. Use HTTPS, enforce upload limits and rate limits, and keep provider credentials on the server. Offline analysis should not transmit audio. YouTube processing must use a compliant provider/API flow and respect platform terms and content rights.
\n\n---\n\n**Created by Atanu (kbatanu@yahoo.com)**\n