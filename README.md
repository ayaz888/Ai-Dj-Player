# AI DJ Player

Android app prototype for a local-music Auto DJ.

## Current prototype
- Import local audio files with Android's document picker.
- Play, pause, next/previous and maintain an in-app queue.
- Auto DJ queue mode: continue through the imported tracks and allow Skip.
- Black-and-gold Compose interface.

## Planned work
- Beat/BPM analysis and similarity ranking.
- Beat-aware crossfade and optional percussion/bass layers.
- Legal music catalogue/search integrations.
- YouTube playback only through permitted official playback surfaces; no audio extraction or downloading from YouTube.

## Build
Open this repository in Android Studio (Hedgehog or newer), allow Gradle sync, then run the `app` configuration on an Android device (min SDK 26).

This is a source prototype, not a prebuilt APK. It has not yet been compiled or device-tested in this environment.
