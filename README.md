# Msm TubeMate

**ORG: msm.movin 2022**

100% Native Android smart media & WhatsApp status downloader built with **Kotlin**, **Jetpack Compose**, **Media3 (ExoPlayer)**, and on-device **yt-dlp + FFmpeg** (`youtubedl-android`).

## Features
- **On-Device Multi-Platform Extraction (`youtubedl-android` + `ffmpeg`):**
  - YouTube search, Playlists (batch download), 4K / 2K / 1080p / 720p / 480p / 360p MP4, and M4A / MP3 (70K–320K) audio extraction.
  - Instagram, Twitter/X, Facebook, TikTok, and generic web media URLs.
- **Native Android Share Sheet Popup (`ACTION_SEND`):**
  - Tap **Share -> Msm TubeMate** in external apps to open a translucent frosted-glass bottom popup directly over the source app.
- **WhatsApp & WhatsApp Business Status Saver:**
  - Persistent SAF `.Statuses` reader (Android 11–16+) + legacy storage fallback with 1-tap **Save to Gallery**.
- **Built-in Offline Media3 Player & Local Storage:**
  - 100% offline local storage using Jetpack `DataStore` and `MediaStore` (`Movies/MsmTubeMate`, `Music/MsmTubeMate`) — no sign-in or external database required.

## Build Locally
```bash
./gradlew testDebugUnitTest assembleRelease
```
APKs are generated at `app/build/outputs/apk/release/`.
