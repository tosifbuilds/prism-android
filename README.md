<div align="center">

<img src="design-assets/prism_launcher_icon.png" alt="Prism Logo" width="88" />

# Prism

Open-source, zero-tracker Android app to split any link into video, audio, covers, and offline transcripts.

**[Download `Prism.apk`](https://github.com/tosifbuilds/prism-android/releases/latest)**

</div>

---

### Features

- **Universal Video & Audio:** Save MP4 (with optional mute toggle) or MP3 (320/192/128 kbps with cover art) from 1,000+ sites with adaptive high-speed downloads and instant cancel.
- **HD Covers:** Download full-resolution thumbnails straight to `/Pictures/Prism`.
- **Zero-Key Transcripts:** Instant built-in captions with search, timestamps, and `.TXT`/`.SRT` export—plus free on-device offline Vosk speech recognition when captions are missing.
- **Adaptive Glass UI:** 60fps liquid wave backdrop that morphs to each platform or video thumbnail, Android Share sheet support, and a custom SAF download folder.

### Tech Stack

- **UI:** Kotlin, Jetpack Compose, Material 3, Coil, AndroidX Palette
- **Media Engine:** `youtubedl-android` (`yt-dlp`, FFmpeg, `aria2c`)
- **Offline Speech:** `vosk-android` (Apache-2.0, on-demand model download)
- **Storage:** Android DataStore, `DocumentFile` (SAF), Scoped `MediaStore`

---

Licensed under the [GPL-3.0 License](LICENSE).
