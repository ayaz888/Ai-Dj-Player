# AI DJ Player

Android app prototype for a local-music Auto DJ with YouTube search and official embedded video playback.

## Current features
- Import local audio files with Android's document picker.
- Play, pause, next/previous and maintain an in-app queue.
- Auto DJ queue mode: continue through imported tracks and allow Skip.
- Black-and-gold Compose interface.
- Search YouTube from inside the app.
- Select a YouTube search result to open that video in the app's embedded YouTube player.
- Paste a YouTube video URL to open it in the embedded player.
- Scroll the screen to reach YouTube, beat mixer, and playlist sections.

## Important YouTube limitation
Playback uses YouTube's official embedded player. Availability depends on the video's embedding permissions, regional restrictions, account/sign-in requirements, and YouTube's own playback policies. This app does not extract or download YouTube audio and does not provide background-only YouTube playback.

## Planned work
- Beat/BPM analysis and similarity ranking.
- Beat-aware crossfade and optional percussion/bass layers.
- Legal music catalogue/search integrations.

## Build
Open this repository in Android Studio (Hedgehog or newer), allow Gradle sync, then run the `app` configuration on an Android device (min SDK 23).

A GitHub Actions workflow at `.github/workflows/android.yml` builds a debug APK on pushes to `main` and `fix/**`, and on pull requests to `main`. Download the generated `AI-DJ-Player-debug-apk` artifact from the Actions run.

The YouTube embed flow still needs a real-device playback test. Some videos may refuse embedding even when the app code is working.
